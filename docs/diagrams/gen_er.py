# -*- coding: utf-8 -*-
"""生成数据库 E-R 图（实体-联系图）SVG：实体矩形列出关键属性，连线标注 1:N 基数"""
import os

OUT = r"E:/chirptrail/docs/diagrams/fig_er.svg"
W, H = 1240, 1192

# (key, x, y, w, title_cn, table, color, dark, fields[(tag, name, note)])
ENTS = [
    ("species", 60, 56, 270, "物种", "species", "#1f7a5a", "#eaf6f0", [
        ("PK", "id", "bigint"), ("", "name_cn", "varchar 中文名"), ("", "name_latin", "varchar 学名"),
        ("", "category", "类群"), ("", "family", "科"), ("", "rarity", "稀有度"),
        ("", "ai_class_index", "模型类别索引"), ("", "cover_image", "封面图")]),
    ("sys_user", 60, 286, 270, "用户", "sys_user", "#1f7a5a", "#eaf6f0", [
        ("PK", "id", "bigint"), ("", "username", "账号（唯一）"), ("", "password", "BCrypt 散列"),
        ("", "nickname", "昵称"), ("", "role", "ADMIN/EXPERT/USER"), ("", "points", "积分"),
        ("", "status", "1 正常 / 0 停用"), ("", "avatar", "头像")]),
    ("feedback", 60, 546, 270, "意见反馈", "feedback", "#1f7a5a", "#eaf6f0", [
        ("PK", "id", "bigint"), ("FK", "user_id", "→ sys_user.id"), ("", "type", "EVAL/SUGGEST/ISSUE"),
        ("", "content", "反馈内容"), ("", "reply", "管理员回复")]),
    ("notice", 60, 736, 270, "公告", "notice", "#1f7a5a", "#eaf6f0", [
        ("PK", "id", "bigint"), ("", "title", "标题"), ("", "type", "ANNOUNCE/RULE/EVENT"),
        ("", "content", "正文"), ("", "top", "是否置顶"), ("", "status", "1 已发布 / 0 草稿")]),
    ("chat_session", 60, 930, 270, "问答会话", "chat_session", "#6b4fa3", "#f3effa", [
        ("PK", "id", "bigint"), ("FK", "user_id", "→ sys_user.id"), ("", "scene", "GUIDE/SPECIES/AUDIT"),
        ("", "title", "会话标题"), ("", "message_count", "消息数")]),

    ("region", 460, 50, 300, "观测区域", "region", "#2b6f8a", "#ebf4f9", [
        ("PK", "id", "bigint"), ("", "name", "区域名称"), ("", "area_type", "区域类型"),
        ("", "center_lng / center_lat", "中心经纬度"), ("", "radius", "半径（米）"), ("", "status", "启用状态")]),
    ("observation", 460, 250, 300, "观测记录", "observation", "#b87a16", "#fff6e3", [
        ("PK", "id", "bigint"), ("", "obs_no", "观测编号（唯一）"), ("FK", "user_id", "→ sys_user.id"),
        ("FK", "species_id", "→ species.id（审核确认）"), ("FK", "region_id", "→ region.id"),
        ("", "proposed_name", "上报物种名"), ("", "category", "类群"), ("", "count", "数量"),
        ("", "observed_at", "观察时间"), ("", "habitat / weather", "生境 / 天气"),
        ("", "description", "观测描述"), ("", "status", "PENDING/APPROVED/REJECTED"),
        ("", "risk_level / ai_confidence", "风险 / 置信度"), ("", "ai_candidates / reject_reason", "AI 候选 / 驳回理由")]),
    ("activity", 460, 610, 300, "观测活动", "activity", "#b87a16", "#fff6e3", [
        ("PK", "id", "bigint"), ("", "title", "活动标题"), ("FK", "region_id", "→ region.id"),
        ("", "start_time / end_time", "起止时间"), ("", "signup_deadline", "报名截止"),
        ("", "quota / points", "名额 / 奖励积分"), ("", "organizer", "主办方"),
        ("", "status", "DRAFT/SIGNUP/ONGOING/FINISHED")]),
    ("ai_log", 460, 880, 300, "AI 调用日志", "ai_log", "#6b4fa3", "#f3effa", [
        ("PK", "id", "bigint"), ("FK", "user_id", "→ sys_user.id"), ("", "scene / model", "场景 / 模型"),
        ("", "top1_name / top1_species_id", "识别首选"), ("", "confidence", "置信度"),
        ("", "cost_ms / success", "耗时 / 是否成功")]),

    ("observation_image", 880, 50, 320, "观测图片", "observation_image", "#1f7a5a", "#eaf6f0", [
        ("PK", "id", "bigint"), ("FK", "observation_id", "→ observation.id"), ("", "url", "相对路径"),
        ("", "original_name", "原文件名"), ("", "size_kb / width / height", "大小与尺寸"),
        ("", "md5", "内容 MD5（去重）")]),
    ("audit_log", 880, 250, 320, "审核轨迹", "audit_log", "#2b6f8a", "#ebf4f9", [
        ("PK", "id", "bigint"), ("FK", "observation_id", "→ observation.id"), ("FK", "auditor_id", "→ sys_user.id"),
        ("", "action", "APPROVE / REJECT"), ("", "from_status / to_status", "状态流转"),
        ("", "remark", "审核意见 / 驳回理由"), ("", "create_time", "审核时间")]),
    ("activity_signup", 880, 480, 320, "活动报名", "activity_signup", "#b87a16", "#fff6e3", [
        ("PK", "id", "bigint"), ("FK", "activity_id", "→ activity.id"), ("FK", "user_id", "→ sys_user.id"),
        ("", "remark", "报名备注"), ("", "status", "0 取消 / 1 已报名 / 2 已签到"), ("", "signup_time", "报名时间")]),
    ("chat_message", 880, 690, 320, "问答消息", "chat_message", "#6b4fa3", "#f3effa", [
        ("PK", "id", "bigint"), ("FK", "session_id", "→ chat_session.id"), ("", "role", "user / assistant"),
        ("", "content", "消息内容"), ("", "feedback", "-1 踩 / 0 无 / 1 赞"), ("", "create_time", "发送时间")]),
]

parts = []
parts.append(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" font-family="\'Microsoft YaHei\',\'PingFang SC\',sans-serif">')
parts.append('''<defs>
<filter id="sh" x="-6%" y="-6%" width="112%" height="118%"><feDropShadow dx="0" dy="2" stdDeviation="3" flood-color="#123b2e" flood-opacity="0.10"/></filter>
<marker id="ar" markerWidth="8" markerHeight="8" refX="6.5" refY="4" orient="auto"><path d="M0,0 L8,4 L0,8 z" fill="#6f8b7f"/></marker>
</defs>
<rect width="1240" height="1192" fill="#ffffff"/>
<rect x="0" y="0" width="1240" height="6" fill="#1f7a5a"/>
<text x="620" y="38" text-anchor="middle" font-size="22" font-weight="700" fill="#123b2e" letter-spacing="1">虫鸣鸟迹 · 数据库 E-R 图（核心实体与联系）</text>
<text x="1228" y="38" text-anchor="end" font-size="11.5" fill="#7d938a">PK 主键 · FK 外键 · 1 : N 一对多</text>''')

boxes = {}
for key, x, y, w, cn, table, color, light, fields in ENTS:
    lh = 19
    title_h = 40
    h = title_h + len(fields) * lh + 12
    boxes[key] = (x, y, w, h)
    hl = key == "observation"
    sw = 2.2 if hl else 1.4
    parts.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="10" fill="#ffffff" stroke="{color}" stroke-width="{sw}" filter="url(#sh)"/>')
    parts.append(f'<path d="M{x+10},{y} H{x+w-10} Q{x+w},{y} {x+w},{y+10} V{y+title_h} H{x} V{y+10} Q{x},{y} {x+10},{y} Z" fill="{color}"/>')
    parts.append(f'<text x="{x+12}" y="{y+26}" font-size="14" font-weight="700" fill="#ffffff">{cn}</text>')
    parts.append(f'<text x="{x+w-12}" y="{y+26}" text-anchor="end" font-size="11.5" fill="#ffffff" opacity="0.86">{table}</text>')
    for i, (tag, name, note) in enumerate(fields):
        fy = y + title_h + 17 + i * lh
        if tag == "PK":
            parts.append(f'<rect x="{x+9}" y="{fy-11}" width="24" height="15" rx="4" fill="#fdf1d6" stroke="#d9a53a" stroke-width="0.8"/>')
            parts.append(f'<text x="{x+21}" y="{fy+0.5}" text-anchor="middle" font-size="9.5" font-weight="700" fill="#94650f">PK</text>')
        elif tag == "FK":
            parts.append(f'<rect x="{x+9}" y="{fy-11}" width="24" height="15" rx="4" fill="#e3effa" stroke="#7fa9cc" stroke-width="0.8"/>')
            parts.append(f'<text x="{x+21}" y="{fy+0.5}" text-anchor="middle" font-size="9.5" font-weight="700" fill="#2b5f8c">FK</text>')
        parts.append(f'<text x="{x+40}" y="{fy}" font-size="11.6" font-weight="600" fill="#243630">{name}</text>')
        if note:
            parts.append(f'<text x="{x+w-10}" y="{fy}" text-anchor="end" font-size="10.3" fill="#7d8f87">{note}</text>')

def line(points, label=None, lx=0, ly=0, anchor="start"):
    d = "M" + " L".join(f"{x} {y}" for x, y in points)
    parts.append(f'<path d="{d}" fill="none" stroke="#6f8b7f" stroke-width="1.8" marker-end="url(#ar)"/>')
    if label:
        parts.append(f'<rect x="{lx-4}" y="{ly-13}" width="{len(label)*7.2+8}" height="18" rx="4" fill="#ffffff" opacity="0.92"/>')
        parts.append(f'<text x="{lx}" y="{ly}" font-size="11.5" font-weight="700" fill="#3f5a4e">{label}</text>')

# 连线
line([(330, 140), (396, 140), (396, 300), (460, 300)], "1 : N", 392, 290)
line([(610, 216), (610, 250)], "1 : N", 622, 240)
line([(330, 360), (460, 360)], "1 : N", 372, 350)
line([(760, 300), (826, 300), (826, 130), (880, 130)], "1 : N", 778, 290)
line([(760, 420), (850, 420), (850, 340), (880, 340)], "1 : N", 770, 410)
line([(190, 490), (190, 546)], "1 : N", 200, 524)
line([(330, 472), (350, 472), (350, 592), (880, 592)], "1 : N 报名", 560, 585)
line([(760, 660), (840, 660), (840, 500), (880, 500)], "1 : N 签到", 772, 650)
line([(330, 1062), (845, 1062), (845, 770), (880, 770)], "1 : N", 780, 1052)
line([(60, 470), (34, 470), (34, 1000), (60, 1000)], "1 : N 会话", 14, 706)
parts[-2] = parts[-2].replace('<rect x="10" y="693" width="57.6" height="18"', '<rect x="4" y="693" width="64" height="18"')
parts[-1] = parts[-1].replace('x="14"', 'x="12" transform="rotate(-90 12 706)" text-anchor="middle"').replace('y="706"', 'y="706"')

# 图例（底部整行，两栏四条）
parts.append('<rect x="40" y="1096" width="1160" height="82" rx="10" fill="#f7faf8" stroke="#d7e6de"/>')
legend_l = [
    "1. 全库共 17 张业务表（utf8mb4），图中列出 14 张核心实体表；",
    "   矩形内为关键属性，PK 为主键、FK 为外键，连线标注 1 : N 基数。",
    "2. 其余 4 张表：species_favorite（物种收藏）、login_log（登录日志）、",
    "   oper_log（操作日志）、sys_dict（数据字典）。",
]
legend_r = [
    "3. 图中从略的外键：audit_log.auditor_id → sys_user.id；ai_log.user_id、",
    "   ai_log.top1_species_id 分别指向 sys_user 与 species。",
    "4. 审核前 observation 保存上报名称 proposed_name，通过后写入 species_id；",
    "   status ∈ {PENDING, APPROVED, REJECTED}。",
]
for i, t in enumerate(legend_l):
    parts.append(f'<text x="62" y="{1120 + i*18}" font-size="11" fill="#4a5c55">{t}</text>')
for i, t in enumerate(legend_r):
    parts.append(f'<text x="640" y="{1120 + i*18}" font-size="11" fill="#4a5c55">{t}</text>')

parts.append('</svg>')
open(OUT, "w", encoding="utf-8").write("\n".join(parts))
print("written", OUT)
