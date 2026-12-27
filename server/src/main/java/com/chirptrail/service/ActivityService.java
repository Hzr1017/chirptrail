package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.PageResult;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.Validate;
import com.chirptrail.dao.ActivityDao;
import com.chirptrail.dao.RegionDao;
import com.chirptrail.dto.ActivityForm;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 观测活动服务：活动发布、报名、取消、签到与积分发放。
 * 状态机：DRAFT（草稿）→ SIGNUP（报名中）→ ONGOING（进行中）→ FINISHED（已结束）。
 */
public final class ActivityService {
    private ActivityService() {}

    public static final String[] STATUS = {"DRAFT", "SIGNUP", "ONGOING", "FINISHED"};

    public static PageResult<Map<String, Object>> page(String keyword, String status, int page, int size) {
        return ActivityDao.page(keyword, status, page, size);
    }

    public static List<Map<String, Object>> listForUser(long userId, String status) {
        return ActivityDao.listForUser(userId, status);
    }

    public static Map<String, Object> detail(long id, long userId) {
        Map<String, Object> a = ActivityDao.findById(id);
        if (a == null) throw new BizException(404, "活动不存在");
        Map<String, Object> su = ActivityDao.findSignup(id, userId);
        Map<String, Object> out = new LinkedHashMap<>(a);
        out.put("mySignup", su == null ? 0 : ((Number) su.get("status")).intValue());
        out.put("signupCount", a.get("signedCount") == null ? a.get("signupCount") : a.get("signedCount"));
        return out;
    }

    public static long create(ActivityForm f, long createBy) {
        check(f);
        return ActivityDao.insert(f.title.trim(), StrUtil.trim(f.cover), StrUtil.trimTo(f.description, 1000), f.regionId,
                f.startTime, f.endTime, StrUtil.trim(f.signupDeadline), f.quota, f.points, StrUtil.trimTo(f.organizer, 30), f.status, createBy);
    }

    public static void update(long id, ActivityForm f) {
        if (ActivityDao.findById(id) == null) throw new BizException(404, "活动不存在");
        check(f);
        ActivityDao.update(id, f.title.trim(), StrUtil.trim(f.cover), StrUtil.trimTo(f.description, 1000), f.regionId,
                f.startTime, f.endTime, StrUtil.trim(f.signupDeadline), f.quota, f.points, StrUtil.trimTo(f.organizer, 30), f.status);
    }

    public static void updateStatus(long id, String status) {
        if (ActivityDao.findById(id) == null) throw new BizException(404, "活动不存在");
        Validate.in(status, STATUS);
        ActivityDao.updateStatus(id, status);
        // 活动结束时，为已签到用户发放活动积分（addPointsToSignups 内部按 status=2 过滤，不会重复发给未签到者）
        if ("FINISHED".equals(status)) {
            Map<String, Object> a = ActivityDao.findById(id);
            int points = a == null || a.get("points") == null ? 0 : ((Number) a.get("points")).intValue();
            if (points > 0) ActivityDao.addPointsToSignups(id, points);
        }
    }

    public static void delete(long id) {
        if (ActivityDao.findById(id) == null) throw new BizException(404, "活动不存在");
        ActivityDao.delete(id);
    }

    /** 报名：仅「报名中」且未过截止时间、未超名额时允许；已取消者可重新报名 */
    public static Map<String, Object> signup(long id, long userId, String remark) {
        Map<String, Object> a = ActivityDao.findById(id);
        if (a == null) throw new BizException(404, "活动不存在");
        if (!"SIGNUP".equals(String.valueOf(a.get("status")))) throw new BizException(400, "该活动当前不在报名阶段");
        Object dl = a.get("signupDeadline");
        if (dl != null && !StrUtil.isBlank(String.valueOf(dl))) {
            try {
                LocalDateTime deadline = LocalDateTime.parse(String.valueOf(dl).replace('T', ' ').substring(0, 19), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                if (LocalDateTime.now().isAfter(deadline)) throw new BizException(400, "报名已截止");
            } catch (BizException e) {
                throw e;
            } catch (Exception ignored) { }
        }
        int quota = a.get("quota") == null ? 0 : ((Number) a.get("quota")).intValue();
        Object sc = a.get("signedCount") != null ? a.get("signedCount") : a.get("signupCount");
        int signed = sc == null ? 0 : ((Number) sc).intValue();
        Map<String, Object> su = ActivityDao.findSignup(id, userId);
        if (su != null) {
            int st = ((Number) su.get("status")).intValue();
            if (st == 1) throw new BizException(409, "您已报名该活动，请勿重复提交");
            if (st == 2) throw new BizException(409, "您已签到该活动");
        }
        if (quota > 0 && signed >= quota) throw new BizException(400, "活动名额已满");
        ActivityDao.signup(id, userId, StrUtil.trimTo(remark, 100));
        ActivityDao.refreshSignupCount(id);
        return detail(id, userId);
    }

    public static Map<String, Object> cancelSignup(long id, long userId) {
        Map<String, Object> a = ActivityDao.findById(id);
        if (a == null) throw new BizException(404, "活动不存在");
        Map<String, Object> su = ActivityDao.findSignup(id, userId);
        if (su == null || ((Number) su.get("status")).intValue() == 0) throw new BizException(400, "您尚未报名该活动");
        if (((Number) su.get("status")).intValue() == 2) throw new BizException(400, "已签到，无法取消报名");
        ActivityDao.cancelSignup(id, userId);
        ActivityDao.refreshSignupCount(id);
        return detail(id, userId);
    }

    public static Map<String, Object> checkin(long id, long userId) {
        Map<String, Object> a = ActivityDao.findById(id);
        if (a == null) throw new BizException(404, "活动不存在");
        if (!"ONGOING".equals(String.valueOf(a.get("status")))) throw new BizException(400, "活动不在进行中，无法签到");
        if (ActivityDao.checkin(id, userId) == 0) throw new BizException(400, "请先报名后再签到");
        return detail(id, userId);
    }

    public static PageResult<Map<String, Object>> signups(long id, int page, int size) {
        if (ActivityDao.findById(id) == null) throw new BizException(404, "活动不存在");
        return ActivityDao.signups(id, page, size);
    }

    public static String statusCn(Object st) {
        return switch (String.valueOf(st)) {
            case "DRAFT" -> "草稿";
            case "SIGNUP" -> "报名中";
            case "ONGOING" -> "进行中";
            case "FINISHED" -> "已结束";
            default -> String.valueOf(st);
        };
    }

    // ------------------------------------------------------------ 参数校验
    private static void check(ActivityForm f) {
        if (f == null) throw new BizException(400, "请求参数不能为空");
        Validate.length(f.title, 2, 60, "活动标题");
        Validate.length(f.description, 5, 1000, "活动描述");
        Validate.length(f.organizer, 2, 30, "组织者");
        if (f.status == null) f.status = "DRAFT";
        Validate.in(f.status, STATUS);
        if (f.quota == null) f.quota = 30;
        if (f.points == null) f.points = 0;
        f.title = f.title == null ? "" : f.title;
        f.description = f.description == null ? "" : f.description;
        f.organizer = f.organizer == null ? "" : f.organizer;
        Validate.range(f.quota, 1, 500, "活动名额");
        Validate.range(f.points, 0, 100, "活动积分");
        if (f.regionId != null && RegionDao.findById(f.regionId) == null) throw new BizException(400, "指定的观测区域不存在");
        f.startTime = normTime(f.startTime, "开始时间");
        f.endTime = normTime(f.endTime, "结束时间");
        if (f.endTime.compareTo(f.startTime) <= 0) throw new BizException(400, "结束时间必须晚于开始时间");
        if (!StrUtil.isBlank(f.signupDeadline)) {
            f.signupDeadline = normTime(f.signupDeadline, "报名截止时间");
            if (f.signupDeadline.compareTo(f.endTime) > 0) throw new BizException(400, "报名截止时间不能晚于活动结束时间");
        } else {
            f.signupDeadline = null;
        }
    }

    /** 兼容前端传入的 yyyy-MM-ddTHH:mm 与 yyyy-MM-dd HH:mm:ss 两种格式，统一为后者 */
    private static String normTime(String s, String label) {
        if (StrUtil.isBlank(s)) throw new BizException(400, label + "不能为空");
        String v = s.trim().replace('T', ' ');
        if (v.length() == 10) v = v + " 00:00:00";
        if (v.length() == 16) v = v + ":00";
        try {
            LocalDateTime.parse(v, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            throw new BizException(400, label + "格式不正确");
        }
        return v;
    }
}
