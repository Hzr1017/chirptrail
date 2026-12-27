package com.chirptrail.framework;

import com.chirptrail.common.BizException;
import com.chirptrail.common.JsonUtil;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.UserContext;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 请求上下文：对 HttpServletRequest / HttpServletResponse 的轻量封装。
 * 统一提供路径变量、查询参数、JSON 请求体、文件分片、当前登录用户等访问入口，
 * 让 Controller 方法只关心业务参数本身。
 */
public class Ctx {

    public final HttpServletRequest req;
    public final HttpServletResponse resp;
    /** 处理函数已自行写出响应（如下载文件），ApiServlet 不再包装 Result */
    public static final Object HANDLED = new Object();

    private final Map<String, String> pathVars = new HashMap<>();
    private String rawBody;
    private JsonObject bodyJson;

    public Ctx(HttpServletRequest req, HttpServletResponse resp) {
        this.req = req;
        this.resp = resp;
    }

    void setPathVars(Map<String, String> vars) { this.pathVars.putAll(vars); }

    // ------------------------------------------------------------ 路径 / 查询参数
    public String path(String name) { return pathVars.get(name); }

    public long pathLong(String name) {
        try {
            return Long.parseLong(pathVars.getOrDefault(name, "0"));
        } catch (NumberFormatException e) {
            throw new BizException(400, "路径参数不合法：" + name);
        }
    }

    public String q(String name) { return StrUtil.trim(req.getParameter(name)); }

    public int qInt(String name, int def) {
        String v = q(name);
        if (v.isEmpty()) return def;
        try { return Integer.parseInt(v); } catch (NumberFormatException e) { return def; }
    }

    public long qLong(String name, long def) {
        String v = q(name);
        if (v.isEmpty()) return def;
        try { return Long.parseLong(v); } catch (NumberFormatException e) { return def; }
    }

    /** 页码：最小 1，非法值自动纠正为 1 */
    public int page() { return Math.max(1, qInt("page", 1)); }

    /** 每页条数：1~100，默认 10，超过 100 自动纠正为 100 */
    public int size() { return Math.min(100, Math.max(1, qInt("size", 10))); }

    // ------------------------------------------------------------ JSON 请求体
    private void parseBody() {
        if (rawBody != null) return;
        try {
            InputStream in = req.getInputStream();
            rawBody = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            rawBody = "";
        }
    }

    public JsonObject json() {
        if (bodyJson == null) {
            parseBody();
            try {
                bodyJson = StrUtil.isBlank(rawBody) ? new JsonObject() : JsonParser.parseString(rawBody).getAsJsonObject();
            } catch (Exception e) {
                throw new BizException(400, "请求体不是合法的 JSON");
            }
        }
        return bodyJson;
    }

    /** 取 JSON 字段（字符串），同时兼容查询参数与表单字段 */
    public String str(String key) {
        if (req.getContentType() != null && req.getContentType().startsWith("multipart/")) {
            String v = req.getParameter(key);
            return StrUtil.trim(v);
        }
        if (req.getContentType() != null && req.getContentType().contains("json")) {
            return str(json(), key);
        }
        return q(key);
    }

    public static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return (e == null || e.isJsonNull()) ? "" : e.getAsString().trim();
    }

    public String strOr(String key, String def) {
        String v = str(key);
        return v.isEmpty() ? def : v;
    }

    public int intVal(String key, int def) {
        String v = str(key);
        if (v.isEmpty()) return def;
        try { return (int) Double.parseDouble(v); } catch (NumberFormatException e) { throw new BizException(400, "参数 " + key + " 须为数字"); }
    }

    public long longVal(String key, long def) {
        String v = str(key);
        if (v.isEmpty()) return def;
        try { return Long.parseLong(v); } catch (NumberFormatException e) { throw new BizException(400, "参数 " + key + " 须为数字"); }
    }

    /** 读取浮点字段（经度、纬度等），空值返回 null，非数字抛 400 */
    public Double dbl(String key) {
        String v = str(key);
        if (v.isEmpty()) return null;
        try {
            double d = Double.parseDouble(v);
            if (Double.isNaN(d) || Double.isInfinite(d)) throw new NumberFormatException();
            return d;
        } catch (NumberFormatException e) {
            throw new BizException(400, "参数 " + key + " 须为数字");
        }
    }

    public Integer intOrNull(String key) {
        String v = str(key);
        if (v.isEmpty()) return null;
        try { return (int) Double.parseDouble(v); } catch (NumberFormatException e) { throw new BizException(400, "参数 " + key + " 须为数字"); }
    }

    public Long longOrNull(String key) {
        String v = str(key);
        if (v.isEmpty()) return null;
        try { return Long.parseLong(v); } catch (NumberFormatException e) { throw new BizException(400, "参数 " + key + " 须为数字"); }
    }

    public List<Long> longList(String key) {
        List<Long> out = new ArrayList<>();
        JsonElement e = json().get(key);
        if (e != null && e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) {
                if (!x.isJsonNull()) out.add(x.getAsLong());
            }
        }
        return out;
    }

    public JsonArray arr(String key) {
        JsonElement e = json().get(key);
        return (e != null && e.isJsonArray()) ? e.getAsJsonArray() : new JsonArray();
    }

    public <T> T body(Class<T> cls) {
        parseBody();
        try {
            return JsonUtil.fromJson(rawBody, cls);
        } catch (Exception e) {
            throw new BizException(400, "请求参数格式不正确");
        }
    }

    public String rawBody() { parseBody(); return rawBody; }

    // ------------------------------------------------------------ 用户
    public UserContext.Principal user() { return UserContext.get(); }
    public long uid() { return UserContext.id(); }
    public boolean isExpert() { return UserContext.get() != null && UserContext.get().isExpert(); }
    public boolean isAdmin() { return UserContext.get() != null && UserContext.get().isAdmin(); }

    // ------------------------------------------------------------ 文件 / 响应
    public Part file(String name) {
        try {
            Part p = req.getPart(name);
            if (p == null || p.getSize() == 0) throw new BizException(400, "请选择要上传的文件");
            return p;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(400, "文件上传解析失败，请使用 multipart/form-data 提交");
        }
    }

    public boolean isMultipart() {
        return req.getContentType() != null && req.getContentType().startsWith("multipart/");
    }

    public String ip() {
        String xff = req.getHeader("X-Forwarded-For");
        if (!StrUtil.isBlank(xff)) return xff.split(",")[0].trim();
        return req.getRemoteAddr();
    }

    public String ua() { return StrUtil.trimTo(req.getHeader("User-Agent"), 200); }

    public void writeJson(int code, Object result) {
        try {
            resp.setStatus(code);
            resp.setContentType("application/json;charset=UTF-8");
            resp.getWriter().write(JsonUtil.toJson(result));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** 以附件形式输出字节（CSV 导出） */
    public Object download(String filename, String contentType, byte[] data) {
        try {
            resp.setStatus(200);
            resp.setContentType(contentType);
            resp.setHeader("Content-Disposition", "attachment;filename=" + java.net.URLEncoder.encode(filename, StandardCharsets.UTF_8));
            resp.setContentLength(data.length);
            try (OutputStream out = resp.getOutputStream()) {
                out.write(data);
            }
            return HANDLED;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
