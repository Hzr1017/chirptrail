package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.PageResult;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.Validate;
import com.chirptrail.dao.UserDao;

import java.util.List;
import java.util.Map;

import org.mindrot.jbcrypt.BCrypt;

/** 用户管理服务（管理员）：分页、新增、编辑、启停、重置密码、删除 */
public final class UserService {
    private UserService() {}

    private static final List<String> ROLES = List.of("USER", "EXPERT", "ADMIN");

    public static PageResult<Map<String, Object>> page(String keyword, String role, Integer status, int page, int size) {
        return UserDao.page(keyword, role, status, page, size);
    }

    public static long create(String username, String nickname, String role, String email, String phone, String password) {
        username = Validate.username(username);
        nickname = Validate.length(nickname, 2, 16, "昵称");
        if (!ROLES.contains(role)) throw new BizException(400, "角色须为 USER / EXPERT / ADMIN");
        password = Validate.password(password == null || password.isBlank() ? "123456abc" : password);
        if (!StrUtil.isBlank(email) && !email.matches("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$")) throw new BizException(400, "邮箱格式不正确");
        if (UserDao.findByUsername(username) != null) throw new BizException(409, "账号已存在");
        return UserDao.insert(username, BCrypt.hashpw(password, BCrypt.gensalt(10)), nickname, role, StrUtil.trim(email), StrUtil.trim(phone));
    }

    public static void update(long id, String nickname, String role, String email, String phone, String bio) {
        Map<String, Object> u = UserDao.findById(id);
        if (u == null) throw new BizException(404, "用户不存在");
        nickname = Validate.length(nickname, 2, 16, "昵称");
        if (!ROLES.contains(role)) throw new BizException(400, "角色须为 USER / EXPERT / ADMIN");
        if (id == 1 && !"ADMIN".equals(role)) throw new BizException(409, "内置管理员账号不可降级");
        UserDao.updateByAdmin(id, nickname, role, StrUtil.trim(email), StrUtil.trim(phone), StrUtil.trimTo(bio, 200));
    }

    public static void updateStatus(long id, int status, long operatorId) {
        if (status != 0 && status != 1) throw new BizException(400, "状态取值不合法");
        if (id == operatorId) throw new BizException(409, "不能停用当前登录账号");
        if (id == 1) throw new BizException(409, "内置管理员账号不可停用");
        if (UserDao.findById(id) == null) throw new BizException(404, "用户不存在");
        UserDao.updateStatus(id, status);
    }

    public static String resetPassword(long id) {
        if (UserDao.findById(id) == null) throw new BizException(404, "用户不存在");
        UserDao.updatePassword(id, BCrypt.hashpw("123456abc", BCrypt.gensalt(10)));
        return "123456abc";
    }

    public static void delete(long id, long operatorId) {
        if (id == operatorId) throw new BizException(409, "不能删除当前登录账号");
        if (id == 1) throw new BizException(409, "内置管理员账号不可删除");
        if (UserDao.findById(id) == null) throw new BizException(404, "用户不存在");
        UserDao.delete(id);
    }

    public static List<Map<String, Object>> options(String role) { return UserDao.options(role); }

    public static List<Map<String, Object>> ranking(int limit) { return UserDao.ranking(Math.min(50, Math.max(1, limit))); }
}
