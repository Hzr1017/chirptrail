package com.chirptrail.common;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/** Gson 封装：统一日期格式 yyyy-MM-dd HH:mm:ss，空值不输出 */
public final class JsonUtil {
    public static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final DateTimeFormatter D = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final Gson GSON = new GsonBuilder()
            .serializeNulls()
            .setDateFormat("yyyy-MM-dd HH:mm:ss")
            .registerTypeAdapter(LocalDateTime.class, (com.google.gson.JsonSerializer<LocalDateTime>) (src, t, ctx) -> ctx.serialize(src.format(DT)))
            .registerTypeAdapter(LocalDate.class, (com.google.gson.JsonSerializer<LocalDate>) (src, t, ctx) -> ctx.serialize(src.format(D)))
            .create();

    private JsonUtil() {}

    public static String toJson(Object o) {
        return GSON.toJson(o);
    }

    public static <T> T fromJson(String json, Class<T> cls) {
        return GSON.fromJson(json, cls);
    }

    public static <T> T fromJson(String json, Type type) {
        return GSON.fromJson(json, type);
    }

    public static JsonObject obj(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    public static Map<String, Object> map(String json) {
        return GSON.fromJson(json, new TypeToken<Map<String, Object>>() {}.getType());
    }

    public static List<Map<String, Object>> list(String json) {
        return GSON.fromJson(json, new TypeToken<List<Map<String, Object>>>() {}.getType());
    }

    public static Gson gson() { return GSON; }

    /** 读取 JSON 对象的字符串字段，缺失或 null 返回空串 */
    public static String str(com.google.gson.JsonObject o, String key) {
        com.google.gson.JsonElement e = o.get(key);
        return (e == null || e.isJsonNull()) ? "" : e.getAsString().trim();
    }
}
