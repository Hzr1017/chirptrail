package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.Validate;
import com.chirptrail.dao.RegionDao;

import java.util.List;
import java.util.Map;

/** 观测区域服务：校园样区维护 */
public final class RegionService {
    private RegionService() {}

    public static List<Map<String, Object>> list() { return RegionDao.list(); }

    public static List<Map<String, Object>> enabled() { return RegionDao.listEnabled(); }

    public static long create(String name, String areaType, Double lng, Double lat, Integer radius, String description) {
        Validate.length(name, 2, 30, "区域名称");
        Double x = Validate.notNull(lng, "经度不能为空");
        Double y = Validate.notNull(lat, "纬度不能为空");
        Validate.isTrue(x >= -180 && x <= 180, "经度取值范围 -180~180");
        Validate.isTrue(y >= -90 && y <= 90, "纬度取值范围 -90~90");
        int r = Validate.range(radius == null ? 200 : radius, 20, 5000, "覆盖半径");
        return RegionDao.insert(name.trim(), StrUtil.trimTo(areaType, 20), x, y, r, StrUtil.trimTo(description, 200));
    }

    public static void update(long id, String name, String areaType, Double lng, Double lat, Integer radius, String description, Integer status) {
        if (RegionDao.findById(id) == null) throw new BizException(404, "区域不存在");
        Validate.length(name, 2, 30, "区域名称");
        Double x = Validate.notNull(lng, "经度不能为空");
        Double y = Validate.notNull(lat, "纬度不能为空");
        Validate.isTrue(x >= -180 && x <= 180, "经度取值范围 -180~180");
        Validate.isTrue(y >= -90 && y <= 90, "纬度取值范围 -90~90");
        int r = Validate.range(radius == null ? 200 : radius, 20, 5000, "覆盖半径");
        int st = status == null ? 1 : status;
        Validate.isTrue(st == 0 || st == 1, "状态不合法");
        RegionDao.update(id, name.trim(), StrUtil.trimTo(areaType, 20), x, y, r, StrUtil.trimTo(description, 200), st);
    }

    public static void delete(long id) {
        Map<String, Object> r = RegionDao.findById(id);
        if (r == null) throw new BizException(404, "区域不存在");
        List<Map<String, Object>> rows = com.chirptrail.config.Db.query("select count(*) as c from observation where region_id=?", id);
        long c = rows.isEmpty() ? 0 : ((Number) rows.get(0).get("c")).longValue();
        if (c > 0) throw new BizException(409, "该区域下已有 " + c + " 条观测记录，无法删除，可改为停用");
        RegionDao.delete(id);
    }
}
