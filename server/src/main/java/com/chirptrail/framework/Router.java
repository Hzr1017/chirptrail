package com.chirptrail.framework;

import com.chirptrail.common.StrUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 轻量路由表：把「请求方法 + 路径模板」映射到处理函数，并声明访问权限与审计元信息。
 * 路径模板支持 {name} 形式的路径变量，例如 /api/species/{id}。
 * 权限声明 roleSpec：PUBLIC（公开）/ LOGIN（登录即可）/ EXPERT,ADMIN（角色白名单）。
 */
public class Router {

    /** 处理函数：返回普通对象会被包装成 Result.ok，返回 Result 原样输出 */
    public interface Handler {
        Object handle(Ctx ctx) throws Exception;
    }

    public static final class Route {
        public final String method;
        public final String pattern;
        public final String roleSpec;
        public final String module;
        public final String action;
        public final boolean auth;
        public final boolean loggable;
        public final Handler handler;

        private final Pattern regex;
        private final List<String> varNames = new ArrayList<>();

        Route(String method, String pattern, String roleSpec, String module, String action, Handler handler) {
            this.method = method;
            this.pattern = pattern;
            this.roleSpec = roleSpec == null ? "LOGIN" : roleSpec;
            this.module = module;
            this.action = action;
            this.handler = handler;
            this.auth = !"PUBLIC".equals(this.roleSpec);
            // 只有写操作（POST/PUT/DELETE）且声明了模块名的路由才记入操作日志
            this.loggable = !"GET".equals(method) && module != null && !module.isEmpty();

            StringBuilder sb = new StringBuilder("^");
            Matcher m = Pattern.compile("\\{([a-zA-Z_]+)}").matcher(pattern);
            int last = 0;
            while (m.find()) {
                sb.append(Pattern.quote(pattern.substring(last, m.start())));
                sb.append("([^/]+)");
                varNames.add(m.group(1));
                last = m.end();
            }
            sb.append(Pattern.quote(pattern.substring(last))).append("$");
            this.regex = Pattern.compile(sb.toString());
        }

        boolean matches(String path, Map<String, String> vars) {
            Matcher m = regex.matcher(path);
            if (!m.matches()) return false;
            for (int i = 0; i < varNames.size(); i++) vars.put(varNames.get(i), m.group(i + 1));
            return true;
        }

        /** 权限判断：PUBLIC 放行；LOGIN 需已登录；其他为逗号分隔的角色白名单 */
        public boolean allow(String role) {
            if ("PUBLIC".equals(roleSpec) || "LOGIN".equals(roleSpec)) return true;
            for (String r : roleSpec.split(",")) {
                if (r.trim().equals(role)) return true;
            }
            return false;
        }
    }

    private final List<Route> routes = new ArrayList<>();

    public Router get(String pattern, String roleSpec, String module, String action, Handler h) {
        routes.add(new Route("GET", pattern, roleSpec, module, action, h));
        return this;
    }

    public Router post(String pattern, String roleSpec, String module, String action, Handler h) {
        routes.add(new Route("POST", pattern, roleSpec, module, action, h));
        return this;
    }

    public Router put(String pattern, String roleSpec, String module, String action, Handler h) {
        routes.add(new Route("PUT", pattern, roleSpec, module, action, h));
        return this;
    }

    public Router delete(String pattern, String roleSpec, String module, String action, Handler h) {
        routes.add(new Route("DELETE", pattern, roleSpec, module, action, h));
        return this;
    }

    /** 匹配路由并回填路径变量；未命中返回 null */
    public Route match(String method, String path, Ctx ctx) {
        for (Route r : routes) {
            if (!r.method.equals(method)) continue;
            Map<String, String> vars = new HashMap<>();
            if (r.matches(path, vars)) {
                ctx.setPathVars(vars);
                return r;
            }
        }
        return null;
    }

    public int size() { return routes.size(); }

    public List<String> describe() {
        List<String> list = new ArrayList<>();
        for (Route r : routes) {
            list.add(r.method + " " + r.pattern + " [" + r.roleSpec + "] " + (r.module == null ? "" : r.module + "-" + r.action));
        }
        return list;
    }

    public static boolean isBlank(String s) { return StrUtil.isBlank(s); }
}
