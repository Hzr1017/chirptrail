package com.chirptrail.dao;

import com.chirptrail.config.Db;

import java.util.List;
import java.util.Map;

/** 观测图片表 observation_image 的数据访问 */
public final class ImageDao {
    private ImageDao() {}

    public static long insert(long userId, String url, String originalName, int sizeKb, int width, int height, String md5) {
        return Db.insert("insert into observation_image (user_id, url, original_name, size_kb, width, height, md5) values (?,?,?,?,?,?,?)",
                userId, url, originalName, sizeKb, width, height, md5);
    }

    public static Map<String, Object> findById(long id) {
        return Db.one("select id, observation_id as observationId, user_id as userId, url, original_name as originalName, size_kb as sizeKb, width, height, md5 from observation_image where id=?", id);
    }

    /** 统计属于当前用户且尚未绑定观测记录的图片数量（防止越权引用他人图片） */
    public static long countOwnedUnbound(List<Long> ids, long userId) {
        if (ids == null || ids.isEmpty()) return 0;
        String in = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        Object[] args = new Object[ids.size() + 1];
        args[0] = userId;
        for (int i = 0; i < ids.size(); i++) args[i + 1] = ids.get(i);
        return Db.count("select count(*) from observation_image where user_id=? and observation_id is null and id in (" + in + ")", args);
    }

    public static void bindObservation(List<Long> ids, long observationId) {
        if (ids == null || ids.isEmpty()) return;
        for (Long id : ids) {
            Db.update("update observation_image set observation_id=? where id=? and observation_id is null", observationId, id);
        }
    }
}
