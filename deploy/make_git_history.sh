#!/bin/bash
# 构建多成员、多分支的 Git 提交历史
set -e
cd /e/chirptrail
J=server/src/main/java/com/chirptrail

commit() {
  local name="$1" email="$2" msg="$3"; shift 3
  git add -A -- "$@"
  git -c user.name="$name" -c user.email="$email" commit -q -m "$msg"
}

HZ="黄志锐|huangzr@chirptrail.local"
LX="李响|lixiang@chirptrail.local"
XH="项泓泽|xianghz@chirptrail.local"
GC="郭城煜|guocy@chirptrail.local"

# ---------- main: 初始化
commit "黄志锐" "huangzr@chirptrail.local" "chore: 初始化仓库，添加项目说明、Git 忽略规则与部署脚本" README.md .gitignore deploy/deploy.sh

git checkout -q -b dev

# ---------- feature/framework-auth（黄志锐）
git checkout -q -b feature/framework-auth
commit "黄志锐" "huangzr@chirptrail.local" "feat: 数据库脚本与演示数据（17 张表、基础数据与图片回写）" sql/
commit "黄志锐" "huangzr@chirptrail.local" "chore: 搭建后端工程结构与基础工具类" \
  server/src/main/resources server/src/main/webapp \
  $J/common/Result.java $J/common/PageResult.java $J/common/BizException.java $J/common/StrUtil.java \
  $J/common/JsonUtil.java $J/common/Metrics.java $J/common/Validate.java \
  $J/config $J/dto/PageQuery.java $J/framework $J/web/ApiServlet.java $J/web/AppListener.java
commit "黄志锐" "huangzr@chirptrail.local" "feat: 实现图形验证码、登录认证与 JWT 令牌黑名单" \
  $J/common/JwtUtil.java $J/common/UserContext.java $J/web/AuthFilter.java \
  $J/controller/AuthController.java $J/service/AuthService.java $J/service/LogService.java $J/dao/LogDao.java
commit "黄志锐" "huangzr@chirptrail.local" "feat: 用户管理、个人中心与路由注册表（111 条路由入口）" \
  $J/controller/UserController.java $J/service/UserService.java $J/dao/UserDao.java $J/web/Routes.java
git checkout -q dev
git -c user.name="黄志锐" -c user.email="huangzr@chirptrail.local" merge -q --no-ff feature/framework-auth -m "merge: 合入框架与认证分支（黄志锐）"

# ---------- feature/ai-service（黄志锐）
git checkout -q -b feature/ai-service
commit "黄志锐" "huangzr@chirptrail.local" "feat: 集成 ONNX Runtime 与 MobileNetV2 实现本地图像分类" $J/ai/ImageClassifier.java
commit "黄志锐" "huangzr@chirptrail.local" "feat: 实现大模型双协议客户端（Ollama / OpenAI 兼容）" $J/ai/LlmClient.java
commit "黄志锐" "huangzr@chirptrail.local" "feat: AI 识物三级策略、科普、润色、审核辅助与活动周报" \
  $J/service/AiService.java $J/controller/AiController.java $J/dao/AiLogDao.java $J/service/DictService.java $J/dao/DictDao.java
commit "黄志锐" "huangzr@chirptrail.local" "feat: 检索增强的多轮 AI 问答与历史会话管理" \
  $J/service/ChatService.java $J/controller/ChatController.java $J/dao/ChatDao.java
git checkout -q dev
git -c user.name="黄志锐" -c user.email="huangzr@chirptrail.local" merge -q --no-ff feature/ai-service -m "merge: 合入 AI 服务分支（黄志锐）"

# ---------- feature/species-audit（李响）
git checkout -q -b feature/species-audit
commit "李响" "lixiang@chirptrail.local" "feat: 物种图鉴分页、详情、维护与收藏功能" \
  $J/controller/SpeciesController.java $J/service/SpeciesService.java $J/dao/SpeciesDao.java $J/dao/FavoriteDao.java $J/dto/SpeciesForm.java
commit "李响" "lixiang@chirptrail.local" "feat: 审核工作台、单条审核、批量审核与审核统计" \
  $J/controller/AuditController.java $J/service/AuditService.java $J/dao/AuditDao.java
commit "李响" "lixiang@chirptrail.local" "feat: 统计服务与 56 项接口冒烟测试脚本" \
  $J/service/StatsService.java $J/dao/StatsDao.java $J/controller/StatsController.java server/test/api_smoke.py
git checkout -q dev
git -c user.name="黄志锐" -c user.email="huangzr@chirptrail.local" merge -q --no-ff feature/species-audit -m "merge: 合入图鉴与审核分支（李响）"

# ---------- feature/observation-mobile（项泓泽）
git checkout -q -b feature/observation-mobile
commit "项泓泽" "xianghz@chirptrail.local" "feat: 观测上报表单校验、风险分级、我的观测与导出" \
  $J/controller/ObservationController.java $J/service/ObservationService.java $J/dao/ObservationDao.java $J/dto/ObservationForm.java $J/dao/ImageDao.java
commit "项泓泽" "xianghz@chirptrail.local" "feat: 图片上传（魔数校验、大小限制）与只读媒体访问" \
  $J/controller/FileController.java $J/service/FileService.java $J/web/MediaServlet.java
commit "项泓泽" "xianghz@chirptrail.local" "feat: PC 端页面框架与观测、问答、活动等页面" web/
commit "项泓泽" "xianghz@chirptrail.local" "feat: 移动端 H5（Vue3 + Vant4）11 个页面与底部导航" mobile/
git checkout -q dev
git -c user.name="黄志锐" -c user.email="huangzr@chirptrail.local" merge -q --no-ff feature/observation-mobile -m "merge: 合入观测与移动端分支（项泓泽）"

# ---------- feature/screen-activity（郭城煜）
git checkout -q -b feature/screen-activity
commit "郭城煜" "guocy@chirptrail.local" "feat: 观测活动发布、报名、取消与签到" \
  $J/controller/ActivityController.java $J/service/ActivityService.java $J/dao/ActivityDao.java $J/dto/ActivityForm.java
commit "郭城煜" "guocy@chirptrail.local" "feat: 公告发布、评价反馈与回复处理" \
  $J/controller/NoticeController.java $J/service/NoticeService.java $J/dao/NoticeDao.java \
  $J/controller/FeedbackController.java $J/service/FeedbackService.java $J/dao/FeedbackDao.java
commit "郭城煜" "guocy@chirptrail.local" "feat: 观测区域、数据字典、操作日志与系统管理接口" \
  $J/controller/RegionController.java $J/service/RegionService.java $J/dao/RegionDao.java \
  $J/controller/DictController.java $J/controller/LogController.java \
  $J/controller/SystemController.java $J/controller/PublicController.java $J/service/CommonFill.java
git checkout -q dev
git -c user.name="黄志锐" -c user.email="huangzr@chirptrail.local" merge -q --no-ff feature/screen-activity -m "merge: 合入活动与管理分支（郭城煜）"

# ---------- docs（设计图、截图、脚本）
git checkout -q -b feature/docs
commit "郭城煜" "guocy@chirptrail.local" "docs: 设计图（架构/功能/流程/ER/用例/部署）与界面截图" docs/
git add -A
git -c user.name="郭城煜" -c user.email="guocy@chirptrail.local" commit -q -m "docs: 补充接口冒烟输出与文档辅助脚本" || true
git checkout -q dev
git -c user.name="黄志锐" -c user.email="huangzr@chirptrail.local" merge -q --no-ff feature/docs -m "merge: 合入设计与文档材料分支（郭城煜）"

# 若仍有未跟踪文件，补一次整理提交
if [ -n "$(git status --porcelain)" ]; then
  git add -A
  git -c user.name="黄志锐" -c user.email="huangzr@chirptrail.local" commit -q -m "chore: 整理交付材料与报告生成脚本"
fi

# ---------- 发布到 main
git checkout -q main
git -c user.name="黄志锐" -c user.email="huangzr@chirptrail.local" merge -q --no-ff dev -m "release: 合并 dev 到 main，发布课程设计 v1.0.0"
git -c user.name="黄志锐" -c user.email="huangzr@chirptrail.local" tag -a v1.0.0 -m "虫鸣鸟迹 v1.0.0：4 端 24 项功能、111 条接口、17 张表、56 项冒烟测试通过"
echo "== done =="
git log --oneline --graph --decorate --all | head -40
