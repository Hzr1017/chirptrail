package com.chirptrail.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** 字符串与小工具集 */
public final class StrUtil {
    private StrUtil() {}

    public static boolean isBlank(String s) { return s == null || s.trim().isEmpty(); }

    public static String trim(String s) { return s == null ? "" : s.trim(); }

    public static String trimTo(String s, int max) {
        s = trim(s);
        return s.length() > max ? s.substring(0, max) : s;
    }

    public static String md5(String s) {
        return md5(s.getBytes(StandardCharsets.UTF_8));
    }

    public static String md5(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static List<String> split(String s, String sep) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isBlank()) return out;
        for (String x : s.split(sep)) if (!x.isBlank()) out.add(x.trim());
        return out;
    }

    public static String escapeLike(String kw) {
        if (kw == null) return "";
        return kw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** HTML 转义，用于日志与导出中的用户输入展示 */
    public static String html(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
