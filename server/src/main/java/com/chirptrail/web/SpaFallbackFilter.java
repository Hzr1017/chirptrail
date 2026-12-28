package com.chirptrail.web;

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
 * 前端路由回退过滤器。
 * PC 端使用 vue-router 的 history 模式，直接访问或刷新 /dashboard、/screen 等前端路由时，
 * Tomcat 找不到对应物理文件会返回 404。本过滤器把这类「不带扩展名、非接口、非静态目录」的 GET 请求
 * 统一转发到 index.html，由前端路由接管，并返回 200 状态码，避免深层链接出现 404 与浏览器控制台报错。
 */
@WebFilter(filterName = "SpaFallbackFilter", urlPatterns = "/*")
public class SpaFallbackFilter implements Filter {

    @Override
    public void init(FilterConfig filterConfig) { }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        String uri = req.getRequestURI();
        String ctx = req.getContextPath();
        String path = uri.startsWith(ctx) ? uri.substring(ctx.length()) : uri;

        if (path.startsWith("/ws/") || path.equals("/ws")) {
            chain.doFilter(req, resp);
            return;
        }

        // 仅处理浏览器的页面 GET 请求：接口、移动端、静态资源（带扩展名）与目录请求一律放行
        if (req.getMethod().equalsIgnoreCase("GET")
                && !path.startsWith("/api/")
                && !path.startsWith("/m/")
                && !path.equals("/")
                && path.indexOf('.') < 0
                && req.getServletContext().getResource(path) == null) {
            resp.setHeader("Cache-Control", "no-cache");
            req.getRequestDispatcher("/index.html").forward(req, resp);
            return;
        }
        chain.doFilter(req, resp);
    }

    @Override
    public void destroy() { }
}
