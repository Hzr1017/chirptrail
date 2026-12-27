package com.chirptrail.dao;

import com.chirptrail.config.Db;

import java.util.List;
import java.util.Map;

/** 观测区域表 region 的数据访问 */
public final class RegionDao {
    private RegionDao() {}

    public static List<Map<String, Object>> list() {
        return Db.query("select id, name, area_type as areaType, center_lng as centerLng, center_lat as centerLat, radius, description, status, "
                + "(select count(*) from observation o where o.region_id = region.id) as obsCount from region order by id");
    }

    public static List<Map<String, Object>> listEnabled() {
        return Db.query("select id, name, area_type as areaType, center_lng as centerLng, center_lat as centerLat, radius, description from region where status=1 order by id");
    }

    public static Map<String, Object> findById(long id) {
        return Db.one("select id, name, area_type as areaType, center_lng as centerLng, center_lat as centerLat, radius, description, status from region where id=?", id);
    }

    public static long insert(String name, String areaType, double lng, double lat, int radius, String description) {
        return Db.insert("insert into region (name, area_type, center_lng, center_lat, radius, description) values (?,?,?,?,?,?)",
                name, areaType, lng, lat, radius, description);
    }

    public static void update(long id, String name, String areaType, double lng, double lat, int radius, String description, int status) {
        Db.update("update region set name=?, area_type=?, center_lng=?, center_lat=?, radius=?, description=?, status=? where id=?",
                name, areaType, lng, lat, radius, description, status, id);
    }

    public static void delete(long id) {
        Db.update("delete from region where id=?", id);
    }
}
