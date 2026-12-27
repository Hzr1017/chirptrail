package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.PageResult;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.Validate;
import com.chirptrail.config.Db;
import com.chirptrail.dao.FavoriteDao;
import com.chirptrail.dao.ObservationDao;
import com.chirptrail.dao.SpeciesDao;
import com.chirptrail.dto.SpeciesForm;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 物种知识库服务：分页检索、详情、新增、编辑、下架、删除、封面图、收藏 */
public final class SpeciesService {
    private SpeciesService() {}

    private static final List<String> CATEGORIES = List.of("昆虫", "鸟类", "植物", "两栖爬行", "真菌");
    private static final List<String> RARITIES = List.of("常见", "少见", "珍稀");

    public static PageResult<Map<String, Object>> page(String keyword, String category, String rarity, Integer status, int page, int size) {
        return SpeciesDao.page(keyword, category, rarity, status, page, size);
    }

    public static Map<String, Object> detail(long id, long userId) {
        Map<String, Object> sp = SpeciesDao.findById(id);
        if (sp == null) throw new BizException(404, "物种不存在");
        SpeciesDao.incrView(id);
        Map<String, Object> out = new LinkedHashMap<>(sp);
        out.put("favorited", userId > 0 && FavoriteDao.exists(userId, id));
        out.put("favoriteCount", FavoriteDao.countBySpecies(id));
        out.put("recentObservations", Db.query("select o.id, o.observed_at as observedAt, o.region_id as regionId, r.name as regionName, u.nickname as userNickname, "
                + "o.count, (select i.url from observation_image i where i.observation_id = o.id limit 1) as cover "
                + "from observation o left join region r on r.id=o.region_id left join sys_user u on u.id=o.user_id "
                + "where o.species_id=? and o.status='APPROVED' order by o.observed_at desc limit 4", id));
        return out;
    }

    public static long create(SpeciesForm f, long operatorId) {
        validate(f, true);
        if (SpeciesDao.findByName(f.nameCn) != null) throw new BizException(409, "物种「" + f.nameCn + "」已存在");
        return SpeciesDao.insert(f.nameCn, StrUtil.trim(f.nameLatin), f.category, StrUtil.trim(f.family), StrUtil.trim(f.aliases), StrUtil.trim(f.habitat),
                StrUtil.trim(f.appearance), StrUtil.trim(f.protectionLevel), f.rarity, StrUtil.trim(f.description), f.aiClassIndex, operatorId);
    }

    public static void update(long id, SpeciesForm f) {
        Map<String, Object> old = SpeciesDao.findById(id);
        if (old == null) throw new BizException(404, "物种不存在");
        validate(f, false);
        Map<String, Object> same = SpeciesDao.findByName(f.nameCn);
        if (same != null && ((Number) same.get("id")).longValue() != id) throw new BizException(409, "物种「" + f.nameCn + "」已存在");
        if (f.aiClassIndex != null && (f.aiClassIndex < 0 || f.aiClassIndex > 999)) throw new BizException(400, "ImageNet 类别索引须在 0~999 之间");
        SpeciesDao.update(id, f.nameCn, StrUtil.trim(f.nameLatin), f.category, StrUtil.trim(f.family), StrUtil.trim(f.aliases), StrUtil.trim(f.habitat),
                StrUtil.trim(f.appearance), StrUtil.trim(f.protectionLevel), f.rarity, StrUtil.trim(f.description), f.aiClassIndex, f.status == null ? 1 : f.status);
    }

    private static void validate(SpeciesForm f, boolean creating) {
        if (f == null) throw new BizException(400, "请求参数不能为空");
        f.nameCn = Validate.length(f.nameCn, 2, 24, "物种中文名");
        Validate.isTrue(f.category != null && CATEGORIES.contains(f.category), "类群须为：昆虫、鸟类、植物、两栖爬行、真菌");
        if (StrUtil.isBlank(f.rarity)) f.rarity = "常见";
        Validate.isTrue(RARITIES.contains(f.rarity), "稀有度须为：常见、少见、珍稀");
        if (StrUtil.isBlank(f.protectionLevel)) f.protectionLevel = "无";
        if (f.nameLatin != null && f.nameLatin.length() > 80) throw new BizException(400, "拉丁学名不能超过 80 字");
        if (f.appearance != null && f.appearance.length() > 500) throw new BizException(400, "形态特征不能超过 500 字");
        if (f.description != null && f.description.length() > 800) throw new BizException(400, "科普简介不能超过 800 字");
        if (creating && StrUtil.isBlank(f.description)) throw new BizException(400, "请填写科普简介");
    }

    public static void delete(long id) {
        if (SpeciesDao.findById(id) == null) throw new BizException(404, "物种不存在");
        long refs = Db.count("select count(*) from observation where species_id=? or ai_top1_species_id=?", id, id);
        if (refs > 0) throw new BizException(409, "该物种已被 " + refs + " 条观测记录引用，无法删除，可改为下架");
        Db.update("delete from species_favorite where species_id=?", id);
        SpeciesDao.delete(id);
    }

    public static void updateStatus(long id, int status) {
        if (SpeciesDao.findById(id) == null) throw new BizException(404, "物种不存在");
        SpeciesDao.updateStatus(id, status == 0 ? 0 : 1);
    }

    public static void setCover(long id, String url) {
        if (SpeciesDao.findById(id) == null) throw new BizException(404, "物种不存在");
        SpeciesDao.updateCover(id, url);
    }

    public static List<Map<String, Object>> list(String category) {
        if (StrUtil.isBlank(category)) return SpeciesDao.listEnabled();
        return SpeciesDao.findByCategory(category, 200);
    }

    /** 各类群物种数量统计 */
    public static List<Map<String, Object>> categoryStats() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (String c : CATEGORIES) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", c);
            m.put("speciesCount", SpeciesDao.countCategory(c));
            out.add(m);
        }
        return out;
    }

    public static boolean toggleFavorite(long userId, long speciesId) {
        if (SpeciesDao.findById(speciesId) == null) throw new BizException(404, "物种不存在");
        if (FavoriteDao.exists(userId, speciesId)) {
            FavoriteDao.delete(userId, speciesId);
            return false;
        }
        FavoriteDao.insert(userId, speciesId);
        return true;
    }

    public static List<Map<String, Object>> favorites(long userId) { return FavoriteDao.list(userId, 50); }
}
