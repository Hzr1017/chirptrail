package com.chirptrail.controller;

import com.chirptrail.ai.ImageClassifier;
import com.chirptrail.ai.LlmClient;
import com.chirptrail.common.Metrics;
import com.chirptrail.common.StrUtil;
import com.chirptrail.framework.Router;
import com.chirptrail.service.DictService;

import java.util.LinkedHashMap;
import java.util.Map;

/** 系统信息接口：版本、模型、路由数量等运行概览（用于「关于系统」页面与答辩演示） */
public final class SystemController {
    private SystemController() {}

    public static void register(Router r) {
        r.get("/api/system/info", "LOGIN", null, null, ctx -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("appName", "虫鸣鸟迹 · 校园生物多样性公民观测与智能识别平台");
            m.put("version", "1.0.0");
            m.put("course", "数字化系统开发课程设计");
            m.put("uptimeSeconds", Metrics.uptimeSeconds());
            m.put("routes", SystemController.routeCount);
            m.put("jwtRemainSeconds", com.chirptrail.common.JwtUtil.remainingSeconds(ctx.user()));

            Map<String, Object> llm = new LinkedHashMap<>();
            llm.put("provider", LlmClient.provider());
            llm.put("model", LlmClient.modelName());
            llm.put("inited", LlmClient.inited());
            m.put("llm", llm);
            m.put("vision", ImageClassifier.info());

            Map<String, Object> stack = new LinkedHashMap<>();
            stack.put("frontendPc", "Vue 3 + Element Plus + Pinia + ECharts + Axios");
            stack.put("frontendMobile", "Vue 3 + Vant 4");
            stack.put("backend", "Servlet 5.0 + JDBC + 自研轻量路由框架");
            stack.put("database", "MySQL 8.4");
            stack.put("ai", "Ollama 本地大模型 + ONNX Runtime MobileNetV2 图像分类");
            stack.put("java", System.getProperty("java.version"));
            m.put("stack", stack);
            return m;
        });
    }

    public static volatile int routeCount = 0;
}
