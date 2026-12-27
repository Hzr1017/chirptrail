package com.chirptrail.common;

/** 当前登录用户上下文，由 AuthFilter 解析 JWT 后写入 ThreadLocal，请求结束时清理 */
public final class UserContext {

    public static class Principal {
        public long id;
        public String username;
        public String role;
        public String jti;
        public long exp;

        public Principal(long id, String username, String role, String jti, long exp) {
            this.id = id;
            this.username = username;
            this.role = role;
            this.jti = jti;
            this.exp = exp;
        }

        public boolean isAdmin() { return "ADMIN".equals(role); }
        public boolean isExpert() { return "EXPERT".equals(role) || "ADMIN".equals(role); }
    }

    private static final ThreadLocal<Principal> HOLDER = new ThreadLocal<>();

    private UserContext() {}

    public static void set(Principal p) { HOLDER.set(p); }
    public static Principal get() { return HOLDER.get(); }
    public static void clear() { HOLDER.remove(); }

    public static long id() {
        Principal p = HOLDER.get();
        return p == null ? 0 : p.id;
    }

    public static String role() {
        Principal p = HOLDER.get();
        return p == null ? "" : p.role;
    }
}
