package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.JwtUtil;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.UserContext;
import com.chirptrail.common.Validate;
import com.chirptrail.config.AppConfig;
import com.chirptrail.dao.UserDao;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.mindrot.jbcrypt.BCrypt;

/**
 * 认证服务：图形验证码、登录（失败锁定）、注册、演示一键登录、退出、个人资料与密码修改。
 */
public final class AuthService {
    private AuthService() {}

    /** 验证码缓存：captchaId -> [答案, 过期时间戳] */
    private static final Map<String, Object[]> CAPTCHA = new ConcurrentHashMap<>();
    /** 登录失败记录：username -> 最近失败时间队列（用于 10 分钟内超过 5 次锁定） */
    private static final Map<String, Deque<Long>> FAILS = new ConcurrentHashMap<>();

    // ------------------------------------------------------------ 验证码
    public static Map<String, Object> captcha() {
        int a = ThreadLocalRandom.current().nextInt(1, 10);
        int b = ThreadLocalRandom.current().nextInt(1, 10);
        boolean plus = ThreadLocalRandom.current().nextBoolean();
        if (!plus && a < b) { int t = a; a = b; b = t; }
        int ans = plus ? a + b : a - b;
        String expr = a + (plus ? " + " : " − ") + b + " = ?";
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        CAPTCHA.put(id, new Object[]{String.valueOf(ans), System.currentTimeMillis() + 5 * 60 * 1000L});
        // 清理过期验证码
        if (CAPTCHA.size() > 500) {
            long now = System.currentTimeMillis();
            CAPTCHA.entrySet().removeIf(e -> ((Long) e.getValue()[1]) < now);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("captchaId", id);
        out.put("image", "data:image/png;base64," + drawCaptcha(expr));
        out.put("tip", "请输入算式结果");
        return out;
    }

    /** 使用 Java2D 绘制算术验证码图片，返回 Base64（PNG） */
    private static String drawCaptcha(String text) {
        int w = 116, h = 40;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(240, 248, 244));
        g.fillRect(0, 0, w, h);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 5; i++) {
            g.setColor(new Color(120 + r.nextInt(100), 180 + r.nextInt(60), 140 + r.nextInt(80)));
            g.drawLine(r.nextInt(w), r.nextInt(h), r.nextInt(w), r.nextInt(h));
        }
        g.setColor(new Color(31, 107, 79));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
        AffineTransform old = g.getTransform();
        g.rotate(Math.toRadians(-3));
        g.drawString(text, 8, 27);
        g.setTransform(old);
        for (int i = 0; i < 30; i++) {
            g.setColor(new Color(90 + r.nextInt(120), 140 + r.nextInt(100), 110 + r.nextInt(100)));
            g.fillOval(r.nextInt(w), r.nextInt(h), 2, 2);
        }
        g.dispose();
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", bos);
            return Base64.getEncoder().encodeToString(bos.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void checkCaptcha(String captchaId, String captchaCode) {
        if (!AppConfig.getBool("security.captcha-enabled", true)) return;
        if (StrUtil.isBlank(captchaId) || StrUtil.isBlank(captchaCode)) throw new BizException(400, "请输入验证码");
        Object[] v = CAPTCHA.remove(captchaId);
        if (v == null || ((Long) v[1]) < System.currentTimeMillis()) throw new BizException(400, "验证码已过期，请点击刷新");
        if (!String.valueOf(v[0]).equals(captchaCode.trim())) throw new BizException(400, "验证码错误");
    }

    // ------------------------------------------------------------ 登录
    public static Map<String, Object> login(String username, String password, String captchaId, String captchaCode, String ip, String ua) {
        username = StrUtil.trim(username);
        if (username.isEmpty() || StrUtil.isBlank(password)) throw new BizException(400, "请输入账号和密码");
        checkCaptcha(captchaId, captchaCode);
        // 失败次数限制：同一账号 10 分钟内最多失败 5 次
        Deque<Long> q = FAILS.computeIfAbsent(username, k -> new ArrayDeque<>());
        synchronized (q) {
            long now = System.currentTimeMillis();
            while (!q.isEmpty() && now - q.peekFirst() > 10 * 60 * 1000L) q.pollFirst();
            if (q.size() >= 5) throw new BizException(429, "登录失败次数过多，请 10 分钟后再试");
        }
        Map<String, Object> u = UserDao.findByUsername(username);
        if (u == null || !BCrypt.checkpw(password, String.valueOf(u.get("password")))) {
            synchronized (q) { q.addLast(System.currentTimeMillis()); }
            LogService.login(u == null ? null : ((Number) u.get("id")).longValue(), username, ip, ua, LogService.browser(ua), LogService.os(ua), false, "账号或密码错误");
            throw new BizException(400, "账号或密码错误");
        }
        if (((Number) u.get("status")).intValue() == 0) {
            LogService.login(((Number) u.get("id")).longValue(), username, ip, ua, LogService.browser(ua), LogService.os(ua), false, "账号已停用");
            throw new BizException(403, "账号已被停用，请联系管理员");
        }
        long uid = ((Number) u.get("id")).longValue();
        UserDao.updateLogin(uid, ip);
        FAILS.remove(username);
        LogService.login(uid, username, ip, ua, LogService.browser(ua), LogService.os(ua), true, "登录成功");
        return issue(u);
    }

    /** 演示环境一键登录：仅在 app.demo-mode=true 时可用，生产环境关闭 */
    public static Map<String, Object> demoLogin(String role, String ip, String ua) {
        if (!AppConfig.getBool("app.demo-mode", true)) throw new BizException(403, "演示模式未开启");
        String un = switch (role == null ? "" : role.toUpperCase()) {
            case "ADMIN" -> "admin";
            case "EXPERT" -> "expert01";
            default -> "xianghz";
        };
        Map<String, Object> u = UserDao.findByUsername(un);
        if (u == null) throw new BizException(404, "演示账号不存在");
        LogService.login(((Number) u.get("id")).longValue(), un, ip, ua, LogService.browser(ua), LogService.os(ua), true, "演示账号登录");
        return issue(u);
    }

    private static Map<String, Object> issue(Map<String, Object> u) {
        String role = String.valueOf(u.get("role"));
        String token = JwtUtil.create(((Number) u.get("id")).longValue(), String.valueOf(u.get("username")), role);
        u.remove("password");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", token);
        out.put("user", u);
        return out;
    }

    // ------------------------------------------------------------ 注册
    public static Map<String, Object> register(String username, String password, String nickname, String email, String ip, String ua) {
        username = Validate.username(username);
        password = Validate.password(password);
        nickname = Validate.length(nickname, 2, 16, "昵称");
        if (!StrUtil.isBlank(email) && !email.matches("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$")) throw new BizException(400, "邮箱格式不正确");
        if (UserDao.findByUsername(username) != null) throw new BizException(409, "账号已被注册");
        String hash = BCrypt.hashpw(password, BCrypt.gensalt(10));
        long id = UserDao.insert(username, hash, nickname, "USER", StrUtil.trim(email), "");
        LogService.login(id, username, ip, ua, LogService.browser(ua), LogService.os(ua), true, "注册成功");
        Map<String, Object> u = UserDao.findById(id);
        return issue(u);
    }

    public static void logout(UserContext.Principal p) {
        if (p != null) JwtUtil.revoke(p);
    }

    // ------------------------------------------------------------ 个人中心
    public static Map<String, Object> me(long userId) {
        Map<String, Object> u = UserDao.findById(userId);
        if (u == null) throw new BizException(404, "用户不存在");
        u.remove("password");
        return u;
    }

    public static void updateProfile(long userId, String nickname, String email, String phone, String bio) {
        nickname = Validate.length(nickname, 2, 16, "昵称");
        if (!StrUtil.isBlank(email) && !email.matches("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$")) throw new BizException(400, "邮箱格式不正确");
        if (!StrUtil.isBlank(phone) && !phone.matches("^1[3-9]\\d{9}$")) throw new BizException(400, "手机号格式不正确");
        UserDao.updateProfile(userId, nickname, StrUtil.trim(email), StrUtil.trim(phone), StrUtil.trimTo(bio, 200));
    }

    public static void changePassword(long userId, String oldPassword, String newPassword) {
        Map<String, Object> u = UserDao.findById(userId);
        if (u == null) throw new BizException(404, "用户不存在");
        if (StrUtil.isBlank(oldPassword) || !BCrypt.checkpw(oldPassword, String.valueOf(u.get("password")))) throw new BizException(400, "原密码不正确");
        newPassword = Validate.password(newPassword);
        if (newPassword.equals(oldPassword)) throw new BizException(400, "新密码不能与原密码相同");
        UserDao.updatePassword(userId, BCrypt.hashpw(newPassword, BCrypt.gensalt(10)));
    }

    public static void updateAvatar(long userId, String url) {
        UserDao.updateAvatar(userId, url);
    }
}
