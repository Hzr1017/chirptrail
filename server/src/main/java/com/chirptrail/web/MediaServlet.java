package com.chirptrail.web;

import com.chirptrail.common.BizException;
import com.chirptrail.common.StrUtil;
import com.chirptrail.service.FileService;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStream;

/**
 * 图片静态访问：把 /uploads/** 映射到本地上传目录（app.upload-dir）。
 * 与 /api/file/view 等价，便于数据库里直接保存「uploads/obs/OBS001.jpg」这样的相对路径。
 */
@WebServlet(name = "MediaServlet", urlPatterns = "/uploads/*")
public class MediaServlet extends HttpServlet {

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String pathInfo = req.getPathInfo();
        if (StrUtil.isBlank(pathInfo)) {
            resp.sendError(404);
            return;
        }
        String path = "uploads" + pathInfo;
        try {
            byte[] data = FileService.read(path);
            resp.setStatus(200);
            resp.setContentType(FileService.contentType(path));
            resp.setHeader("Cache-Control", "public, max-age=604800");
            resp.setContentLength(data.length);
            try (OutputStream out = resp.getOutputStream()) {
                out.write(data);
            }
        } catch (BizException e) {
            resp.sendError(e.getCode() >= 400 && e.getCode() < 600 ? e.getCode() : 404);
        }
    }
}
