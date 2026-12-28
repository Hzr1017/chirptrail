package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.PageResult;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.Validate;
import com.chirptrail.dao.NoticeDao;

import java.util.List;
import java.util.Map;

/** 公告服务：后台维护与前台展示 */
public final class NoticeService {
    private NoticeService() {}

    public static final String[] TYPES = {"ANNOUNCE", "RULE", "EVENT"};

    public static PageResult<Map<String, Object>> page(String keyword, Integer status, String type, int page, int size) {
        return NoticeDao.page(keyword, status, type, page, size);
    }

    public static List<Map<String, Object>> published(int limit) {
        return NoticeDao.listPublished(Math.min(50, Math.max(1, limit)));
    }

    /** 详情：草稿仅管理员可见；已发布的公告每次访问浏览量 +1 */
    public static Map<String, Object> detail(long id, boolean admin) {
        Map<String, Object> n = NoticeDao.findById(id);
        if (n == null || (!admin && ((Number) n.get("status")).intValue() != 1)) throw new BizException(404, "公告不存在或已下线");
        if (((Number) n.get("status")).intValue() == 1) {
            NoticeDao.incrView(id);
            n.put("views", ((Number) n.get("views")).intValue() + 1);
        }
        return n;
    }

    public static long create(String title, String content, String type, Integer status, Integer top, long createBy) {
        Validate.length(title, 2, 80, "公告标题");
        Validate.length(content, 5, 10000, "公告内容");
        Validate.in(type, TYPES);
        int st = status == null ? 1 : status;
        int tp = top == null ? 0 : top;
        Validate.isTrue(st == 0 || st == 1, "公告状态不合法");
        Validate.isTrue(tp == 0 || tp == 1, "置顶标记不合法");
        long id = NoticeDao.insert(title.trim(), content.trim(), type, st, tp, createBy);
        if (st == 1) {
            try { com.chirptrail.push.PushHub.pushNoticeCreated(id, title.trim(), type); } catch (Exception ignored) { }
        }
        return id;
    }

    public static void update(long id, String title, String content, String type, Integer status, Integer top) {
        if (NoticeDao.findById(id) == null) throw new BizException(404, "公告不存在");
        Validate.length(title, 2, 80, "公告标题");
        Validate.length(content, 5, 10000, "公告内容");
        Validate.in(type, TYPES);
        int st = status == null ? 1 : status;
        int tp = top == null ? 0 : top;
        Validate.isTrue(st == 0 || st == 1, "公告状态不合法");
        Validate.isTrue(tp == 0 || tp == 1, "置顶标记不合法");
        NoticeDao.update(id, title.trim(), StrUtil.trim(content), type, st, tp);
    }

    public static void delete(long id) {
        if (NoticeDao.findById(id) == null) throw new BizException(404, "公告不存在");
        NoticeDao.delete(id);
    }
}
