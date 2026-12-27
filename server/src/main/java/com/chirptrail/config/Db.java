package com.chirptrail.config;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * JDBC 数据访问工具：手写简易连接池 + PreparedStatement 参数绑定 + 行映射 + 事务模板。
 * 全部 SQL 使用 ? 占位符预编译，从根源上防止 SQL 注入。
 */
public final class Db {

    /** 事务回调 */
    public interface TxFunction<T> { T apply() throws Exception; }

    /** 行映射器 */
    public interface RowMapper<T> { T map(Map<String, Object> row); }

    /** 数据库访问异常 */
    public static class DbException extends RuntimeException {
        public DbException(String msg, Throwable cause) { super(msg, cause); }
    }

    private static final ThreadLocal<Connection> TX = new ThreadLocal<>();
    private static final BlockingQueue<Connection> POOL = new LinkedBlockingQueue<>();
    private static int poolSize = 12;
    private static String url;
    private static String user;
    private static String password;

    private Db() {}

    public static synchronized void init(String jdbcUrl, String dbUser, String dbPassword, int size) {
        url = jdbcUrl;
        user = dbUser;
        password = dbPassword;
        poolSize = Math.max(2, size);
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("未找到 MySQL 驱动 mysql-connector-j", e);
        }
        int ok = 0;
        for (int i = 0; i < poolSize; i++) {
            try {
                POOL.offer(open());
                ok++;
            } catch (SQLException e) {
                break;
            }
        }
        if (ok == 0) throw new IllegalStateException("数据库连接失败，请检查 db.url / db.user / db.password 配置");
    }

    private static Connection open() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    private static Connection borrow() throws SQLException {
        Connection tx = TX.get();
        if (tx != null) return tx;
        Connection c = POOL.poll();
        if (c == null) return open();
        try {
            if (!c.isValid(2)) {
                c.close();
                return open();
            }
        } catch (SQLException e) {
            try { c.close(); } catch (SQLException ignored) { }
            return open();
        }
        return c;
    }

    private static void recycle(Connection c) {
        if (c == null || TX.get() == c) return;
        try {
            if (!c.isClosed() && c.getAutoCommit() && POOL.size() < poolSize) {
                POOL.offer(c);
            } else {
                c.close();
            }
        } catch (SQLException ignored) {
            try { c.close(); } catch (SQLException ignored2) { }
        }
    }

    private static void bind(PreparedStatement ps, Object... args) throws SQLException {
        if (args == null) return;
        for (int i = 0; i < args.length; i++) {
            ps.setObject(i + 1, args[i]);
        }
    }

    private static List<Map<String, Object>> mapRows(ResultSet rs) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<>();
        ResultSetMetaData md = rs.getMetaData();
        int cols = md.getColumnCount();
        while (rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= cols; i++) {
                Object v = rs.getObject(i);
                if (v instanceof LocalDateTime ldt) v = ldt.format(com.chirptrail.common.JsonUtil.DT);
                else if (v instanceof java.sql.Timestamp ts) v = ts.toLocalDateTime().format(com.chirptrail.common.JsonUtil.DT);
                else if (v instanceof java.sql.Date d) v = d.toLocalDate().toString();
                else if (v instanceof LocalDate ld) v = ld.toString();
                else if (v instanceof byte[]) v = null;
                else if (v instanceof java.sql.Time t) v = t.toString();
                if (v instanceof BigDecimal bd) v = bd;
                row.put(md.getColumnLabel(i), v);
            }
            list.add(row);
        }
        return list;
    }

    // ------------------------------------------------------------ 查询
    public static List<Map<String, Object>> query(String sql, Object... args) {
        Connection c = null;
        try {
            c = borrow();
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                bind(ps, args);
                try (ResultSet rs = ps.executeQuery()) {
                    return mapRows(rs);
                }
            }
        } catch (SQLException e) {
            throw new DbException("查询失败: " + sql, e);
        } finally {
            recycle(c);
        }
    }

    public static <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
        List<Map<String, Object>> rows = query(sql, args);
        List<T> out = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) out.add(mapper.map(r));
        return out;
    }

    public static Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> rows = query(sql, args);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public static <T> T one(String sql, RowMapper<T> mapper, Object... args) {
        List<Map<String, Object>> rows = query(sql, args);
        return rows.isEmpty() ? null : mapper.map(rows.get(0));
    }

    public static long count(String sql, Object... args) {
        Map<String, Object> row = one(sql, args);
        if (row == null) return 0;
        Object v = row.values().iterator().next();
        return v == null ? 0 : ((Number) v).longValue();
    }

    // ------------------------------------------------------------ 写入
    public static int update(String sql, Object... args) {
        Connection c = null;
        try {
            c = borrow();
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                bind(ps, args);
                return ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new DbException("更新失败: " + sql, e);
        } finally {
            recycle(c);
        }
    }

    /** 插入并返回自增主键 */
    public static long insert(String sql, Object... args) {
        Connection c = null;
        try {
            c = borrow();
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                bind(ps, args);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    return rs.next() ? rs.getLong(1) : 0;
                }
            }
        } catch (SQLException e) {
            throw new DbException("插入失败: " + sql, e);
        } finally {
            recycle(c);
        }
    }

    /** 执行多条 SQL（用于初始化脚本，仅调试用） */
    public static void execute(String sql) {
        Connection c = null;
        try {
            c = borrow();
            try (Statement st = c.createStatement()) {
                st.execute(sql);
            }
        } catch (SQLException e) {
            throw new DbException("执行失败: " + sql, e);
        } finally {
            recycle(c);
        }
    }

    // ------------------------------------------------------------ 事务
    /**
     * 编程式事务：回调内所有 Db 调用共享同一个连接，正常结束提交，异常回滚。
     * 支持嵌套调用（内层直接复用外层事务）。
     */
    public static <T> T tx(TxFunction<T> fn) {
        if (TX.get() != null) {
            try {
                return fn.apply();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new DbException("事务执行失败", e);
            }
        }
        Connection c = null;
        try {
            c = borrow();
            c.setAutoCommit(false);
            TX.set(c);
            T result = fn.apply();
            c.commit();
            return result;
        } catch (RuntimeException e) {
            rollback(c);
            throw e;
        } catch (Exception e) {
            rollback(c);
            throw new DbException("事务执行失败", e);
        } finally {
            TX.remove();
            if (c != null) {
                try { c.setAutoCommit(true); } catch (SQLException ignored) { }
                recycle(c);
            }
        }
    }

    private static void rollback(Connection c) {
        if (c == null) return;
        try { c.rollback(); } catch (SQLException ignored) { }
    }

    public static int poolIdle() { return POOL.size(); }
}
