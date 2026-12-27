package com.chirptrail.dao;

import com.chirptrail.common.PageResult;
import com.chirptrail.config.Db;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 数据字典表 dict_data 的数据访问（AI 提示词模板 / 系统参数 / 类群字典） */
public final class DictDao {
    private DictDao() {}

    public static List<Map<String, Object>> listByType(String type) {
        return Db.query("select id, dict_type as dictType, dict_label as dictLabel, dict_value as dictValue, sort, remark, status, update_time as updateTime "
                + "from dict_data where dict_type=? and status=1 order by sort asc, id asc", type);
    }

    public static List<Map<String, Object>> listAllByType(String type) {
        return Db.query("select id, dict_type as dictType, dict_label as dictLabel, dict_value as dictValue, sort, remark, status, update_time as updateTime "
                + "from dict_data where dict_type=? order by sort asc, id asc", type);
    }

    public static Map<String, Object> findByTypeLabel(String type, String label) {
        return Db.one("select id, dict_type as dictType, dict_label as dictLabel, dict_value as dictValue, sort, remark, status from dict_data where dict_type=? and dict_label=?", type, label);
    }

    public static String value(String type, String label, String def) {
        Map<String, Object> m = Db.one("select dict_value from dict_data where dict_type=? and dict_label=? and status=1", type, label);
        return m == null ? def : String.valueOf(m.get("dict_value"));
    }

    public static PageResult<Map<String, Object>> page(String dictType, String keyword, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        if (dictType != null && !dictType.isBlank()) { where.append(" and dict_type=?"); args.add(dictType); }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" and (dict_label like ? or remark like ? or dict_value like ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k);
        }
        long total = Db.count("select count(*) from dict_data" + where, args.toArray());
        List<Object> pa = new ArrayList<>(args);
        pa.add((page - 1) * size);
        pa.add(size);
        List<Map<String, Object>> rows = Db.query("select id, dict_type as dictType, dict_label as dictLabel, dict_value as dictValue, sort, remark, status, update_time as updateTime from dict_data"
                + where + " order by dict_type, sort asc, id asc limit ?,?", pa.toArray());
        return PageResult.of(total, page, size, rows);
    }

    public static long insert(String type, String label, String value, int sort, String remark, int status) {
        return Db.insert("insert into dict_data (dict_type, dict_label, dict_value, sort, remark, status) values (?,?,?,?,?,?)",
                type, label, value, sort, remark, status);
    }

    public static void update(long id, String label, String value, int sort, String remark, int status) {
        Db.update("update dict_data set dict_label=?, dict_value=?, sort=?, remark=?, status=? where id=?", label, value, sort, remark, status, id);
    }

    public static void delete(long id) { Db.update("delete from dict_data where id=?", id); }
}
