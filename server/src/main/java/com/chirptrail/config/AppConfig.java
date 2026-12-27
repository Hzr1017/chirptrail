package com.chirptrail.config;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * 配置读取：application.properties 为默认值，环境变量可覆盖（前缀 CHIRPTRAIL_，点号与横线转下划线）。
 * 例如 ai.base-url 可由环境变量 CHIRPTRAIL_AI_BASE_URL 覆盖，便于在不改代码的情况下切换模型服务。
 */
public final class AppConfig {
    private static final Properties P = new Properties();

    private AppConfig() {}

    public static void load() {
        try (InputStream in = AppConfig.class.getResourceAsStream("/application.properties")) {
            if (in != null) P.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("读取 application.properties 失败", e);
        }
    }

    public static String get(String key, String def) {
        String envKey = "CHIRPTRAIL_" + key.toUpperCase().replace('.', '_').replace('-', '_');
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) return env;
        return P.getProperty(key, def);
    }

    public static String get(String key) { return get(key, ""); }

    public static int getInt(String key, int def) {
        try { return Integer.parseInt(get(key, String.valueOf(def)).trim()); } catch (Exception e) { return def; }
    }

    public static long getLong(String key, long def) {
        try { return Long.parseLong(get(key, String.valueOf(def)).trim()); } catch (Exception e) { return def; }
    }

    public static boolean getBool(String key, boolean def) {
        String v = get(key, String.valueOf(def)).trim();
        return "true".equalsIgnoreCase(v) || "1".equals(v);
    }

    /** 运行期动态修改（仅内存，重启失效），用于演示环境开关 */
    public static void set(String key, String value) { P.setProperty(key, value); }
}
