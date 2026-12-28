package com.chirptrail.dao;

import com.chirptrail.common.PageResult;
import com.chirptrail.config.Db;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 物种表 species 的数据访问 */
public final class SpeciesDao {
    private SpeciesDao() {}

    public static final String COLS = "id, name_cn as nameCn, name_latin as nameLatin, category, family, aliases, habitat, appearance, "
            + "protection_level as protectionLevel, rarity, description, cover_image as coverImage, ai_class_index as aiClassIndex, "
            + "view_count as viewCount, status, create_by as createBy, create_time as createTime, update_time as updateTime";

    public static PageResult<Map<String, Object>> page(String keyword, String category, String rarity, Integer status, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            where.append(" and (s.name_cn like ? or s.name_latin like ? or s.aliases like ? or s.family like ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k); args.add(k);
        }
        if (category != null && !category.isBlank()) { where.append(" and s.category=?"); args.add(category); }
        if (rarity != null && !rarity.isBlank()) { where.append(" and s.rarity=?"); args.add(rarity); }
        if (status != null) { where.append(" and s.status=?"); args.add(status); }
        long total = Db.count("select count(*) from species s" + where, args.toArray());
        List<Object> pa = new ArrayList<>(args);
        pa.add((page - 1) * size);
        pa.add(size);
        List<Map<String, Object>> rows = Db.query("select s.id, s.name_cn as nameCn, s.name_latin as nameLatin, s.category, s.family, s.aliases, "
                + "s.habitat, s.appearance, s.protection_level as protectionLevel, s.rarity, s.description, s.cover_image as coverImage, "
                + "s.ai_class_index as aiClassIndex, s.view_count as viewCount, s.status, s.create_time as createTime, s.update_time as updateTime, "
                + "(select count(*) from observation o where o.species_id = s.id and o.status='APPROVED') as obsCount "
                + "from species s" + where + " order by s.id asc limit ?,?", pa.toArray());
        return PageResult.of(total, page, size, rows);
    }

    public static Map<String, Object> findById(long id) {
        Map<String, Object> m = Db.one("select " + COLS + ", (select count(*) from observation o where o.species_id = species.id and o.status='APPROVED') as obsCount from species where id=?", id);
        if (m != null) {
            m.put("aliases", m.get("aliases"));
        }
        return m;
    }

    public static Map<String, Object> findByName(String nameCn) {
        return Db.one("select " + COLS + " from species where name_cn=?", nameCn);
    }

    public static List<Map<String, Object>> findByCategory(String category, int limit) {
        return Db.query("select id, name_cn as nameCn, name_latin as nameLatin, category, family, aliases, habitat, rarity, ai_class_index as aiClassIndex "
                + "from species where status=1 and category=? order by id limit ?", category, limit);
    }

    public static List<Map<String, Object>> listEnabled() {
        return Db.query("select id, name_cn as nameCn, name_latin as nameLatin, category, family, aliases, habitat, appearance, description, cover_image as coverImage, rarity, protection_level as protectionLevel, ai_class_index as aiClassIndex "
                + "from species where status=1 order by id");
    }

    /** 用于图像识别映射：按 ImageNet 类别索引查物种 */
    public static List<Map<String, Object>> listForAiMap() {
        return Db.query("select id, name_cn as nameCn, name_latin as nameLatin, category, family, aliases, habitat, rarity, ai_class_index as aiClassIndex "
                + "from species where status=1 and ai_class_index is not null");
    }

    public static long insert(String nameCn, String nameLatin, String category, String family, String aliases, String habitat,
                              String appearance, String protectionLevel, String rarity, String description, Integer aiClassIndex, Long createBy) {
        return Db.insert("insert into species (name_cn,name_latin,category,family,aliases,habitat,appearance,protection_level,rarity,description,ai_class_index,create_by) "
                        + "values (?,?,?,?,?,?,?,?,?,?,?,?)",
                nameCn, nameLatin, category, family, aliases, habitat, appearance, protectionLevel, rarity, description, aiClassIndex, createBy);
    }

    public static void update(long id, String nameCn, String nameLatin, String category, String family, String aliases, String habitat,
                              String appearance, String protectionLevel, String rarity, String description, Integer aiClassIndex, Integer status) {
        Db.update("update species set name_cn=?,name_latin=?,category=?,family=?,aliases=?,habitat=?,appearance=?,protection_level=?,rarity=?,description=?,ai_class_index=?,status=? where id=?",
                nameCn, nameLatin, category, family, aliases, habitat, appearance, protectionLevel, rarity, description, aiClassIndex, status, id);
    }

    public static void updateCover(long id, String cover) {
        Db.update("update species set cover_image=? where id=?", cover, id);
    }

    public static void updateStatus(long id, int status) {
        Db.update("update species set status=? where id=?", status, id);
    }

    public static void delete(long id) {
        Db.update("delete from species where id=?", id);
    }

    public static void incrView(long id) {
        Db.update("update species set view_count = view_count + 1 where id=?", id);
    }

    public static long countAll() { return Db.count("select count(*) from species where status=1"); }

    public static long countCategory(String category) { return Db.count("select count(*) from species where category=?", category); }
}
