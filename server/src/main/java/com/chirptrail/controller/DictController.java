package com.chirptrail.controller;

import com.chirptrail.common.BizException;
import com.chirptrail.common.Result;
import com.chirptrail.common.Validate;
import com.chirptrail.config.Db;
import com.chirptrail.dao.DictDao;
import com.chirptrail.framework.Router;
import com.chirptrail.service.DictService;

import java.util.Map;

/** 数据字典接口（管理员）：AI 提示词模板、系统参数、类群字典的维护与热加载 */
public final class DictController {
    private DictController() {}

    private static final String[] TYPES = {"AI_PROMPT", "SYS_PARAM", "CATEGORY"};

    public static void register(Router r) {
        r.get("/api/dict/list", "ADMIN", null, null, ctx -> DictService.listByType(ctx.strOr("type", "CATEGORY")));

        r.get("/api/dict/page", "ADMIN", null, null, ctx -> DictDao.page(ctx.q("type"), ctx.q("keyword"), ctx.page(), ctx.size()));

        r.get("/api/dict/prompts", "ADMIN", null, null, ctx -> DictService.allPrompts());

        r.post("/api/dict/reload", "ADMIN", "系统配置", "重载提示词与参数", ctx -> {
            DictService.reload();
            return "提示词与系统参数已重新加载";
        });

        r.post("/api/dict", "ADMIN", "系统配置", "新增字典项", ctx -> {
            String type = Validate.in(ctx.str("dictType"), TYPES);
            String label = Validate.length(ctx.str("dictLabel"), 1, 40, "字典标签");
            String value = Validate.length(ctx.str("dictValue"), 1, 4000, "字典值");
            String remark = Validate.trimToSafe(ctx.str("remark"), 200);
            long id = DictDao.insert(type, label, value, ctx.intVal("sort", 0), remark, ctx.intVal("status", 1));
            DictService.reload();
            return Result.ok("新增成功", id);
        });

        r.put("/api/dict/{id}", "ADMIN", "系统配置", "编辑字典项", ctx -> {
            long id = ctx.pathLong("id");
            Map<String, Object> old = Db.one("select dict_type as dictType, dict_label as dictLabel from dict_data where id=?", id);
            if (old == null) throw new BizException(404, "字典项不存在");
            String type = String.valueOf(old.get("dictType"));
            String label = ctx.str("dictLabel");
            // AI_PROMPT / SYS_PARAM 的标签是程序读取的键名，只允许改内容与说明，不允许改键名
            if ("AI_PROMPT".equals(type) || "SYS_PARAM".equals(type)) label = String.valueOf(old.get("dictLabel"));
            label = Validate.length(label, 1, 40, "字典标签");
            String value = Validate.length(ctx.str("dictValue"), 1, 4000, "字典值");
            DictDao.update(id, label, value, ctx.intVal("sort", 0), Validate.trimToSafe(ctx.str("remark"), 200), ctx.intVal("status", 1));
            DictService.reload();
            return "保存成功，已即时生效";
        });

        r.delete("/api/dict/{id}", "ADMIN", "系统配置", "删除字典项", ctx -> {
            long id = ctx.pathLong("id");
            Map<String, Object> old = Db.one("select dict_type as dictType, dict_label as dictLabel from dict_data where id=?", id);
            if (old == null) throw new BizException(404, "字典项不存在");
            if ("AI_PROMPT".equals(String.valueOf(old.get("dictType")))) {
                throw new BizException(400, "AI 提示词模板为系统内置项，不可删除，可改为停用");
            }
            DictDao.delete(id);
            DictService.reload();
            return "删除成功";
        });
    }
}
