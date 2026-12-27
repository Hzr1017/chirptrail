-- =====================================================================
-- 「虫鸣鸟迹」校园生物多样性智慧观测与生态科普平台  数据库脚本
-- 数据库：MySQL 8.4    字符集：utf8mb4    存储引擎：InnoDB
-- 说明：共 17 张表，覆盖 用户 / 物种 / 区域 / 观测 / 审核 / AI / 活动 / 评价 / 公告 / 日志 / 字典
-- =====================================================================
CREATE DATABASE IF NOT EXISTS chirptrail DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE chirptrail;

DROP TABLE IF EXISTS species_favorite;
DROP TABLE IF EXISTS dict_data;
DROP TABLE IF EXISTS login_log;
DROP TABLE IF EXISTS sys_log;
DROP TABLE IF EXISTS notice;
DROP TABLE IF EXISTS feedback;
DROP TABLE IF EXISTS activity_signup;
DROP TABLE IF EXISTS activity;
DROP TABLE IF EXISTS ai_chat_message;
DROP TABLE IF EXISTS ai_chat_session;
DROP TABLE IF EXISTS ai_recognize_log;
DROP TABLE IF EXISTS audit_log;
DROP TABLE IF EXISTS observation_image;
DROP TABLE IF EXISTS observation;
DROP TABLE IF EXISTS region;
DROP TABLE IF EXISTS species;
DROP TABLE IF EXISTS sys_user;

-- ---------------------------------------------------------------------
-- 1. 用户表 sys_user
-- ---------------------------------------------------------------------
CREATE TABLE sys_user (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  username        VARCHAR(32)  NOT NULL COMMENT '登录账号',
  password        VARCHAR(100) NOT NULL COMMENT 'BCrypt 加盐哈希后的密码（60 位）',
  nickname        VARCHAR(32)  NOT NULL COMMENT '昵称',
  avatar          VARCHAR(255) NOT NULL DEFAULT '' COMMENT '头像相对路径',
  role            VARCHAR(16)  NOT NULL DEFAULT 'USER' COMMENT '角色：USER 观测员 / EXPERT 审核专家 / ADMIN 管理员',
  email           VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '邮箱',
  phone           VARCHAR(20)  NOT NULL DEFAULT '' COMMENT '手机号',
  bio             VARCHAR(200) NOT NULL DEFAULT '' COMMENT '个人简介',
  points          INT          NOT NULL DEFAULT 0 COMMENT '观测积分',
  status          TINYINT      NOT NULL DEFAULT 1 COMMENT '账号状态：1 正常，0 停用',
  last_login_time DATETIME     NULL COMMENT '最后登录时间',
  last_login_ip   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '最后登录 IP',
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '注册时间',
  update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username),
  KEY idx_role (role),
  KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

-- ---------------------------------------------------------------------
-- 2. 物种表 species
-- ---------------------------------------------------------------------
CREATE TABLE species (
  id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '物种ID',
  name_cn          VARCHAR(40)  NOT NULL COMMENT '中文名',
  name_latin       VARCHAR(80)  NOT NULL DEFAULT '' COMMENT '拉丁学名',
  category         VARCHAR(16)  NOT NULL COMMENT '类群：昆虫/鸟类/植物/两栖爬行/真菌',
  family           VARCHAR(40)  NOT NULL DEFAULT '' COMMENT '科',
  aliases          VARCHAR(120) NOT NULL DEFAULT '' COMMENT '别名，逗号分隔',
  habitat          VARCHAR(120) NOT NULL DEFAULT '' COMMENT '常见生境',
  appearance       VARCHAR(500) NOT NULL DEFAULT '' COMMENT '形态特征',
  protection_level VARCHAR(20)  NOT NULL DEFAULT '无' COMMENT '保护等级',
  rarity           VARCHAR(16)  NOT NULL DEFAULT '常见' COMMENT '稀有度：常见/少见/珍稀',
  description      VARCHAR(800) NOT NULL DEFAULT '' COMMENT '科普简介',
  cover_image      VARCHAR(255) NOT NULL DEFAULT '' COMMENT '封面图相对路径',
  ai_class_index   INT          NULL COMMENT 'ImageNet 类别索引（图像识别模型映射，空表示不参与映射）',
  view_count       INT          NOT NULL DEFAULT 0 COMMENT '浏览次数',
  status           TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1 上架，0 下架',
  create_by        BIGINT       NULL COMMENT '创建人',
  create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_name_cn (name_cn),
  KEY idx_category (category),
  KEY idx_ai_class (ai_class_index)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物种表';

-- ---------------------------------------------------------------------
-- 3. 观测区域表 region
-- ---------------------------------------------------------------------
CREATE TABLE region (
  id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '区域ID',
  name        VARCHAR(40)   NOT NULL COMMENT '区域名称',
  area_type   VARCHAR(20)   NOT NULL DEFAULT '' COMMENT '区域类型：湿地/林带/草坪/绿化带/花园/运动场',
  center_lng  DECIMAL(10,6) NOT NULL DEFAULT 0 COMMENT '中心点经度',
  center_lat  DECIMAL(10,6) NOT NULL DEFAULT 0 COMMENT '中心点纬度',
  radius      INT           NOT NULL DEFAULT 200 COMMENT '覆盖半径（米）',
  description VARCHAR(255)  NOT NULL DEFAULT '' COMMENT '区域说明',
  status      TINYINT       NOT NULL DEFAULT 1 COMMENT '状态：1 启用，0 停用',
  create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='观测区域表';

-- ---------------------------------------------------------------------
-- 4. 观测记录表 observation
-- ---------------------------------------------------------------------
CREATE TABLE observation (
  id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '观测记录ID',
  obs_no           VARCHAR(24)   NOT NULL COMMENT '观测编号，系统生成',
  user_id          BIGINT        NOT NULL COMMENT '提交人ID',
  species_id       BIGINT        NULL COMMENT '审核确认的物种ID',
  proposed_name    VARCHAR(40)   NOT NULL COMMENT '上报物种名称',
  category         VARCHAR(16)   NOT NULL COMMENT '类群',
  region_id        BIGINT        NOT NULL COMMENT '观测区域ID',
  count            INT           NOT NULL DEFAULT 1 COMMENT '观测数量（1~999）',
  observed_at      DATETIME      NOT NULL COMMENT '观察时间',
  habitat          VARCHAR(30)   NOT NULL DEFAULT '' COMMENT '生境：草丛/林缘/湿地/花坛等',
  weather          VARCHAR(20)   NOT NULL DEFAULT '' COMMENT '天气',
  description      VARCHAR(500)  NOT NULL DEFAULT '' COMMENT '观测描述',
  lng              DECIMAL(10,6) NULL COMMENT '观测点经度',
  lat              DECIMAL(10,6) NULL COMMENT '观测点纬度',
  ai_candidates    JSON          NULL COMMENT 'AI 返回的 Top-3 候选（JSON 数组）',
  ai_top1_species_id BIGINT      NULL COMMENT 'AI 首选物种ID',
  ai_confidence    DECIMAL(5,4)  NULL COMMENT 'AI 首选置信度（0~1）',
  status           VARCHAR(16)   NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING 待审核 / APPROVED 已通过 / REJECTED 已驳回',
  reject_reason    VARCHAR(200)  NOT NULL DEFAULT '' COMMENT '驳回理由',
  audit_user_id    BIGINT        NULL COMMENT '审核人ID',
  audit_time       DATETIME      NULL COMMENT '审核时间',
  risk_level       VARCHAR(8)    NOT NULL DEFAULT '低' COMMENT 'AI 风险等级：低/中/高',
  version          INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
  create_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  update_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_obs_no (obs_no),
  KEY idx_status_cat_time (status, category, observed_at),
  KEY idx_user_time (user_id, create_time),
  KEY idx_region_time (region_id, observed_at),
  KEY idx_species (species_id),
  CONSTRAINT chk_obs_count CHECK (count BETWEEN 1 AND 999)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='观测记录表';

-- ---------------------------------------------------------------------
-- 5. 观测图片表 observation_image
-- ---------------------------------------------------------------------
CREATE TABLE observation_image (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '图片ID',
  observation_id BIGINT       NULL COMMENT '所属观测记录ID（上传时为空，提交后回填）',
  user_id        BIGINT       NOT NULL COMMENT '上传用户ID',
  url            VARCHAR(255) NOT NULL COMMENT '相对路径，如 uploads/2026/12/27/f3a9c1e2.jpg',
  original_name  VARCHAR(120) NOT NULL DEFAULT '' COMMENT '原始文件名',
  size_kb        INT          NOT NULL DEFAULT 0 COMMENT '文件大小（KB）',
  width          INT          NOT NULL DEFAULT 0 COMMENT '宽度（像素）',
  height         INT          NOT NULL DEFAULT 0 COMMENT '高度（像素）',
  md5            CHAR(32)     NOT NULL DEFAULT '' COMMENT '文件MD5，用于重复上传检测',
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (id),
  KEY idx_observation (observation_id),
  KEY idx_user (user_id),
  KEY idx_md5 (md5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='观测图片表';

-- ---------------------------------------------------------------------
-- 6. 审核日志表 audit_log
-- ---------------------------------------------------------------------
CREATE TABLE audit_log (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
  observation_id BIGINT       NOT NULL COMMENT '观测记录ID',
  auditor_id     BIGINT       NOT NULL COMMENT '操作人ID（审核专家或提交人）',
  action         VARCHAR(16)  NOT NULL COMMENT '动作：APPROVE 通过 / REJECT 驳回 / RESUBMIT 重新提交 / WITHDRAW 撤回',
  remark         VARCHAR(255) NOT NULL DEFAULT '' COMMENT '意见或说明',
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (id),
  KEY idx_obs (observation_id),
  KEY idx_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审核日志表';

-- ---------------------------------------------------------------------
-- 7. AI 识别日志表 ai_recognize_log
-- ---------------------------------------------------------------------
CREATE TABLE ai_recognize_log (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
  user_id        BIGINT       NULL COMMENT '调用用户ID',
  image_url      VARCHAR(255) NOT NULL DEFAULT '' COMMENT '识别图片',
  model          VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '模型名称',
  top1_name      VARCHAR(40)  NOT NULL DEFAULT '' COMMENT '首选物种',
  top1_species_id BIGINT      NULL COMMENT '首选物种ID',
  confidence     DECIMAL(5,4) NULL COMMENT '首选置信度',
  cost_ms        INT          NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
  success        TINYINT      NOT NULL DEFAULT 1 COMMENT '1 成功 0 失败',
  fallback       TINYINT      NOT NULL DEFAULT 0 COMMENT '1 表示触发降级',
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '识别时间',
  PRIMARY KEY (id),
  KEY idx_time (create_time),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 图像识别日志表';

-- ---------------------------------------------------------------------
-- 8. AI 会话表 ai_chat_session
-- ---------------------------------------------------------------------
CREATE TABLE ai_chat_session (
  id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '会话ID',
  user_id       BIGINT      NOT NULL COMMENT '用户ID',
  title         VARCHAR(60) NOT NULL DEFAULT '新对话' COMMENT '会话标题（取首条提问摘要）',
  scene         VARCHAR(16) NOT NULL DEFAULT 'GUIDE' COMMENT '场景：GUIDE 观测指导 / SPECIES 物种百科 / AUDIT 审核辅助',
  message_count INT         NOT NULL DEFAULT 0 COMMENT '消息条数',
  create_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  PRIMARY KEY (id),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 会话表';

-- ---------------------------------------------------------------------
-- 9. AI 消息表 ai_chat_message
-- ---------------------------------------------------------------------
CREATE TABLE ai_chat_message (
  id         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '消息ID',
  session_id BIGINT      NOT NULL COMMENT '会话ID',
  user_id    BIGINT      NOT NULL COMMENT '用户ID',
  role       VARCHAR(12) NOT NULL COMMENT '角色：user / assistant',
  content    TEXT        NOT NULL COMMENT '消息内容',
  cost_ms    INT         NOT NULL DEFAULT 0 COMMENT '生成耗时（毫秒）',
  feedback   TINYINT     NOT NULL DEFAULT 0 COMMENT '用户反馈：0 无，1 有用，-1 无用',
  create_time DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_session (session_id),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 消息表';

-- ---------------------------------------------------------------------
-- 10. 观测活动表 activity
-- ---------------------------------------------------------------------
CREATE TABLE activity (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '活动ID',
  title           VARCHAR(80)  NOT NULL COMMENT '活动名称',
  cover           VARCHAR(255) NOT NULL DEFAULT '' COMMENT '封面图',
  description     VARCHAR(800) NOT NULL DEFAULT '' COMMENT '活动介绍',
  region_id       BIGINT       NULL COMMENT '活动区域ID',
  start_time      DATETIME     NOT NULL COMMENT '开始时间',
  end_time        DATETIME     NOT NULL COMMENT '结束时间',
  signup_deadline DATETIME     NULL COMMENT '报名截止时间',
  quota           INT          NOT NULL DEFAULT 50 COMMENT '人数上限',
  points          INT          NOT NULL DEFAULT 10 COMMENT '参与积分',
  organizer       VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '主办方',
  status          VARCHAR(16)  NOT NULL DEFAULT 'SIGNUP' COMMENT '状态：DRAFT 草稿 / SIGNUP 报名中 / ONGOING 进行中 / FINISHED 已结束',
  signup_count    INT          NOT NULL DEFAULT 0 COMMENT '已报名人数（冗余字段，报名时同步维护）',
  create_by       BIGINT       NULL COMMENT '创建人',
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_status_time (status, start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='观测活动表';

-- ---------------------------------------------------------------------
-- 11. 活动报名表 activity_signup
-- ---------------------------------------------------------------------
CREATE TABLE activity_signup (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '报名ID',
  activity_id BIGINT       NOT NULL COMMENT '活动ID',
  user_id     BIGINT       NOT NULL COMMENT '用户ID',
  remark      VARCHAR(100) NOT NULL DEFAULT '' COMMENT '报名留言',
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1 已报名，2 已签到，0 已取消',
  signup_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '报名时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_act_user (activity_id, user_id),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='活动报名表';

-- ---------------------------------------------------------------------
-- 12. 评价反馈表 feedback
-- ---------------------------------------------------------------------
CREATE TABLE feedback (
  id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '评价ID',
  user_id    BIGINT       NOT NULL COMMENT '用户ID',
  type       VARCHAR(16)  NOT NULL DEFAULT 'EVAL' COMMENT '类型：EVAL 平台评价 / SUGGEST 功能建议 / ISSUE 问题反馈',
  rating     TINYINT      NOT NULL DEFAULT 5 COMMENT '评分（1~5星）',
  content    VARCHAR(500) NOT NULL COMMENT '评价内容',
  reply      VARCHAR(500) NOT NULL DEFAULT '' COMMENT '管理员回复',
  reply_by   BIGINT       NULL COMMENT '回复人ID',
  reply_time DATETIME     NULL COMMENT '回复时间',
  status     TINYINT      NOT NULL DEFAULT 0 COMMENT '0 待处理，1 已回复',
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  PRIMARY KEY (id),
  KEY idx_user (user_id),
  KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户评价反馈表';

-- ---------------------------------------------------------------------
-- 13. 公告表 notice
-- ---------------------------------------------------------------------
CREATE TABLE notice (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '公告ID',
  title        VARCHAR(100) NOT NULL COMMENT '标题',
  content      TEXT         NOT NULL COMMENT '正文',
  type         VARCHAR(16)  NOT NULL DEFAULT 'ANNOUNCE' COMMENT '类型：ANNOUNCE 公告 / RULE 规则 / EVENT 活动',
  status       TINYINT      NOT NULL DEFAULT 1 COMMENT '1 已发布，0 草稿',
  top          TINYINT      NOT NULL DEFAULT 0 COMMENT '1 置顶，0 普通',
  views        INT          NOT NULL DEFAULT 0 COMMENT '浏览次数',
  create_by    BIGINT       NULL COMMENT '发布人ID',
  publish_time DATETIME     NULL COMMENT '发布时间',
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_status (status, top)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='公告表';

-- ---------------------------------------------------------------------
-- 14. 操作日志表 sys_log
-- ---------------------------------------------------------------------
CREATE TABLE sys_log (
  id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
  user_id    BIGINT       NULL COMMENT '操作人ID',
  username   VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '操作人账号',
  module     VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '功能模块',
  action     VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '操作说明',
  method     VARCHAR(8)   NOT NULL DEFAULT '' COMMENT '请求方式',
  url        VARCHAR(160) NOT NULL DEFAULT '' COMMENT '请求地址',
  ip         VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '客户端IP',
  cost_ms    INT          NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
  status     TINYINT      NOT NULL DEFAULT 1 COMMENT '1 成功，0 失败',
  error_msg  VARCHAR(255) NOT NULL DEFAULT '' COMMENT '失败原因',
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (id),
  KEY idx_time (create_time),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统操作日志表';

-- ---------------------------------------------------------------------
-- 15. 登录日志表 login_log
-- ---------------------------------------------------------------------
CREATE TABLE login_log (
  id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
  user_id    BIGINT       NULL COMMENT '用户ID',
  username   VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '登录账号',
  ip         VARCHAR(64)  NOT NULL DEFAULT '' COMMENT 'IP 地址',
  user_agent VARCHAR(200) NOT NULL DEFAULT '' COMMENT '浏览器标识',
  browser    VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '浏览器',
  os         VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '操作系统',
  status     TINYINT      NOT NULL DEFAULT 1 COMMENT '1 成功，0 失败',
  msg        VARCHAR(100) NOT NULL DEFAULT '' COMMENT '提示信息',
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登录时间',
  PRIMARY KEY (id),
  KEY idx_time (create_time),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='登录日志表';

-- ---------------------------------------------------------------------
-- 16. 数据字典表 dict_data（含 AI 提示词模板、系统参数）
-- ---------------------------------------------------------------------
CREATE TABLE dict_data (
  id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '字典ID',
  dict_type   VARCHAR(32)   NOT NULL COMMENT '字典类型：AI_PROMPT 提示词模板 / SYS_PARAM 系统参数 / CATEGORY 类群字典',
  dict_label  VARCHAR(64)   NOT NULL COMMENT '字典标签',
  dict_value  VARCHAR(4000) NOT NULL DEFAULT '' COMMENT '字典值',
  sort        INT           NOT NULL DEFAULT 0 COMMENT '排序',
  remark      VARCHAR(200)  NOT NULL DEFAULT '' COMMENT '说明',
  status      TINYINT       NOT NULL DEFAULT 1 COMMENT '1 启用，0 停用',
  update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_type_label (dict_type, dict_label),
  KEY idx_type (dict_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据字典表';

-- ---------------------------------------------------------------------
-- 17. 物种收藏表 species_favorite
-- ---------------------------------------------------------------------
CREATE TABLE species_favorite (
  id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '收藏ID',
  user_id     BIGINT   NOT NULL COMMENT '用户ID',
  species_id  BIGINT   NOT NULL COMMENT '物种ID',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_species (user_id, species_id),
  KEY idx_species (species_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物种收藏表';
