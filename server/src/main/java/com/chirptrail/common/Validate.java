package com.chirptrail.common;

/** 参数校验工具：校验不通过统一抛出 400 业务异常 */
public final class Validate {
    private Validate() {}

    public static String notBlank(String v, String msg) {
        if (StrUtil.isBlank(v)) throw new BizException(400, msg);
        return v.trim();
    }

    public static String length(String v, int min, int max, String label) {
        String s = StrUtil.trim(v);
        if (s.length() < min || s.length() > max) throw new BizException(400, label + "长度须在 " + min + "~" + max + " 字之间");
        return s;
    }

    public static int range(int v, int min, int max, String label) {
        if (v < min || v > max) throw new BizException(400, label + "须在 " + min + "~" + max + " 之间");
        return v;
    }

    public static <T> T notNull(T v, String msg) {
        if (v == null) throw new BizException(400, msg);
        return v;
    }

    public static void isTrue(boolean cond, String msg) {
        if (!cond) throw new BizException(400, msg);
    }

    public static String in(String v, String... allowed) {
        for (String a : allowed) if (a.equals(v)) return v;
        throw new BizException(400, "参数取值不合法：" + v);
    }

    /** 可选文本：去空白并截断到指定长度，空值返回空串 */
    public static String trimToSafe(String v, int max) {
        return com.chirptrail.common.StrUtil.trimTo(v, max);
    }

    public static String password(String p) {
        String s = notBlank(p, "密码不能为空");
        if (s.length() < 6 || s.length() > 20) throw new BizException(400, "密码长度须为 6~20 位");
        boolean hasLetter = s.chars().anyMatch(Character::isLetter);
        boolean hasDigit = s.chars().anyMatch(Character::isDigit);
        if (!hasLetter || !hasDigit) throw new BizException(400, "密码需同时包含字母和数字");
        return s;
    }

    public static String username(String u) {
        String s = notBlank(u, "账号不能为空");
        if (!s.matches("^[a-zA-Z][a-zA-Z0-9_]{3,19}$")) throw new BizException(400, "账号须为 4~20 位字母、数字或下划线，且以字母开头");
        return s;
    }
}
