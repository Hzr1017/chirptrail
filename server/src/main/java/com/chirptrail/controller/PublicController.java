package com.chirptrail.controller;

import com.chirptrail.common.BizException;
import com.chirptrail.common.JsonUtil;
import com.chirptrail.config.AppConfig;
import com.chirptrail.framework.Ctx;
import com.chirptrail.framework.Router;
import com.chirptrail.service.DictService;
import com.chirptrail.service.NoticeService;

import java.util.LinkedHashMap;
import java.util.Map;

/** 前台公共接口：站点配置、已发布公告（无需登录） */
public final class PublicController {
    private PublicController() {}

    public static void register(Router r) {
        r.get("/api/public/config", "PUBLIC", null, null, ctx -> {
            Map<String, Object> m = new LinkedHashMap<>(DictService.publicConfig());
            m.put("captchaEnabled", AppConfig.getBool("security.captcha-enabled", true));
            return m;
        });

        r.get("/api/public/notices", "PUBLIC", null, null, ctx ->
                NoticeService.published(ctx.qInt("limit", 6)));

        r.get("/api/public/notices/{id}", "PUBLIC", null, null, ctx -> {
            try {
                return NoticeService.detail(ctx.pathLong("id"), false);
            } catch (BizException e) {
                // 公开接口不暴露草稿公告
                throw new BizException(404, "公告不存在或已下线");
            }
        });
    }
}
