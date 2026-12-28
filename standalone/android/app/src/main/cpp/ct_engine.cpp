// 端侧大模型推理核心实现：基于 llama.cpp（新 batch_ext / llama_process API）
#include "ct_engine.h"

#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <ctime>
#include <mutex>

#include "llama.h"

#ifdef __ANDROID__
#include <android/log.h>
#define CT_LOGI(...) __android_log_print(ANDROID_LOG_INFO,  "CtLlama", __VA_ARGS__)
#define CT_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "CtLlama", __VA_ARGS__)
#else
#define CT_LOGI(...) do { fprintf(stderr, "[CtLlama] "); fprintf(stderr, __VA_ARGS__); fprintf(stderr, "\n"); } while (0)
#define CT_LOGE(...) do { fprintf(stderr, "[CtLlama][E] "); fprintf(stderr, __VA_ARGS__); fprintf(stderr, "\n"); } while (0)
#endif

namespace ct {
namespace {

struct Engine {
    llama_model       * model = nullptr;
    llama_context     * ctx = nullptr;
    const llama_vocab * vocab = nullptr;
    int                 n_ctx = 0;
    int                 n_threads = 0;
    int                 n_batch = 256;
    bool                think_model = false;
    std::string         desc;
};

Engine     g_eng;
std::mutex g_mtx;

std::string trim_ws(const std::string & s) {
    size_t l = 0, r = s.size();
    while (l < r && (s[l] == ' ' || s[l] == '\n' || s[l] == '\r' || s[l] == '\t')) l++;
    while (r > l && (s[r - 1] == ' ' || s[r - 1] == '\n' || s[r - 1] == '\r' || s[r - 1] == '\t')) r--;
    return s.substr(l, r - l);
}

// 去掉 Qwen 的思考块（think 标记）与特殊标记残留，并 trim
// 注：标记用十六进制转义拼接书写，避免源码转码时字面量被破坏
static const std::string TAG_THINK_OPEN  = "\x3c" "think" "\x3e";
static const std::string TAG_THINK_CLOSE = "\x3c" "/think" "\x3e";

std::string cleanReply(const std::string & raw) {
    std::string s;
    s.reserve(raw.size());
    size_t i = 0;
    while (i < raw.size()) {
        size_t a = raw.find(TAG_THINK_OPEN, i);
        if (a == std::string::npos) { s.append(raw, i, std::string::npos); break; }
        s.append(raw, i, a - i);
        size_t b = raw.find(TAG_THINK_CLOSE, a + TAG_THINK_OPEN.size());
        if (b == std::string::npos) break;      // 未闭合的思考块：整段丢弃
        i = b + TAG_THINK_CLOSE.size();
    }
    const char * marks[] = {"<|im_end|>", "<|endoftext|>", "<|im_start|>"};
    for (const char * m : marks) {
        size_t p;
        while ((p = s.find(m)) != std::string::npos) s.erase(p, strlen(m));
    }
    size_t p = 0;
    while ((p = s.find(TAG_THINK_OPEN)) != std::string::npos) s.erase(p, TAG_THINK_OPEN.size());
    while ((p = s.find(TAG_THINK_CLOSE)) != std::string::npos) s.erase(p, TAG_THINK_CLOSE.size());
    return trim_ws(s);
}

// 构造 Qwen3.5 ChatML 提示词：与官方 jinja 模板在 enable_thinking=false 时的输出逐字节一致
//   <|im_start|>system\n{content}<|im_end|>\n
//   <|im_start|>user\n{content}<|im_end|>\n
//   <|im_start|>assistant\n{content}<|im_end|>\n      （历史回答）
//   <|im_start|>assistant\n<think>\n\n</think>\n\n    （生成提示：预填空思考块 → 直接输出最终回答）
std::string build_prompt(const std::vector<std::string> & roles, const std::vector<std::string> & contents, bool think_model) {
    std::string prompt;
    for (size_t i = 0; i < roles.size(); ++i) {
        std::string role = roles[i];
        std::string content = contents[i];
        if (role == "assistant") {
            size_t close = content.rfind(TAG_THINK_CLOSE);
            if (close != std::string::npos) content = content.substr(close + TAG_THINK_CLOSE.size());
            size_t l = 0;
            while (l < content.size() && content[l] == '\n') l++;
            content = content.substr(l);
        } else {
            content = trim_ws(content);
        }
        if (role != "system" && role != "assistant") role = "user";
        if (role == "system" && i > 0) role = "user";   // 模板要求 system 只能出现在首位
        prompt += "<|im_start|>" + role + "\n" + content + "<|im_end|>\n";
    }
    prompt += "<|im_start|>assistant\n";
    if (think_model) prompt += TAG_THINK_OPEN + "\n\n" + TAG_THINK_CLOSE + "\n\n";
    return prompt;
}

void unload_locked() {
    if (g_eng.ctx)   { llama_free(g_eng.ctx); g_eng.ctx = nullptr; }
    if (g_eng.model) { llama_model_free(g_eng.model); g_eng.model = nullptr; }
    g_eng.vocab = nullptr;
    g_eng.n_ctx = 0;
    g_eng.think_model = false;
    g_eng.desc.clear();
}

} // namespace

// ---------------------------------------------------------------- 加载

LoadResult load_model(const std::string & path, int n_ctx, int n_threads) {
    std::lock_guard<std::mutex> lk(g_mtx);
    LoadResult r;
    if (g_eng.ctx) {
        r.ok = true; r.already = true; r.desc = g_eng.desc; r.nCtx = g_eng.n_ctx; r.threads = g_eng.n_threads;
        return r;
    }
    const auto t0 = std::chrono::steady_clock::now();

    llama_backend_init();

    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;                       // 纯 CPU（端侧无独显）
    mp.load_mode    = LLAMA_LOAD_MODE_MMAP;    // 直接从闪存映射权重，节省常驻内存

    CT_LOGI("loading model: %s", path.c_str());
    llama_model * model = llama_model_load_from_file(path.c_str(), mp);
    if (!model) {
        CT_LOGE("llama_model_load_from_file failed");
        r.error = "模型文件加载失败（文件损坏或格式不受支持）";
        return r;
    }

    llama_context_params cp = llama_context_default_params();
    cp.n_ctx           = (uint32_t) n_ctx;
    cp.n_batch         = 256;
    cp.n_ubatch        = 256;
    cp.n_threads       = n_threads;
    cp.n_threads_batch = n_threads;
    cp.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_AUTO;

    llama_context * ctx = llama_init_from_model(model, cp);
    if (!ctx) {
        CT_LOGE("llama_init_from_model failed");
        llama_model_free(model);
        r.error = "上下文创建失败（内存不足，可尝试降低上下文长度）";
        return r;
    }

    char desc[256] = {0};
    llama_model_desc(model, desc, sizeof(desc));

    g_eng.model       = model;
    g_eng.ctx         = ctx;
    g_eng.vocab       = llama_model_get_vocab(model);
    g_eng.n_ctx       = (int) llama_n_ctx(ctx);
    g_eng.n_threads   = n_threads;
    g_eng.n_batch     = 256;
    g_eng.desc        = desc;
    const char * tmpl = llama_model_chat_template(model, nullptr);
    g_eng.think_model = tmpl != nullptr && strstr(tmpl, TAG_THINK_OPEN.c_str()) != nullptr;

    const auto t1 = std::chrono::steady_clock::now();
    r.ok = true;
    r.desc = g_eng.desc;
    r.nCtx = g_eng.n_ctx;
    r.threads = n_threads;
    r.loadMs = std::chrono::duration_cast<std::chrono::milliseconds>(t1 - t0).count();
    r.nParams = (unsigned long long) llama_model_n_params(model);
    CT_LOGI("model loaded in %lld ms: %s, n_ctx=%d, threads=%d, think_model=%d",
            r.loadMs, desc, g_eng.n_ctx, n_threads, (int) g_eng.think_model);
    return r;
}

bool is_loaded() { return g_eng.ctx != nullptr; }
std::string model_desc() { return g_eng.desc; }
int context_size() { return g_eng.n_ctx; }
int threads() { return g_eng.n_threads; }

// ---------------------------------------------------------------- 生成

GenResult generate(const std::vector<std::string> & roles,
                   const std::vector<std::string> & contents,
                   int max_tokens, float temp) {
    std::lock_guard<std::mutex> lk(g_mtx);
    GenResult res;
    if (!g_eng.ctx) { res.error = "model-not-loaded"; return res; }
    if (roles.empty() || roles.size() != contents.size()) { res.error = "empty-messages"; return res; }

    const auto t_start = std::chrono::steady_clock::now();
    res.desc = g_eng.desc;

    // ---- 1. 提示词
    const std::string prompt = build_prompt(roles, contents, g_eng.think_model);

    // ---- 2. 分词
    const llama_vocab * vocab = g_eng.vocab;
    std::vector<llama_token> toks(prompt.size() + 64);
    int32_t n_tok = llama_tokenize(vocab, prompt.c_str(), (int32_t) prompt.size(),
                                   toks.data(), (int32_t) toks.size(), true, true);
    if (n_tok < 0) {
        toks.resize((size_t) (-n_tok) + 16);
        n_tok = llama_tokenize(vocab, prompt.c_str(), (int32_t) prompt.size(),
                               toks.data(), (int32_t) toks.size(), true, true);
    }
    if (n_tok <= 0) { res.error = "tokenize-failed"; return res; }

    // 提示词超长：保留开头约 1/4（system）与末尾，丢弃中间旧对话
    const int n_ctx = g_eng.n_ctx;
    int max_new = max_tokens > 0 ? max_tokens : 256;
    if (max_new > n_ctx / 2) max_new = n_ctx / 2;
    const int budget = n_ctx - max_new - 8;
    if (budget < 32) { res.error = "context-too-small"; return res; }
    if (n_tok > budget) {
        std::vector<llama_token> cut;
        cut.reserve((size_t) budget);
        const int keep_head = budget / 4;
        for (int i = 0; i < keep_head && i < n_tok; ++i) cut.push_back(toks[(size_t) i]);
        const int remain = budget - (int) cut.size();
        for (int i = n_tok - remain; i < n_tok; ++i) cut.push_back(toks[(size_t) i]);
        toks.swap(cut);
        n_tok = (int32_t) toks.size();
    }
    res.promptTokens = (int) n_tok;
    CT_LOGI("generate: prompt bytes=%zu tokens=%d (max_new=%d, n_ctx=%d, think_model=%d)",
            prompt.size(), (int) n_tok, max_new, n_ctx, (int) g_eng.think_model);

    // ---- 3. 清空记忆，分块预填充
    const auto t_pre0 = std::chrono::steady_clock::now();
    llama_memory_clear(llama_get_memory(g_eng.ctx), true);
    llama_batch_ext * batch = llama_batch_ext_init(g_eng.ctx);
    if (!batch) { res.error = "batch-init-failed"; return res; }

    int n_past = 0;
    const int chunk = g_eng.n_batch > 0 ? g_eng.n_batch : 256;
    for (int off = 0; off < (int) n_tok; off += chunk) {
        const int len = ((int) n_tok - off) < chunk ? ((int) n_tok - off) : chunk;
        llama_batch_ext_clear(batch);
        for (int j = 0; j < len; ++j) {
            const int32_t idx = llama_batch_ext_add_token(batch, 0, toks[(size_t) (off + j)]);
            if (idx < 0) {
                llama_batch_ext_free(batch);
                res.error = "batch-add-failed";
                return res;
            }
            const llama_pos p[4] = { (llama_pos) (off + j), (llama_pos) (off + j), (llama_pos) (off + j), 0 };
            llama_batch_ext_set_pos(batch, idx, p);
            llama_batch_ext_set_output_logits(batch, idx, (off + j) == (int) n_tok - 1);
        }
        const int32_t rc = llama_process(g_eng.ctx, LLAMA_PROCESS_TYPE_DECODE, batch);
        if (rc != 0) {
            CT_LOGE("prefill llama_process failed rc=%d", rc);
            llama_batch_ext_free(batch);
            res.error = "prefill-failed";
            res.costMs = rc;
            return res;
        }
        n_past = off + len;
    }
    const auto t_pre1 = std::chrono::steady_clock::now();

    // ---- 4. 采样链：top_k 40 / top_p 0.9 / min_p 0.05 / temperature / dist
    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    llama_sampler * smpl = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(0.9f, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_min_p(0.05f, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(temp > 0.01f ? temp : 0.7f));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist((uint32_t) time(nullptr)));

    std::string raw;
    raw.reserve((size_t) max_new * 6);
    int n_gen = 0;
    const auto t_gen0 = std::chrono::steady_clock::now();

    while (n_gen < max_new) {
        const llama_token tok = llama_sampler_sample(smpl, g_eng.ctx, -1);
        if (llama_vocab_is_eog(vocab, tok) || tok == llama_vocab_eos(vocab)) { res.stoppedByEog = true; break; }

        char piece[1024];
        const int32_t plen = llama_token_to_piece(vocab, tok, piece, (int32_t) sizeof(piece), 0, false);
        if (plen > 0) raw.append(piece, (size_t) plen);
        ++n_gen;
        if (n_gen >= max_new) break;

        llama_batch_ext_clear(batch);
        const int32_t idx = llama_batch_ext_add_token(batch, 0, tok);
        const llama_pos p[4] = { (llama_pos) n_past, (llama_pos) n_past, (llama_pos) n_past, 0 };
        llama_batch_ext_set_pos(batch, idx, p);
        llama_batch_ext_set_output_logits(batch, idx, true);
        const int32_t rc = llama_process(g_eng.ctx, LLAMA_PROCESS_TYPE_DECODE, batch);
        if (rc != 0) { CT_LOGE("decode llama_process failed rc=%d at step %d", rc, n_gen); break; }
        ++n_past;
    }

    const auto t_end = std::chrono::steady_clock::now();
    llama_sampler_free(smpl);
    llama_batch_ext_free(batch);

    res.prefillMs = std::chrono::duration_cast<std::chrono::milliseconds>(t_pre1 - t_pre0).count();
    res.genMs     = std::chrono::duration_cast<std::chrono::milliseconds>(t_end - t_gen0).count();
    res.costMs    = std::chrono::duration_cast<std::chrono::milliseconds>(t_end - t_start).count();
    res.genTokens = n_gen;
    res.tokPerSec = res.genMs > 0 ? (double) n_gen * 1000.0 / (double) res.genMs : 0.0;
    res.reply     = cleanReply(raw);
    res.ok        = true;
    CT_LOGI("generate: prompt=%d, gen=%d, prefill=%lldms, gen=%lldms (%.2f tok/s), eog=%d, reply=%zu chars, raw=%zu chars",
            res.promptTokens, n_gen, res.prefillMs, res.genMs, res.tokPerSec, (int) res.stoppedByEog, res.reply.size(), raw.size());
    return res;
}

void free_model() {
    std::lock_guard<std::mutex> lk(g_mtx);
    unload_locked();
    llama_backend_free();
}

} // namespace ct
