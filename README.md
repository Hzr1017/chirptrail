# 虫鸣鸟迹 · 校园生物多样性公民观测与智能识别平台

> 公开代码仓库：https://github.com/Hzr1017/chirptrail （组长创建，全组成员按分支协作上传/下载）
> 《数字化系统开发课程设计》课程设计项目（2024 级人工智能创新 3B 班）
> 组员：黄志锐（组长）、李响、项泓泽、郭城煜　　指导教师：孟晓伟

- **GitHub 公开仓库**：https://github.com/Hzr1017/chirptrail
- **克隆命令**：`git clone https://github.com/Hzr1017/chirptrail.git`
- **分支模型**：`main`（稳定主线）、`dev`（集成分支）及 6 个 `feature/*` 功能分支（AI 服务、文档、框架认证、观测与移动端、大屏与活动、物种与审核）。

## 1. 项目简介

「虫鸣鸟迹」是一个面向高校校园的公民科学（Citizen Science）观测平台：师生用手机或电脑拍下身边的昆虫、鸟类、植物、真菌与两栖爬行动物，
由本地部署的 **图像分类模型** 给出 Top-3 候选，由 **本地大模型** 提供识物问答、科普、润色与审核辅助，再由审核专家在图鉴体系中确认物种，
最终沉淀为可统计、可视化的校园生物多样性数据，并以 **数据可视化大屏** 对外展示。

系统按角色划分为 4 个端、24 项功能，共 17 张数据表、117 条接口：

| 端 | 使用者 | 主要功能 |
| --- | --- | --- |
| 观测员端（PC + 移动端 H5） | 学生 / 教师 | 注册登录、观测上报、AI 识物、AI 问答、物种图鉴与收藏、我的观测、活动报名签到、公告与反馈 |
| 审核专家端（PC） | 审核专家 | 审核工作台（风险分级）、AI 审核辅助、通过 / 驳回 / 批量审核、观测检索与导出、审核统计 |
| 系统管理端（PC） | 管理员 | 用户、物种、活动、公告、区域、反馈、字典与参数、AI 提示词、日志审计、运行监控 |
| 数据可视化大屏 | 大屏 / 公众 | 观测总览、12 个月趋势、类群 / 区域 / 时段分布、热门物种、最新动态、AI 效能 |

## 2. 技术栈

- **后端**：Java 17 + Servlet 4.0 + JDBC，自研轻量 MVC（`Router`、`Ctx`、`ApiServlet`、`AuthFilter`、统一 `Result`、全局异常、异步操作日志）；Gson 2.11、jBCrypt 0.4、mysql-connector-j 8.4、ONNX Runtime 1.18
- **PC 前端**：Vue 3 + Vue Router 4 + Pinia + Element Plus + ECharts 5 + Axios + Vite（18 个页面，含独立数据大屏）
- **移动端 H5**：Vue 3 + Vue Router（hash 模式）+ Vant 4，独立构建，部署在 `/m/`，11 个页面
- **数据库**：MySQL 8.4（17 张表、185 个字段），脚本见 `sql/`
- **AI 能力**：
  - 图像分类：ONNX Runtime + MobileNetV2（ImageNet 预训练，本地离线推理，约 37～207 ms/张）
  - 大语言模型：Ollama 本地模型 `qwen3.5-9b:latest`（默认），同时兼容 OpenAI 协议接口；用于 AI 问答（RAG）、物种科普、描述润色、审核辅助、活动周报、每日贴士
  - 所有 AI 调用均记录耗时 / 成功 / 降级标志，模型不可用时自动降级，不阻塞核心业务

## 3. 目录结构

```
chirptrail/
├── server/          后端源码（Java，73 个文件 / 5805 行）
├── web/             PC 管理端 + 数据大屏（Vue3，30 个文件 / 5427 行）
├── mobile/          移动端 H5（Vue3 + Vant4，18 个文件 / 2104 行）
├── sql/             schema.sql（建库建表）、data.sql（基础数据）、patch_images.sql（图片回写）
├── deploy/          deploy.sh 一键编译并部署到 Tomcat
├── launcher/        桌面启动器（Swing + jpackage，Windows exe）与安卓客户端（WebView 壳，APK 构建脚本）
├── docs/            diagrams 设计图（6 张）、screenshots 界面截图（PC 19 张 + 移动端 11 张）、接口冒烟脚本、截图脚本
└── README.md
```

## 4. 快速开始

### 4.1 环境要求

| 组件 | 版本 | 默认位置（可按需修改） |
| --- | --- | --- |
| JDK | 17 | `E:/tools/jdk-17.0.21.1+2` |
| Tomcat | 9.0.125 | `E:/tools/apache-tomcat-9.0.125` |
| MySQL | 8.4.x | `127.0.0.1:3306`，数据库 `chirptrail` |
| Node.js / npm | 20+ | 仅重新构建前端时需要 |
| Ollama | 最新 | `127.0.0.1:11434`，模型 `qwen3.5-9b:latest` |
| Python | 3.12 | 仅运行接口冒烟 / 截图脚本时需要 |

后端依赖 jar 放在 `E:/tools/libs/`：`mysql-connector-j-8.4.0.jar`、`gson-2.11.0.jar`、`jbcrypt-0.4.jar`、`onnxruntime-1.18.0.jar`。
图像模型与标签：`E:/tools/mobilenetv2.onnx`、`E:/tools/imagenet_classes.txt`。

### 4.2 初始化数据库

```bash
mysql -uroot -p --default-character-set=utf8mb4 < sql/schema.sql
mysql -uroot -p --default-character-set=utf8mb4 chirptrail < sql/data.sql
mysql -uroot -p --default-character-set=utf8mb4 chirptrail < sql/patch_images.sql
```

### 4.3 启动依赖服务

```bash
# MySQL（示例：使用自带 my.ini）
mysqld --defaults-file=E:/mysql/mysql-8.4.9-winx64/my.ini --console

# Ollama（Windows 下设置模型目录后启动）
set OLLAMA_MODELS=E:/ollama-models
ollama serve
```

### 4.4 构建与部署

```bash
# 后端编译 + 部署到 Tomcat/ROOT（脚本会同时拷贝已构建的前端 dist）
bash deploy/deploy.sh

# 重新构建 PC 端 / 移动端（可选）
cd web    && npm install && npm run build
cd mobile && npm install && npm run build
```

启动 Tomcat 后访问：

- PC 管理端：<http://localhost:8080/>
- 移动端 H5：<http://localhost:8080/m/>
- 数据可视化大屏：<http://localhost:8080/screen>
- 接口统一前缀：`http://localhost:8080/api/`

### 4.5 演示账号（默认密码均为 `123456`）

| 账号 | 角色 | 说明 |
| --- | --- | --- |
| `admin` | ADMIN | 黄志锐，系统管理员，全部权限 |
| `lixiang` | EXPERT | 李响，审核专家，审核工作台 / AI 审核辅助 |
| `xianghz` | USER | 项泓泽，观测员 |
| `guocy` | USER | 郭城煜，观测员 |

`application.properties` 中 `app.demo-mode=true` 时，登录页还提供“一键体验账号”入口（`POST /api/auth/demo-login {role}`），便于答辩演示；正式环境请置为 `false`。

### 4.6 桌面启动器与安卓客户端

- **桌面启动器**：`launcher/src/Launcher.java`（Java Swing，单文件），执行 `bash launcher/build_win.sh` 由 JDK 17 自带的 jpackage 生成免安装应用镜像 `launcher/dist/out/虫鸣鸟迹/`（含 `虫鸣鸟迹.exe`、内置 Java 运行时、`sql/` 脚本、`launcher.properties` 与《使用说明》）。双击后显示控制面板：实时检测并一键启停 MySQL / Ollama / Tomcat，一键打开 PC 端、移动端 H5 与数据大屏，环境自检，初始化数据库，修改各软件路径与数据库账号密码，创建桌面快捷方式；底部显示供手机使用的局域网地址。无界面自检：`虫鸣鸟迹.exe --check`；一次性启动并退出的脚本模式：`虫鸣鸟迹.exe --start-all`。
- **安卓客户端**：`launcher/android/`（系统 WebView 承载 `/m/` 的轻量原生壳），执行 `bash launcher/android/build_apk.sh` 仅借助 Android SDK build-tools 34（aapt2、javac、d8、zipalign、apksigner，无需 Gradle）产出已签名 APK `launcher/android/out/chirptrail-android-v1.0.0.apk`，支持 Android 7.0 及以上。首次启动输入启动器底部显示的地址（如 `192.168.1.100:8080`）后自动记住；支持图片选择上传、返回键回退与连接失败提示。
- 重新打包所需环境：JDK 17（含 jpackage）、Android SDK `build-tools;34.0.0` 与 `platforms;android-34`（本机安装于 `E:/android-sdk`）。

### 4.7 多端实时互联（WebSocket 推送 + 扫码配对 + 手机扫码登录电脑）

- **实时审核与消息互推**：后端提供标准 WebSocket 端点 `/ws/push`（`ws/PushSocket.java` + `push/PushHub.java`，JWT 鉴权、`since` 断线重连补发、`ping/pong` 心跳）。观测上报实时通知审核组，审核结果实时推送给提交人（uni-app 端弹窗提示并写入「实时消息」消息中心，共 12 个页面），已发布公告全员广播。电脑网页端弹出可点击审核通知卡片、审核工作台自动刷新、顶栏铃铛显示未读消息与在线状态。
- **扫码配对连接电脑**：电脑端「手机互联」弹窗展示局域网服务器二维码（`/api/public/lan-info` 自动排除 VMware/Hyper-V 虚拟网卡），手机端登录页或「我的」页「扫一扫」（或手动输入）解析后自动设置服务器地址并测试连通性；也支持 `adb reverse tcp:8080 tcp:8080` 数据线直连。
- **手机扫码登录电脑网页**：电脑生成一次性票据二维码（`/api/auth/qr/ticket`，120 秒有效），手机扫码确认（`/qr/scan`、`/qr/confirm`）后，电脑轮询 `/api/auth/qr/status` 获取独立签发的 JWT 并自动登录。
- **端到端测试**：`server/test/sync_e2e.py` 覆盖 WebSocket 双端推送、扫码票据状态机与一次性消费、虚拟网卡过滤、断线补发等，实测 `PASS=17 FAIL=0`（结果见 `docs/sync_e2e_output.txt`）。

## 5. 代码结构说明

### 5.1 后端（`server/src/main/java/com/chirptrail`）

| 包 | 说明 |
| --- | --- |
| `framework` | `Router`（路由注册、`{id}` 路径变量、角色声明、写操作日志标记）、`Ctx`（请求参数解析与 JSON 输出） |
| `web` | `ApiServlet`（前端控制器：路由匹配、401/403/404、异常转换、操作日志）、`AuthFilter`（JWT 解析 → ThreadLocal）、`SpaFallbackFilter`（history 路由深层链接回退到 index.html，返回 200）、`MediaServlet`（图片只读访问）、`Routes`（117 条路由集中注册）、`AppListener`（启动初始化连接池、模型与配置） |
| `common` | `Result`、`PageResult`、`BizException`、`JwtUtil`（HS256 + 黑名单）、`UserContext`、`Validate`、`StrUtil`、`JsonUtil`、`Metrics` |
| `config` | `AppConfig`（配置加载 + 环境变量覆盖）、`Db`（手写连接池、参数化查询、事务 `tx`） |
| `ai` | `ImageClassifier`（MobileNetV2 推理：缩放 256 → 裁剪 224 → 归一化 → Softmax → TopK）、`LlmClient`（Ollama / OpenAI 双协议适配） |
| `service` | 16 个业务服务：`AuthService`、`UserService`、`SpeciesService`、`RegionService`、`ObservationService`、`AuditService`、`AiService`、`ChatService`、`ActivityService`、`NoticeService`、`FeedbackService`、`DictService`、`FileService`、`LogService`、`StatsService`、`CommonFill` |
| `dao` | 15 个 DAO，全部使用 PreparedStatement 参数化 SQL |
| `controller` | 18 个控制器，仅做参数解析与调用服务，共声明 117 条路由 |

关键设计：

- **认证**：登录签发 12 小时 JWT（`sub/name/role/jti/iat/exp`），`AuthFilter` 解析后写入 `UserContext`；退出时 `jti` 进入黑名单立即失效；同一账号 10 分钟内失败 5 次锁定；图形算式验证码 5 分钟有效。
- **权限**：路由声明 `PUBLIC` / `LOGIN` / `ADMIN` / `EXPERT,ADMIN` 等访问级别，`ApiServlet` 统一判定；涉及资源归属的接口在服务层再次校验。
- **审核一致性**：`UPDATE observation SET status=?, version=version+1 WHERE id=? AND status='PENDING' AND version=?`，影响行数为 0 即返回 409；同一事务写 `audit_log` 并加积分。
- **降级**：`ai.recognize` 三级策略（IMAGE → LLM → RULE）；问答、科普、润色、审核建议、周报均有模板 / 知识库兜底并返回 `fallback=true`。
- **日志**：所有 POST/PUT/DELETE 路由经 `LogService` 异步写 `sys_log`；登录写 `login_log`。

### 5.2 PC 前端（`web/src`）

- `api/index.js`：按业务分组的接口封装（axios 实例、401 自动清理令牌并跳转登录）
- `views/`：`Login`、`Dashboard`（工作台）、`SpeciesView`、`AiRecognize`、`AiChat`、`AuditWorkbench`（审核工作台）、`ObservationManage`、`MyObservations`、`UsersView`、`ActivitiesView`、`FeedbackView`、`NoticesView`、`RegionsView`、`AiConfigView`、`MonitorView`、`LogsView`、`ProfileView`、`Screen`（数据大屏）
- `components/`：`ObsForm`（观测表单，PC 与移动端共用交互逻辑）、`VChart`（ECharts 封装）、`UserAvatar`
- `router/index.js`：路由与角色守卫；`store/`：Pinia 用户与配置状态；`utils/format.js`：时间、数字、类群颜色等格式化

### 5.3 移动端（`mobile/src`）

- `views/`：`Login`、`Home`、`Identify`、`Chat`、`Activities`、`Mine`、`Species`、`SpeciesDetail`、`MyObs`、`ActivityDetail`、`Notices`
- `router.js`：hash 路由（`/m/#/home`），根路径重定向；`components/TabBar.vue`：底部五项导航
- `store.js`：reactive 轻量状态（`ct_m_token` / `ct_m_user`）；`api.js`：axios 封装（401 跳转登录）

## 6. 接口与测试

- 接口清单：`docs/api_smoke_output.txt` 记录了 56 项冒烟测试的实际输出（全部通过）；接口路由定义见 `server/.../web/Routes.java` 与各控制器。
- 运行冒烟测试：`python docs/api_smoke.py`（需服务已启动于 `http://127.0.0.1:8080`）。
- 运行截图脚本：`python docs/capture.py pc|mobile`、`python docs/capture_ai.py`（需安装 Playwright 与 Chromium/Edge）。

## 7. Git 协作规范

- 主分支 `main` 只保留可发布版本；集成分支 `dev`；功能分支 `feature/*` 按成员与模块划分：
  `feature/framework-auth`（黄志锐）、`feature/ai-service`（黄志锐）、`feature/species-audit`（李响）、`feature/observation-mobile`（项泓泽）、`feature/screen-activity`（郭城煜）。
- 提交信息采用 `feat:` / `fix:` / `docs:` / `chore:` 前缀；功能分支完成后由组长 `--no-ff` 合并到 `dev`，里程碑合并到 `main` 并打标签（`v1.0.0`）。
- 成员身份：`黄志锐 <huangzr@chirptrail.local>`、`李响 <lixiang@chirptrail.local>`、`项泓泽 <xianghz@chirptrail.local>`、`郭城煜 <guocy@chirptrail.local>`。

## 8. 数据与素材说明

- 物种、活动、观测图片来自 iNaturalist 的开放许可（CC BY / CC BY-NC / CC0 等）图片，仅用于课程教学演示，不用于任何商业用途；如需公开再分发，请以 iNaturalist 上各图片标注的作者与许可为准。
- 观测记录、用户、活动等业务数据为课程设计演示数据（由 `data.sql` 初始化），与真实人物无关。
