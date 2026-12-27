package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.PageResult;
import com.chirptrail.common.Validate;
import com.chirptrail.dao.FeedbackDao;

import java.util.List;
import java.util.Map;

/** 用户评价反馈服务：提交、我的反馈、后台分页、回复与统计 */
public final class FeedbackService {
    private FeedbackService() {}

    public static final String[] TYPES = {"EVAL", "SUGGEST", "ISSUE"};

    public static long submit(long userId, String type, Integer rating, String content) {
        String t = type == null ? "EVAL" : type.trim().toUpperCase();
        Validate.in(t, TYPES);
        int r = Validate.range(rating == null ? 5 : rating, 1, 5, "评分");
        Validate.length(content, 5, 500, "反馈内容");
        return FeedbackDao.insert(userId, t, r, content.trim());
    }

    public static List<Map<String, Object>> my(long userId) {
        return FeedbackDao.myList(userId, 50);
    }

    public static PageResult<Map<String, Object>> page(Integer status, String type, int page, int size) {
        return FeedbackDao.page(status, type, page, size);
    }

    public static void reply(long id, String reply, long replyBy) {
        if (FeedbackDao.findById(id) == null) throw new BizException(404, "反馈不存在");
        Validate.length(reply, 2, 500, "回复内容");
        FeedbackDao.reply(id, reply.trim(), replyBy);
    }

    public static void delete(long id) {
        if (FeedbackDao.findById(id) == null) throw new BizException(404, "反馈不存在");
        FeedbackDao.delete(id);
    }

    public static Map<String, Object> stats() {
        return FeedbackDao.stats();
    }

    public static String typeCn(Object t) {
        return switch (String.valueOf(t)) {
            case "EVAL" -> "平台评价";
            case "SUGGEST" -> "功能建议";
            case "ISSUE" -> "问题反馈";
            default -> String.valueOf(t);
        };
    }
}
