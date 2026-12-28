// JNI 薄封装：把 ct_engine 的推理核心暴露给 Java 层（LlamaBridge）
#include <jni.h>
#include <string>
#include <vector>

#include "ct_engine.h"

namespace {

std::string jstr(JNIEnv * env, jstring s) {
    if (!s) return std::string();
    const char * p = env->GetStringUTFChars(s, nullptr);
    if (!p) return std::string();
    std::string r(p);
    env->ReleaseStringUTFChars(s, p);
    return r;
}

std::string jsonEscape(const std::string & s) {
    std::string o;
    o.reserve(s.size() + 16);
    for (size_t i = 0; i < s.size(); ++i) {
        unsigned char c = (unsigned char) s[i];
        switch (c) {
            case '"':  o += "\\\""; break;
            case '\\': o += "\\\\"; break;
            case '\n': o += "\\n";  break;
            case '\r': o += "\\r";  break;
            case '\t': o += "\\t";  break;
            case '\b': o += "\\b";  break;
            case '\f': o += "\\f";  break;
            default:
                if (c < 0x20) { char buf[8]; snprintf(buf, sizeof(buf), "\\u%04x", c); o += buf; }
                else o += (char) c;
        }
    }
    return o;
}

jstring toJ(JNIEnv * env, const std::string & s) { return env->NewStringUTF(s.c_str()); }

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_chirptrail_lite_LlamaBridge_nativeLoad(JNIEnv * env, jclass, jstring jpath, jint n_ctx, jint n_threads) {
    const std::string path = jstr(env, jpath);
    const ct::LoadResult r = ct::load_model(path, (int) n_ctx, (int) n_threads);
    if (!r.ok) {
        return toJ(env, std::string("{\"ok\":false,\"error\":\"") + jsonEscape(r.error) + "\"}");
    }
    char tail[256];
    snprintf(tail, sizeof(tail), "\",\"already\":%s,\"nCtx\":%d,\"threads\":%d,\"loadMs\":%lld,\"nParams\":%llu}",
             r.already ? "true" : "false", r.nCtx, r.threads, r.loadMs, r.nParams);
    return toJ(env, std::string("{\"ok\":true,\"desc\":\"") + jsonEscape(r.desc) + tail);
}

JNIEXPORT jstring JNICALL
Java_com_chirptrail_lite_LlamaBridge_nativeInfo(JNIEnv * env, jclass) {
    char out[1024];
    snprintf(out, sizeof(out), "{\"loaded\":%s,\"desc\":\"%s\",\"nCtx\":%d,\"threads\":%d}",
             ct::is_loaded() ? "true" : "false", jsonEscape(ct::model_desc()).c_str(), ct::context_size(), ct::threads());
    return toJ(env, out);
}

JNIEXPORT jstring JNICALL
Java_com_chirptrail_lite_LlamaBridge_nativeGenerate(
        JNIEnv * env, jclass, jobjectArray jroles, jobjectArray jcontents, jint maxTokens, jfloat temp) {
    const jsize n = jroles ? env->GetArrayLength(jroles) : 0;
    if (n <= 0 || !jcontents || env->GetArrayLength(jcontents) != n) {
        return toJ(env, "{\"ok\":false,\"error\":\"empty-messages\"}");
    }
    std::vector<std::string> roles((size_t) n), contents((size_t) n);
    for (jsize i = 0; i < n; ++i) {
        jstring jr = (jstring) env->GetObjectArrayElement(jroles, i);
        jstring jc = (jstring) env->GetObjectArrayElement(jcontents, i);
        roles[(size_t) i]    = jstr(env, jr);
        contents[(size_t) i] = jstr(env, jc);
        env->DeleteLocalRef(jr);
        env->DeleteLocalRef(jc);
    }

    const ct::GenResult r = ct::generate(roles, contents, (int) maxTokens, (float) temp);
    if (!r.ok) {
        char err[128];
        snprintf(err, sizeof(err), "{\"ok\":false,\"error\":\"%s\"}", jsonEscape(r.error).c_str());
        return toJ(env, err);
    }
    std::string out;
    out.reserve(r.reply.size() * 2 + 320);
    out  = "{\"ok\":true,\"reply\":\"";
    out += jsonEscape(r.reply);
    char tail[420];
    snprintf(tail, sizeof(tail),
             "\",\"promptTokens\":%d,\"genTokens\":%d,\"prefillMs\":%lld,\"genMs\":%lld,\"costMs\":%lld,"
             "\"tokPerSec\":%.2f,\"model\":\"%s\",\"stoppedByEog\":%s}",
             r.promptTokens, r.genTokens, r.prefillMs, r.genMs, r.costMs, r.tokPerSec,
             jsonEscape(r.desc).c_str(), r.stoppedByEog ? "true" : "false");
    out += tail;
    return toJ(env, out);
}

JNIEXPORT void JNICALL
Java_com_chirptrail_lite_LlamaBridge_nativeFree(JNIEnv *, jclass) {
    ct::free_model();
}

} // extern "C"
