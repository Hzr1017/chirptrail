package com.chirptrail.controller;

import com.chirptrail.common.Result;
import com.chirptrail.framework.Router;
import com.chirptrail.service.UserService;

/** 用户管理接口（仅管理员）与积分排行榜 */
public final class UserController {
    private UserController() {}

    public static void register(Router r) {
        r.get("/api/user/page", "ADMIN", null, null, ctx ->
                UserService.page(ctx.q("keyword"), ctx.q("role"), ctx.qInt("status", -1) < 0 ? null : ctx.qInt("status", -1), ctx.page(), ctx.size()));

        r.get("/api/user/options", "EXPERT,ADMIN", null, null, ctx -> UserService.options(ctx.q("role")));

        r.post("/api/user", "ADMIN", "用户管理", "新增用户", ctx -> {
            long id = UserService.create(ctx.str("username"), ctx.str("nickname"), ctx.strOr("role", "USER"),
                    ctx.str("email"), ctx.str("phone"), ctx.strOr("password", "123456abc"));
            return Result.ok("新增成功，初始密码 123456abc", id);
        });

        r.put("/api/user/{id}", "ADMIN", "用户管理", "编辑用户", ctx -> {
            UserService.update(ctx.pathLong("id"), ctx.str("nickname"), ctx.strOr("role", "USER"), ctx.str("email"), ctx.str("phone"), ctx.str("bio"));
            return "保存成功";
        });

        r.put("/api/user/{id}/status", "ADMIN", "用户管理", "启用/停用用户", ctx -> {
            UserService.updateStatus(ctx.pathLong("id"), ctx.intVal("status", 1), ctx.uid());
            return "状态已更新";
        });

        r.post("/api/user/{id}/reset-password", "ADMIN", "用户管理", "重置密码", ctx -> {
            String pwd = UserService.resetPassword(ctx.pathLong("id"));
            return Result.ok("密码已重置为：" + pwd, pwd);
        });

        r.delete("/api/user/{id}", "ADMIN", "用户管理", "删除用户", ctx -> {
            UserService.delete(ctx.pathLong("id"), ctx.uid());
            return "删除成功";
        });

        r.get("/api/user/ranking", "LOGIN", null, null, ctx -> UserService.ranking(ctx.qInt("limit", 10)));
    }
}
