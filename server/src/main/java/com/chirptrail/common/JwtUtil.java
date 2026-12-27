package com.chirptrail.common;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轻量 JWT 工具（HS256）。
 * 结构：Base64Url(header).Base64Url(payload).Base64Url(HMAC-SHA256 签名)，不依赖第三方库。
 * 载荷：sub=用户ID，name=账号，role=角色，jti=唯一标识，iat/exp=签发与过期时间（秒）。
 */
public final class JwtUtil {
    private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DEC = Base64.getUrlDecoder();
    private static final String HEADER = ENC.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
    private static String secret = "chirptrail-secret";
    private static long expireSeconds = 12 * 3600L;

    /** 注销黑名单：jti -> 过期时间戳（毫秒），仅保存至 Token 自然过期 */
    private static final ConcurrentHashMap<String, Long> BLACKLIST = new ConcurrentHashMap<>();

    private JwtUtil() {}

    public static void init(String secretKey, int expireHours) {
        secret = secretKey;
        expireSeconds = expireHours * 3600L;
    }

    public static String create(long userId, String username, String role) {
        long now = System.currentTimeMillis() / 1000;
        JsonObject p = new JsonObject();
        p.addProperty("sub", String.valueOf(userId));
        p.addProperty("name", username);
        p.addProperty("role", role);
        p.addProperty("jti", UUID.randomUUID().toString().replace("-", ""));
        p.addProperty("iat", now);
        p.addProperty("exp", now + expireSeconds);
        String body = ENC.encodeToString(p.toString().getBytes(StandardCharsets.UTF_8));
        return HEADER + "." + body + "." + sign(HEADER + "." + body);
    }

    /** 解析并校验 Token；签名错误、过期或已注销时返回 null */
    public static UserContext.Principal parse(String token) {
        if (token == null || token.isBlank()) return null;
        String[] parts = token.split("\\.");
        if (parts.length != 3) return null;
        String sign = sign(parts[0] + "." + parts[1]);
        if (!constantTimeEquals(sign, parts[2])) return null;
        try {
            JsonObject p = JsonParser.parseString(new String(DEC.decode(parts[1]), StandardCharsets.UTF_8)).getAsJsonObject();
            long exp = p.get("exp").getAsLong();
            if (System.currentTimeMillis() / 1000 > exp) return null;
            String jti = p.get("jti").getAsString();
            Long dead = BLACKLIST.get(jti);
            if (dead != null) return null;
            return new UserContext.Principal(Long.parseLong(p.get("sub").getAsString()), p.get("name").getAsString(),
                    p.get("role").getAsString(), jti, exp * 1000);
        } catch (Exception e) {
            return null;
        }
    }

    /** 注销：把 jti 加入黑名单 */
    public static void revoke(UserContext.Principal p) {
        if (p == null) return;
        BLACKLIST.put(p.jti, p.exp);
        cleanExpired();
    }

    public static int remainingSeconds(UserContext.Principal p) {
        return (int) Math.max(0, (p.exp - System.currentTimeMillis()) / 1000);
    }

    private static void cleanExpired() {
        if (BLACKLIST.size() > 2000) {
            long now = System.currentTimeMillis();
            BLACKLIST.entrySet().removeIf(e -> e.getValue() < now);
        }
    }

    private static String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return ENC.encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("JWT 签名失败", e);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int r = 0;
        for (int i = 0; i < a.length(); i++) r |= a.charAt(i) ^ b.charAt(i);
        return r == 0;
    }
}
