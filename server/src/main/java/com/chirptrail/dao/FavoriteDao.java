package com.chirptrail.dao;

import com.chirptrail.config.Db;

import java.util.List;
import java.util.Map;

/** 物种收藏表 species_favorite 的数据访问 */
public final class FavoriteDao {
    private FavoriteDao() {}

    public static boolean exists(long userId, long speciesId) {
        return Db.count("select count(*) from species_favorite where user_id=? and species_id=?", userId, speciesId) > 0;
    }

    public static int delete(long userId, long speciesId) {
        return Db.update("delete from species_favorite where user_id=? and species_id=?", userId, speciesId);
    }

    public static int insert(long userId, long speciesId) {
        return Db.update("insert ignore into species_favorite (user_id, species_id) values (?,?)", userId, speciesId);
    }

    public static List<Map<String, Object>> list(long userId, int limit) {
        return Db.query("select s.id, s.name_cn as nameCn, s.name_latin as nameLatin, s.category, s.family, s.rarity, s.cover_image as coverImage, s.habitat, f.create_time as favoriteTime "
                + "from species_favorite f join species s on s.id = f.species_id where f.user_id=? order by f.id desc limit ?", userId, limit);
    }

    public static long countBySpecies(long speciesId) {
        return Db.count("select count(*) from species_favorite where species_id=?", speciesId);
    }
}
