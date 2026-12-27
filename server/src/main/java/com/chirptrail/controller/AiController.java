package com.chirptrail.controller;

import com.chirptrail.common.BizException;
import com.chirptrail.common.StrUtil;
import com.chirptrail.framework.Router;
import com.chirptrail.service.AiService;
import com.chirptrail.service.FileService;

import javax.servlet.http.Part;
import java.io.IOException;
import java.util.Map;

/** AI 能力接口：图像识别、物种科普、审核建议、描述润色、周报、每日贴士、调用日志与统计 */
public final class AiController {
    private AiController() {}

    public static void register(Router r) {
        // 图像识别：支持 multipart 直接上传图片，或传入已上传图片路径（JSON）
        r.post("/api/ai/recognize", "LOGIN", "AI能力", "物种图像识别", ctx -> {
            byte[] bytes;
            String imageUrl;
            if (ctx.isMultipart()) {
                Part part = ctx.file("file");
                try {
                    bytes = part.getInputStream().readAllBytes();
                } catch (IOException e) {
                    throw new BizException(400, "图片读取失败，请重新选择");
                }
                imageUrl = ctx.strOr("imagePath", "");
            } else {
                imageUrl = ctx.strOr("imageUrl", "");
                String path = imageUrl;
                int idx = path.indexOf("path=");
                if (idx >= 0) path = path.substring(idx + 5);
                if (path.contains("&")) path = path.substring(0, path.indexOf('&'));
                if (StrUtil.isBlank(path)) throw new BizException(400, "请先上传图片再进行识别");
                try {
                    bytes = FileService.read(path);
                } catch (BizException e) {
                    throw new BizException(400, "图片不存在或已失效，请重新上传");
                }
                imageUrl = path;
            }
            return AiService.recognize(ctx.uid(), bytes, imageUrl, ctx.str("hintCategory"), ctx.str("hintText"));
        });

        r.get("/api/ai/species/{id}/intro", "LOGIN", null, null, ctx -> AiService.speciesIntro(ctx.pathLong("id")));

        r.get("/api/ai/audit-advice/{observationId}", "EXPERT,ADMIN", null, null, ctx -> AiService.auditAdvice(ctx.pathLong("observationId")));

        r.post("/api/ai/polish", "LOGIN", null, null, ctx -> AiService.polish(ctx.str("text"), ctx.str("category")));

        r.get("/api/ai/weekly-report", "EXPERT,ADMIN", null, null, ctx -> AiService.weeklyReport());

        r.get("/api/ai/tip", "LOGIN", null, null, ctx -> Map.of("tip", AiService.dailyTip()));

        r.get("/api/ai/logs", "EXPERT,ADMIN", null, null, ctx -> {
            int s = ctx.qInt("success", -1);
            return AiService.logs(s < 0 ? null : s, ctx.page(), ctx.size());
        });

        r.get("/api/ai/stats", "EXPERT,ADMIN", null, null, ctx -> AiService.stats());

        r.get("/api/ai/ping", "LOGIN", null, null, ctx -> AiService.ping());
    }
}
