package com.chirptrail.lite;

/**
 * llama.cpp 的 JNI 声明层（实现位于 cpp/llama_jni.cpp）。
 * 模型常驻在 native 堆中，进程存活期间只加载一次。
 */
final class LlamaBridge {
    static {
        System.loadLibrary("chirptrail_native");
    }

    private LlamaBridge() {}

    /** 加载 GGUF 模型，返回 JSON：{ok, desc, nCtx, threads, loadMs, nParams} 或 {ok:false, error} */
    static native String nativeLoad(String path, int nCtx, int nThreads);

    /** 当前是否已加载：{loaded, desc, nCtx, threads} */
    static native String nativeInfo();

    /**
     * 端侧生成。roles/contents 为对话消息，maxTokens 为最多生成 token 数，temp 为采样温度。
     * 返回 JSON：{ok, reply, promptTokens, genTokens, prefillMs, genMs, costMs, tokPerSec, model}
     */
    static native String nativeGenerate(String[] roles, String[] contents, int maxTokens, float temp);

    /** 释放模型与上下文 */
    static native void nativeFree();

    static boolean isLoaded() {
        try {
            String info = nativeInfo();
            return info != null && info.contains("\"loaded\":true");
        } catch (Throwable t) {
            return false;
        }
    }
}
