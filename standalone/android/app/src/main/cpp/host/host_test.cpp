// 宿主机（Windows）验证程序：直接调用 ct_engine（与安卓 APK 内完全相同的一份代码），
// 用真实的 Qwen3.5-4B-Q4_K_M.gguf 复现 H5 会发起的四类生成请求，验证：
//   1) llama.cpp 能加载 qwen35 架构的 GGUF；2) 预填充/采样/清理 KV 的多轮复用正确；
//   3) 非思考模式（预填空 <think> 块）能直接产出最终回答；4) 输出被正确清洗为纯文本。
// 用法：host_llama_test.exe [model.gguf] [n_ctx] [threads]
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <string>
#include <vector>

#include "ct_engine.h"

struct Case {
    std::string name;
    std::vector<std::string> roles;
    std::vector<std::string> contents;
    int maxTokens;
};

static const char * SYS_GUIDE =
    "你是「虫鸣鸟迹」校园生物多样性平台的观测指导助手。请用简洁、友善的中文回答同学们的观测问题，回答不超过 180 字。给出可执行的观察建议（去哪看、怎么看、拍什么、注意什么），必要时提醒遵守校园观察公约：不采摘、不捕捉、不投喂、不打扰。若问题超出生物观测与校园生态范围，请礼貌说明并引导回主题。";
static const char * SYS_POLISH =
    "请把下面这段观测描述润色为规范、客观的观测记录文字：第三人称、约 60~100 字，保留原文中的数量、地点与时间信息，不添加原文没有的事实，不要使用 Markdown。";
static const char * SYS_INTRO =
    "请为给定的校园物种撰写一段科普简介，供“物种图鉴”展示。要求：第三人称、通俗准确、约 120~160 字；包含 1 个识别特征、1 个习性（食性/生境/物候）和 1 个观察提示；不要编造未提供的学名和保护等级；不要使用 Markdown 标记。";

int main(int argc, char ** argv) {
    setvbuf(stdout, nullptr, _IONBF, 0);
    setvbuf(stderr, nullptr, _IONBF, 0);
    std::string model = argc > 1 ? argv[1] : "E:/开发工具/04_AI运行时与模型/llm/Qwen3.5-4B-Q4_K_M.gguf";
    int nctx = argc > 2 ? atoi(argv[2]) : 4096;
    int threads = argc > 3 ? atoi(argv[3]) : 8;
    int maxOverride = argc > 4 ? atoi(argv[4]) : 0;   // >0 时把所有用例的 maxTokens 限制到该值（快速冒烟）
    int onlyCase = argc > 5 ? atoi(argv[5]) : 0;      // >0 时只跑第 N 个用例（从 1 开始）

    auto t0 = std::chrono::steady_clock::now();
    ct::LoadResult lr = ct::load_model(model, nctx, threads);
    printf("LOAD ok=%d already=%d desc=%s nCtx=%d threads=%d loadMs=%lld nParams=%llu err=%s\n",
           (int) lr.ok, (int) lr.already, lr.desc.c_str(), lr.nCtx, lr.threads, lr.loadMs, lr.nParams, lr.error.c_str());
    if (!lr.ok) return 1;

    std::vector<Case> cases;

    // 1) 观测指导问答（对应 H5 聊天页 GUIDE 场景）
    cases.push_back({"chat_guide", {"system", "user"},
                     {SYS_GUIDE, "校园里常见的鸟类有哪些？第一次观鸟要注意什么？"}, 380});

    // 2) 多轮对话（对应同一会话里的第二轮提问：system + 历史 user/assistant + 新 user）
    cases.push_back({"chat_multiturn", {"system", "user", "assistant", "user"},
                     {SYS_GUIDE,
                      "晚上在操场路灯下能看到什么昆虫？",
                      "路灯下常见趋光性昆虫，如蛾类、叶蝉、蟋蟀与步甲。建议带手电和记录本，保持距离观察，不捕捉。",
                      "那白天在花坛边可以观察什么？"}, 380});

    // 3) 观测描述润色（对应识物页「AI 润色」）
    cases.push_back({"polish", {"system", "user"},
                     {SYS_POLISH, "今天下午在图书馆后面的花坛看到3只黄色的蝴蝶在花上飞,拍了照片"}, 220});

    // 4) 物种科普简介（对应图鉴详情页「AI 科普」）
    cases.push_back({"species_intro", {"system", "user"},
                     {SYS_INTRO,
                      "【菜粉蝶】学名 Pieris rapae；类群 昆虫；科 粉蝶科；别名 菜白蝶、白粉蝶；生境 菜地、花坛、校园绿地；形态 翅白色，前翅顶角有黑斑，翅反面淡黄绿色；简介 校园常见蝴蝶，幼虫取食十字花科植物，成虫访花吸蜜；校园观测 120 条。请为它写一段科普简介。"},
                     260});

    int failed = 0;
    for (size_t i = 0; i < cases.size(); ++i) {
        if (onlyCase > 0 && (int) i != onlyCase - 1) continue;
        const Case & c = cases[i];
        int maxTok = (maxOverride > 0 && maxOverride < c.maxTokens) ? maxOverride : c.maxTokens;
        auto s = std::chrono::steady_clock::now();
        ct::GenResult r = ct::generate(c.roles, c.contents, maxTok, 0.65f);
        fflush(stdout);
        auto e = std::chrono::steady_clock::now();
        long long wall = std::chrono::duration_cast<std::chrono::milliseconds>(e - s).count();
        printf("\n=== [%s] ok=%d promptTok=%d genTok=%d prefill=%lldms gen=%lldms %.2f tok/s eog=%d wall=%lldms err=%s\n",
               c.name.c_str(), (int) r.ok, r.promptTokens, r.genTokens, r.prefillMs, r.genMs, r.tokPerSec,
               (int) r.stoppedByEog, wall, r.error.c_str());
        printf("REPLY(%zu chars): %s\n", r.reply.size(), r.reply.c_str());
        bool hasThink = r.reply.find(std::string("\x3c") + "think" + "\x3e") != std::string::npos;
        bool hasMark = r.reply.find("<|im_") != std::string::npos;
        if (!r.ok || r.reply.size() < 12 || hasThink || hasMark) {
            printf("!! CHECK FAILED for %s (ok=%d len=%zu think=%d mark=%d)\n", c.name.c_str(), (int) r.ok, r.reply.size(), (int) hasThink, (int) hasMark);
            failed++;
        }
    }

    // 5) 空/异常输入的保护
    {
        ct::GenResult r = ct::generate({}, {}, 100, 0.65f);
        printf("\n=== [empty] ok=%d err=%s (expect ok=0)\n", (int) r.ok, r.error.c_str());
        if (r.ok) failed++;
    }

    printf("\nSUMMARY: %zu cases, failed=%d\n", cases.size(), failed);
    ct::free_model();
    return failed == 0 ? 0 : 2;
}
