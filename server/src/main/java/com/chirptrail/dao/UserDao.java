package com.chirptrail.dao;

import com.chirptrail.common.PageResult;
import com.chirptrail.config.Db;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 用户表 sys_user 的数据访问 */
public final class UserDao {
    private UserDao() {}

    private static final String COLS = "id, username, password, nickname, avatar, role, email, phone, bio, points, status, "
            + "last_login_time as lastLoginTime, last_login_ip as lastLoginIp, create_time as createTime";

    public static Map<String, Object> findByUsername(String username) {
        return Db.one("select " + COLS + " from sys_user where username = ?", username);
    }

    public static Map<String, Object> findById(long id) {
        return Db.one("select " + COLS + " from sys_user where id = ?", id);
    }

    public static Map<String, Object> findBrief(long id) {
        return Db.one("select id, username, nickname, avatar, role, points from sys_user where id = ?", id);
    }

    public static long insert(String username, String password, String nickname, String role, String email, String phone) {
        return Db.insert("insert into sys_user (username, password, nickname, role, email, phone) values (?,?,?,?,?,?)",
                username, password, nickname, role, email, phone);
    }

    public static void updateProfile(long id, String nickname, String email, String phone, String bio) {
        Db.update("update sys_user set nickname=?, email=?, phone=?, bio=? where id=?", nickname, email, phone, bio, id);
    }

    public static void updateAvatar(long id, String avatar) {
        Db.update("update sys_user set avatar=? where id=?", avatar, id);
    }

    public static void updatePassword(long id, String password) {
        Db.update("update sys_user set password=? where id=?", password, id);
    }

    public static void updateLogin(long id, String ip) {
        Db.update("update sys_user set last_login_time=?, last_login_ip=? where id=?", LocalDateTime.now(), ip, id);
    }

    public static void updateByAdmin(long id, String nickname, String role, String email, String phone, String bio) {
        Db.update("update sys_user set nickname=?, role=?, email=?, phone=?, bio=? where id=?", nickname, role, email, phone, bio, id);
    }

    public static void updateStatus(long id, int status) {
        Db.update("update sys_user set status=? where id=?", status, id);
    }

    public static void addPoints(long id, int points) {
        Db.update("update sys_user set points = points + ? where id=?", points, id);
    }

    public static void delete(long id) {
        Db.update("delete from sys_user where id=?", id);
    }

    /** 用户分页：按账号 / 昵称模糊、角色、状态筛选 */
    public static PageResult<Map<String, Object>> page(String keyword, String role, Integer status, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            where.append(" and (username like ? or nickname like ? or email like ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k);
        }
        if (role != null && !role.isBlank()) { where.append(" and role = ?"); args.add(role); }
        if (status != null) { where.append(" and status = ?"); args.add(status); }
        long total = Db.count("select count(*) from sys_user" + where, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add((page - 1) * size);
        pageArgs.add(size);
        List<Map<String, Object>> records = Db.query(
                "select id, username, nickname, avatar, role, email, phone, bio, points, status, last_login_time as lastLoginTime, "
                        + "last_login_ip as lastLoginIp, create_time as createTime from sys_user" + where + " order by id asc limit ?,?",
                pageArgs.toArray());
        return PageResult.of(total, page, size, records);
    }

    /** 积分排行榜 */
    public static List<Map<String, Object>> ranking(int limit) {
        return Db.query("select id, nickname, avatar, role, points, "
                + "(select count(*) from observation o where o.user_id = u.id and o.status='APPROVED') as approvedCount "
                + "from sys_user u where status=1 order by points desc, approvedCount desc limit ?", limit);
    }

    /** 按角色列出下拉选项 */
    public static List<Map<String, Object>> options(String role) {
        if (role == null || role.isBlank()) {
            return Db.query("select id, nickname as name, role from sys_user where status=1 order by id");
        }
        return Db.query("select id, nickname as name, role from sys_user where status=1 and role=? order by id", role);
    }

    public static long countAll() { return Db.count("select count(*) from sys_user"); }

    public static long countActive(int days) {
        return Db.count("select count(distinct user_id) from observation where create_time >= date_sub(now(), interval ? day)", days);
    }
}
