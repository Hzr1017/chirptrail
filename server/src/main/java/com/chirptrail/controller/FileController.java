package com.chirptrail.controller;

import com.chirptrail.common.BizException;
import com.chirptrail.framework.Ctx;
import com.chirptrail.framework.Router;
import com.chirptrail.service.FileService;

import javax.servlet.http.Part;
import java.io.IOException;
import java.io.OutputStream;

/** 图片上传与访问接口：上传落盘后返回访问地址，读取时做路径穿越校验 */
public final class FileController {
    private FileController() {}

    public static void register(Router r) {
        r.post("/api/file/upload", "LOGIN", "文件", "上传图片", ctx -> {
            Part part = ctx.file("file");
            return FileService.upload(part, ctx.uid());
        });

        r.get("/api/file/view", "PUBLIC", null, null, ctx ->
                write(ctx, ctx.q("path")));
    }

    /** 把图片字节写入响应；Ctx.HANDLED 表示已自行输出，ApiServlet 不再包装 JSON */
    static Object write(Ctx ctx, String path) {
        byte[] data = FileService.read(path);
        try {
            ctx.resp.setStatus(200);
            ctx.resp.setContentType(FileService.contentType(path));
            ctx.resp.setHeader("Cache-Control", "public, max-age=86400");
            ctx.resp.setContentLength(data.length);
            try (OutputStream out = ctx.resp.getOutputStream()) {
                out.write(data);
            }
        } catch (IOException e) {
            throw new BizException(500, "文件输出失败");
        }
        return Ctx.HANDLED;
    }
}
