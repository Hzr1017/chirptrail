package com.chirptrail.web;

import com.chirptrail.common.JwtUtil;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.UserContext;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 认证过滤器：从 Authorization: Bearer &lt;token&gt; 解析 JWT，校验签名、有效期与注销黑名单，
 * 解析成功则把当前用户写入 UserContext（ThreadLocal），请求结束后清理，避免线程复用造成身份串号。
 * 注意：过滤器只负责「识别身份」，是否允许访问由 ApiServlet 按路由声明的角色判断。
 */
@WebFilter(filterName = "AuthFilter", urlPatterns = "/api/*")
public class AuthFilter implements Filter {

    @Override
    public void init(FilterConfig filterConfig) { }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        // 开发环境跨域支持（生产环境前后端同源部署，浏览器不会触发跨域）
        String origin = req.getHeader("Origin");
        if (origin != null) {
            resp.setHeader("Access-Control-Allow-Origin", origin);
            resp.setHeader("Vary", "Origin");
            resp.setHeader("Access-Control-Allow-Credentials", "true");
            resp.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type, X-Requested-With");
            resp.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
            resp.setHeader("Access-Control-Max-Age", "3600");
        }
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
            return;
        }

        try {
            String token = bearer(req);
            if (!StrUtil.isBlank(token)) {
                UserContext.Principal p = JwtUtil.parse(token);
                if (p != null) UserContext.set(p);
            }
            chain.doFilter(req, resp);
        } finally {
            UserContext.clear();
        }
    }

    private static String bearer(HttpServletRequest req) {
        String h = req.getHeader("Authorization");
        if (h == null) return null;
        h = h.trim();
        if (h.regionMatches(true, 0, "Bearer ", 0, 7)) return h.substring(7).trim();
        return null;
    }

    @Override
    public void destroy() { }
}
