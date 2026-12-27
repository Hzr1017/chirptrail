package com.chirptrail.web;

import com.chirptrail.ai.ImageClassifier;
import com.chirptrail.ai.LlmClient;
import com.chirptrail.common.JwtUtil;
import com.chirptrail.config.AppConfig;
import com.chirptrail.config.Db;
import com.chirptrail.framework.Router;
import com.chirptrail.service.DictService;
import com.chirptrail.service.LogService;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

/**
 * 应用启动监听器：按顺序完成配置加载 → 数据库连接池 → JWT 密钥 → 大模型客户端 → 图像分类模型 → 提示词加载 → 路由装配。
 * 任一关键步骤失败都会打印明确原因，便于排查环境问题。
 */
@WebListener
public class AppListener implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        long t0 = System.currentTimeMillis();
        try {
            AppConfig.load();
            Db.init(AppConfig.get("db.url"), AppConfig.get("db.user"), AppConfig.get("db.password"), AppConfig.getInt("db.pool-size", 12));
            JwtUtil.init(AppConfig.get("security.jwt-secret"), AppConfig.getInt("security.jwt-expire-hours", 12));
            LlmClient.init();
            ImageClassifier.init(AppConfig.get("ai.vision.model-path", "E:/tools/mobilenetv2.onnx"),
                    AppConfig.get("ai.vision.labels-path", "E:/tools/imagenet_classes.txt"));
            DictService.reload();
            Router router = Routes.build();
            com.chirptrail.controller.SystemController.routeCount = router.size();
            sce.getServletContext().setAttribute("router", router);
            printBanner(router, System.currentTimeMillis() - t0);
        } catch (Throwable e) {
            System.err.println("[虫鸣鸟迹] 启动失败：" + e);
            e.printStackTrace();
            throw new IllegalStateException("应用初始化失败，请检查数据库与模型配置", e);
        }
    }

    private void printBanner(Router router, long costMs) {
        String line = "==============================================================";
        StringBuilder sb = new StringBuilder("\n").append(line).append("\n");
        sb.append("  虫鸣鸟迹 · 校园生物多样性公民观测与智能识别平台 启动成功\n");
        sb.append(line).append("\n");
        sb.append(String.format("  数据库      : %s (连接池 %d)%n", mask(AppConfig.get("db.url")), Db.poolIdle()));
        sb.append(String.format("  大模型      : provider=%s model=%s inited=%s%n", LlmClient.provider(), LlmClient.modelName(), LlmClient.inited()));
        sb.append(String.format("  图像模型    : %s available=%s%n", ImageClassifier.modelName(), ImageClassifier.available()));
        sb.append(String.format("  API 路由数  : %d%n", router.size()));
        sb.append(String.format("  初始化耗时  : %d ms%n", costMs));
        sb.append(line);
        System.out.println(sb);
    }

    private static String mask(String url) {
        if (url == null) return "";
        int i = url.indexOf('?');
        return i < 0 ? url : url.substring(0, i);
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        LogService.shutdown();
    }
}
