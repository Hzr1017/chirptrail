// 端侧大模型推理核心（纯 C++，不依赖 JNI）：llama.cpp 封装，供 Android JNI 与桌面宿主机测试共用。
#pragma once
#include <string>
#include <vector>

namespace ct {

struct LoadResult {
    bool ok = false;
    bool already = false;
    std::string error;
    std::string desc;
    int nCtx = 0;
    int threads = 0;
    long long loadMs = 0;
    unsigned long long nParams = 0;
};

struct GenResult {
    bool ok = false;
    std::string error;
    std::string reply;
    int promptTokens = 0;
    int genTokens = 0;
    long long prefillMs = 0;
    long long genMs = 0;
    long long costMs = 0;
    double tokPerSec = 0;
    bool stoppedByEog = false;
    std::string desc;
};

// 加载 GGUF（mmap），进程内只加载一次；重复调用返回 already=true
LoadResult load_model(const std::string & path, int n_ctx, int n_threads);

bool is_loaded();
std::string model_desc();
int context_size();
int threads();

// 生成：roles/contents 为对话消息（system 必须在首位，user/assistant 交替），max_tokens 为最多生成 token 数
GenResult generate(const std::vector<std::string> & roles,
                   const std::vector<std::string> & contents,
                   int max_tokens, float temp);

void free_model();

} // namespace ct
