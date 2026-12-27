package com.chirptrail.dao;

import com.chirptrail.common.PageResult;
import com.chirptrail.config.Db;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 用户评价反馈表 feedback 的数据访问 */
public final class FeedbackDao {
    private FeedbackDao() {}

    public static long insert(long userId, String type, int rating, String content) {
        return Db.insert("insert into feedback (user_id, type, rating, content) values (?,?,?,?)", userId, type, rating, content);
    }

    public static PageResult<Map<String, Object>> page(Integer status, String type, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        if (status != null) { where.append(" and f.status=?"); args.add(status); }
        if (type != null && !type.isBlank()) { where.append(" and f.type=?"); args.add(type); }
        long total = Db.count("select count(*) from feedback f" + where, args.toArray());
        args.add((page - 1) * size);
        args.add(size);
        List<Map<String, Object>> rows = Db.query("select f.id, f.user_id as userId, u.nickname as userNickname, u.avatar as userAvatar, f.type, f.rating, f.content, "
                + "f.reply, f.reply_time as replyTime, ru.nickname as replyUserName, f.status, f.create_time as createTime from feedback f "
                + "left join sys_user u on u.id=f.user_id left join sys_user ru on ru.id=f.reply_by" + where + " order by f.id desc limit ?,?", args.toArray());
        return PageResult.of(total, page, size, rows);
    }

    public static List<Map<String, Object>> myList(long userId, int limit) {
        return Db.query("select id, type, rating, content, reply, reply_time as replyTime, status, create_time as createTime from feedback where user_id=? order by id desc limit ?", userId, limit);
    }

    public static void reply(long id, String reply, long replyBy) {
        Db.update("update feedback set reply=?, reply_by=?, reply_time=now(), status=1 where id=?", reply, replyBy, id);
    }

    public static Map<String, Object> stats() {
        return Db.one("select count(*) total, ifnull(sum(status=0),0) pending, ifnull(round(avg(rating),1),0) avgRating, ifnull(sum(status=1),0) replied from feedback");
    }

    public static void delete(long id) { Db.update("delete from feedback where id=?", id); }

    public static Map<String, Object> findById(long id) { return Db.one("select id, user_id as userId from feedback where id=?", id); }
}
