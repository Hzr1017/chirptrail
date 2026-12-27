package com.chirptrail.dao;

import com.chirptrail.common.PageResult;
import com.chirptrail.config.Db;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 公告表 notice 的数据访问 */
public final class NoticeDao {
    private NoticeDao() {}

    public static PageResult<Map<String, Object>> page(String keyword, Integer status, String type, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) { where.append(" and title like ?"); args.add("%" + keyword.trim() + "%"); }
        if (status != null) { where.append(" and status=?"); args.add(status); }
        if (type != null && !type.isBlank()) { where.append(" and type=?"); args.add(type); }
        long total = Db.count("select count(*) from notice" + where, args.toArray());
        args.add((page - 1) * size);
        args.add(size);
        List<Map<String, Object>> rows = Db.query("select id, title, content, type, status, top, views, create_by as createBy, publish_time as publishTime, create_time as createTime "
                + "from notice" + where + " order by top desc, publish_time desc, id desc limit ?,?", args.toArray());
        return PageResult.of(total, page, size, rows);
    }

    public static List<Map<String, Object>> listPublished(int limit) {
        return Db.query("select id, title, type, top, views, publish_time as publishTime, left(content, 80) as summary from notice where status=1 order by top desc, publish_time desc limit ?", limit);
    }

    public static Map<String, Object> findById(long id) {
        return Db.one("select id, title, content, type, status, top, views, publish_time as publishTime, create_time as createTime from notice where id=?", id);
    }

    public static long insert(String title, String content, String type, int status, int top, long createBy) {
        return Db.insert("insert into notice (title, content, type, status, top, create_by, publish_time) values (?,?,?,?,?,?, now())", title, content, type, status, top, createBy);
    }

    public static void update(long id, String title, String content, String type, int status, int top) {
        Db.update("update notice set title=?, content=?, type=?, status=?, top=? where id=?", title, content, type, status, top, id);
    }

    public static void delete(long id) { Db.update("delete from notice where id=?", id); }

    public static void incrView(long id) { Db.update("update notice set views = views + 1 where id=?", id); }
}
