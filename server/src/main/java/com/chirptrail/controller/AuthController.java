package com.chirptrail.controller;

import com.chirptrail.common.UserContext;
import com.chirptrail.framework.Ctx;
import com.chirptrail.framework.Router;
import com.chirptrail.service.AuthService;

import java.util.Map;

/** 认证与个人中心接口：验证码、登录、演示登录、注册、注销、资料、改密、头像 */
public final class AuthController {
    private AuthController() {}

    public static void register(Router r) {
        r.get("/api/auth/captcha", "PUBLIC", null, null, ctx -> AuthService.captcha());

        r.post("/api/auth/login", "PUBLIC", "认证", "登录", ctx -> {
            Map<String, Object> out = AuthService.login(ctx.str("username"), ctx.str("password"),
                    ctx.str("captchaId"), ctx.str("captchaCode"), ctx.ip(), ctx.ua());
            return com.chirptrail.common.Result.ok("登录成功", out);
        });

        r.post("/api/auth/demo-login", "PUBLIC", null, null, ctx ->
                AuthService.demoLogin(ctx.str("role"), ctx.ip(), ctx.ua()));

        r.post("/api/auth/register", "PUBLIC", "认证", "注册", ctx -> {
            Map<String, Object> out = AuthService.register(ctx.str("username"), ctx.str("password"),
                    ctx.str("nickname"), ctx.str("email"), ctx.ip(), ctx.ua());
            return com.chirptrail.common.Result.ok("注册成功", out);
        });

        r.post("/api/auth/logout", "LOGIN", null, null, ctx -> {
            AuthService.logout(ctx.user());
            return "已退出登录";
        });

        r.get("/api/auth/me", "LOGIN", null, null, ctx -> AuthService.me(ctx.uid()));

        r.put("/api/auth/profile", "LOGIN", "个人中心", "修改资料", ctx -> {
            AuthService.updateProfile(ctx.uid(), ctx.str("nickname"), ctx.str("email"), ctx.str("phone"), ctx.str("bio"));
            return AuthService.me(ctx.uid());
        });

        r.put("/api/auth/password", "LOGIN", "个人中心", "修改密码", ctx -> {
            AuthService.changePassword(ctx.uid(), ctx.str("oldPassword"), ctx.str("newPassword"));
            return "密码修改成功，请重新登录";
        });

        r.put("/api/auth/avatar", "LOGIN", "个人中心", "更换头像", ctx -> {
            AuthService.updateAvatar(ctx.uid(), ctx.str("url"));
            UserContext.Principal p = ctx.user();
            return p == null ? null : AuthService.me(p.id);
        });
    }
}
