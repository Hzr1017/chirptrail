package com.chirptrail.web;

import com.chirptrail.controller.ActivityController;
import com.chirptrail.controller.AiController;
import com.chirptrail.controller.AuditController;
import com.chirptrail.controller.AuthController;
import com.chirptrail.controller.ChatController;
import com.chirptrail.controller.DictController;
import com.chirptrail.controller.FeedbackController;
import com.chirptrail.controller.FileController;
import com.chirptrail.controller.LogController;
import com.chirptrail.controller.NoticeController;
import com.chirptrail.controller.ObservationController;
import com.chirptrail.controller.PublicController;
import com.chirptrail.controller.RegionController;
import com.chirptrail.controller.SpeciesController;
import com.chirptrail.controller.StatsController;
import com.chirptrail.controller.SyncController;
import com.chirptrail.controller.SystemController;
import com.chirptrail.controller.UserController;
import com.chirptrail.framework.Router;

/**
 * 路由装配：集中注册全部 Controller 的接口。
 * 约定：路径变量 {id}；权限 PUBLIC（公开）/ LOGIN（登录）/ EXPERT,ADMIN（角色白名单）；
 * 写操作声明「模块 + 动作」，由 ApiServlet 自动写入操作日志。
 */
public final class Routes {
    private Routes() {}

    public static volatile Router ROUTER;

    public static synchronized Router build() {
        Router r = new Router();
        AuthController.register(r);
        PublicController.register(r);
        FileController.register(r);
        UserController.register(r);
        SpeciesController.register(r);
        ObservationController.register(r);
        AuditController.register(r);
        AiController.register(r);
        ChatController.register(r);
        ActivityController.register(r);
        FeedbackController.register(r);
        NoticeController.register(r);
        DictController.register(r);
        RegionController.register(r);
        LogController.register(r);
        StatsController.register(r);
        SystemController.register(r);
        SyncController.register(r);
        ROUTER = r;
        return r;
    }
}
