package com.chirptrail.web;

import com.chirptrail.common.BizException;
import com.chirptrail.common.Metrics;
import com.chirptrail.common.Result;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.UserContext;
import com.chirptrail.framework.Ctx;
import com.chirptrail.framework.Router;
import com.chirptrail.service.LogService;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 统一 API 入口：所有 /api/* 请求先由 AuthFilter 解析 JWT，再由本 Servlet 匹配路由、校验角色、
 * 调用处理函数，并把返回值统一包装为 Result JSON；同时完成异常转换、耗时统计与写操作审计日志。
 */
@WebServlet(name = "ApiServlet", urlPatterns = "/api/*", loadOnStartup = 1)
@MultipartConfig(fileSizeThreshold = 1024 * 1024, maxFileSize = 10 * 1024 * 1024, maxRequestSize = 24 * 1024 * 1024)
public class ApiServlet extends HttpServlet {

    private static final Logger log = Logger.getLogger(ApiServlet.class.getName());

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        long t0 = System.currentTimeMillis();
        Metrics.REQUESTS.incrementAndGet();
        try {
            req.setCharacterEncoding("UTF-8");
        } catch (Exception ignored) { }

        Router router = Routes.ROUTER;
        if (router == null) {
            resp.setStatus(503);
            resp.setContentType("application/json;charset=UTF-8");
            resp.getWriter().write("{\"code\":503,\"msg\":\"系统正在启动中，请稍后重试\",\"data\":null}");
            return;
        }

        Ctx ctx = new Ctx(req, resp);
        String method = req.getMethod().toUpperCase();
        if ("HEAD".equals(method)) method = "GET";
        String path = req.getRequestURI().substring(req.getContextPath().length());
        String query = req.getQueryString();
        String url = StrUtil.trimTo(path + (StrUtil.isBlank(query) ? "" : "?" + query), 200);

        Router.Route route = null;
        Object result = null;
        int httpStatus = 200;
        boolean ok = true;
        String error = null;
        boolean loggable = false;
        String module = null;
        String action = null;

        try {
            route = router.match(method, path, ctx);
            if (route == null) {
                httpStatus = 404;
                ok = false;
                error = "接口不存在";
                result = Result.fail(404, "接口不存在：" + method + " " + path);
                Metrics.ERRORS.incrementAndGet();
            } else {
                module = route.module;
                action = route.action;
                loggable = route.loggable;
                UserContext.Principal p = UserContext.get();
                if (route.auth && p == null) {
                    httpStatus = 401;
                    ok = false;
                    error = "未登录或登录已过期";
                    result = Result.fail(401, "请先登录后再操作");
                    Metrics.ERRORS.incrementAndGet();
                } else if (!route.allow(p == null ? "" : p.role)) {
                    httpStatus = 403;
                    ok = false;
                    error = "无权限";
                    result = Result.fail(403, "当前账号无权限访问该资源");
                    Metrics.ERRORS.incrementAndGet();
                } else {
                    Object r = route.handler.handle(ctx);
                    if (r == Ctx.HANDLED) return; // 处理函数已自行写出响应（文件下载 / 图片输出）
                    result = (r instanceof Result) ? r : Result.ok(r);
                }
            }
        } catch (BizException e) {
            httpStatus = (e.getCode() >= 400 && e.getCode() < 600) ? e.getCode() : 400;
            ok = false;
            error = e.getMessage();
            result = Result.fail(e.getCode(), e.getMessage());
            Metrics.ERRORS.incrementAndGet();
        } catch (Throwable e) {
            httpStatus = 500;
            ok = false;
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
            result = Result.fail(500, "服务器开小差了，请稍后再试");
            Metrics.ERRORS.incrementAndGet();
            log.log(Level.SEVERE, "接口异常 " + method + " " + path, e);
        } finally {
            UserContext.Principal p = UserContext.get();
            if (loggable && module != null) {
                LogService.operAsync(p == null ? null : p.id, p == null ? "" : p.username, module, action, method, url,
                        ip(req), (int) (System.currentTimeMillis() - t0), ok, error);
            }
            UserContext.clear();
        }

        if (!resp.isCommitted()) ctx.writeJson(httpStatus, result);
    }

    private static String ip(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (!StrUtil.isBlank(xff)) return xff.split(",")[0].trim();
        return req.getRemoteAddr();
    }
}
