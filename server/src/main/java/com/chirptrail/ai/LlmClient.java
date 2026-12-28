package com.chirptrail.ai;

import com.chirptrail.config.AppConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * 大模型客户端：基于 JDK 11+ 的 java.net.http.HttpClient 调用智能接口。
 * 支持两种协议（适配器模式）：
 *   provider=ollama  —— 本地 Ollama 原生 /api/chat（关闭思考模式，响应更快）；
 *   provider=openai  —— 任意 OpenAI 兼容接口 /v1/chat/completions（如 DeepSeek、通义千问）。
 * 任何网络、超时、格式异常都不会向外抛出，而是返回 ok=false 的结果对象，由业务层执行降级策略。
 */
public final class LlmClient {

    public record Msg(String role, String content) {}

    public static class LlmResp {
        public boolean ok;
        public String content = "";
        public String model = "";
        public String error = "";
        public long costMs;
    }

    private static String provider = "ollama";
    private static String baseUrl = "http://127.0.0.1:11434";
    private static String model = "qwen3.5-9b:latest";
    private static String apiKey = "";
    private static long timeoutMs = 90000;
    private static int defaultMaxTokens = 420;
    private static HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(2500)).version(HttpClient.Version.HTTP_1_1).build();
    private static volatile boolean inited = false;

    private LlmClient() {}

    public static void init() {
        provider = AppConfig.get("ai.provider", "ollama").trim().toLowerCase();
        baseUrl = AppConfig.get("ai.base-url", "http://127.0.0.1:11434").trim();
        if (baseUrl.endsWith("/")) baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        if (provider.equals("openai") && baseUrl.endsWith("/v1")) baseUrl = baseUrl.substring(0, baseUrl.length() - 3);
        model = AppConfig.get("ai.model", "qwen3.5-9b:latest").trim();
        apiKey = AppConfig.get("ai.api-key", "").trim();
        timeoutMs = AppConfig.getLong("ai.timeout-ms", 90000);
        defaultMaxTokens = AppConfig.getInt("ai.max-tokens", 420);
        client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(2500)).version(HttpClient.Version.HTTP_1_1).build();
        inited = true;
    }

    public static boolean inited() { return inited; }
    public static String modelName() { return model; }
    public static String provider() { return provider; }

    public static LlmResp chat(List<Msg> messages, double temperature) {
        return chat(messages, temperature, defaultMaxTokens);
    }

    /** 调用大模型；失败时返回 ok=false 与错误说明，不抛异常 */
    public static LlmResp chat(List<Msg> messages, double temperature, int maxTokens) {
        long t0 = System.currentTimeMillis();
        LlmResp resp = new LlmResp();
        resp.model = model;
        try {
            JsonArray msgs = new JsonArray();
            for (Msg m : messages) {
                JsonObject o = new JsonObject();
                o.addProperty("role", m.role());
                o.addProperty("content", m.content());
                msgs.add(o);
            }
            String url;
            JsonObject body = new JsonObject();
            body.addProperty("model", model);
            body.add("messages", msgs);
            body.addProperty("stream", false);
            if ("ollama".equals(provider)) {
                url = baseUrl + "/api/chat";
                body.addProperty("think", false);
                JsonObject opts = new JsonObject();
                opts.addProperty("temperature", temperature);
                opts.addProperty("num_predict", maxTokens);
                opts.addProperty("top_p", 0.9);
                body.add("options", opts);
            } else {
                url = baseUrl + "/v1/chat/completions";
                body.addProperty("temperature", temperature);
                body.addProperty("max_tokens", maxTokens);
                if (baseUrl.contains("127.0.0.1") || baseUrl.contains("localhost")) {
                    JsonObject tk = new JsonObject();
                    tk.addProperty("enable_thinking", false);
                    body.add("chat_template_kwargs", tk);
                }
            }
            HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
            if (!apiKey.isEmpty()) rb.header("Authorization", "Bearer " + apiKey);
            HttpResponse<String> r = client.send(rb.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            resp.costMs = System.currentTimeMillis() - t0;
            if (r.statusCode() / 100 != 2) {
                resp.error = "HTTP " + r.statusCode();
                return resp;
            }
            JsonObject root = JsonParser.parseString(r.body()).getAsJsonObject();
            String content = "";
            if ("ollama".equals(provider)) {
                JsonObject msg = root.getAsJsonObject("message");
                if (msg != null && msg.has("content")) content = msg.get("content").getAsString();
            } else {
                if (root.has("choices") && root.getAsJsonArray("choices").size() > 0) {
                    JsonObject m0 = root.getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message");
                    if (m0 != null && m0.has("content")) content = m0.get("content").getAsString();
                }
            }
            content = clean(content);
            if (content.isEmpty()) {
                resp.error = "模型返回空内容";
                return resp;
            }
            resp.content = content;
            resp.ok = true;
            return resp;
        } catch (Exception e) {
            resp.costMs = System.currentTimeMillis() - t0;
            resp.error = e.getClass().getSimpleName() + ": " + (e.getMessage() == null ? "" : e.getMessage());
            return resp;
        }
    }

    /** 清理模型输出：去掉思考标记、Markdown 代码围栏与多余空白 */
    public static String clean(String s) {
        if (s == null) return "";
        s = s.replaceAll("(?s)<think>.*?</think>", "");
        s = s.replaceAll("```[a-zA-Z]*", "").replace("```", "");
        s = s.trim();
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() > 1) s = s.substring(1, s.length() - 1);
        return s.trim();
    }
}
