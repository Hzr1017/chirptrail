# -*- coding: utf-8 -*-
"""生成系统用例图 SVG（参与者在左右两侧，用例在系统边界内按角色分区）"""
OUT = r"E:/chirptrail/docs/diagrams/fig_usecase.svg"
W, H = 1240, 790

def actor(x, y, name, sub=""):
    s = [f'<circle cx="{x}" cy="{y-46}" r="15" fill="#ffffff" stroke="#1f7a5a" stroke-width="2.4"/>',
         f'<path d="M{x} {y-31} V{y+8} M{x-30} {y-14} H{x+30} M{x} {y+8} L{x-24} {y+48} M{x} {y+8} L{x+24} {y+48}" stroke="#1f7a5a" stroke-width="2.4" stroke-linecap="round" fill="none"/>',
         f'<text x="{x}" y="{y+72}" text-anchor="middle" font-size="15.5" font-weight="700" fill="#14483a">{name}</text>']
    if sub:
        s.append(f'<text x="{x}" y="{y+90}" text-anchor="middle" font-size="11.5" fill="#6b7c75">{sub}</text>')
    return "".join(s)

def ell(cx, cy, text, w=210, h=44, fill="#eef8f3", stroke="#1f7a5a", fs=12.4):
    return (f'<ellipse cx="{cx}" cy="{cy}" rx="{w/2}" ry="{h/2}" fill="{fill}" stroke="{stroke}" stroke-width="1.5"/>'
            f'<text x="{cx}" y="{cy+4.3}" text-anchor="middle" font-size="{fs}" font-weight="600" fill="#23372f">{text}</text>')

C1, C2, C3 = 400, 635, 875
X_L, X_R = 295, 530          # 左右两列椭圆左边界
TRUNK_L, TRUNK_R = 277, 516  # 两条纵向汇流线

parts = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" font-family="\'Microsoft YaHei\',\'PingFang SC\',sans-serif">',
'''<defs><marker id="ar" markerWidth="9" markerHeight="9" refX="8" refY="4.5" orient="auto"><path d="M0,0 L9,4.5 L0,9 z" fill="#8a6a2a"/></marker></defs>
<rect width="1240" height="790" fill="#ffffff"/>
<rect x="0" y="0" width="1240" height="6" fill="#1f7a5a"/>
<text x="620" y="38" text-anchor="middle" font-size="22" font-weight="700" fill="#123b2e" letter-spacing="1">虫鸣鸟迹 · 系统用例图</text>
<rect x="262" y="58" width="752" height="660" rx="16" fill="#fcfdfc" stroke="#1f7a5a" stroke-width="2"/>
<text x="638" y="85" text-anchor="middle" font-size="15" font-weight="700" fill="#17604a">虫鸣鸟迹 · 校园生物多样性观测平台</text>''']

rows_top = [136, 194, 252, 310, 368]
uc_top_l = ["注册 / 登录（图形验证码）", "拍照识物（AI Top-3 候选）", "提交 / 修改观测记录", "查看我的观测进度", "报名 / 签到观测活动"]
uc_top_r = ["浏览物种图鉴与收藏", "AI 自然助手提问（三场景）", "查看公告与观察公约", "提交意见反馈", "维护个人资料与密码"]
for y, t in zip(rows_top, uc_top_l):
    parts.append(ell(C1, y, t))
for y, t in zip(rows_top, uc_top_r):
    parts.append(ell(C2, y, t))

rows_bot = [472, 530, 588, 646]
uc_bot_l = ["审核观测（通过 / 驳回）", "批量审核待审队列", "查看 AI 审核辅助建议", "查看审核轨迹与日志"]
uc_bot_r = ["检索 / 导出观测数据", "发布 / 管理观测活动", "维护物种图鉴档案", "生成 AI 审核周报"]
for y, t in zip(rows_bot, uc_bot_l):
    parts.append(ell(C1, y, t, fill="#eef5fa", stroke="#2b6f8a"))
for y, t in zip(rows_bot, uc_bot_r):
    parts.append(ell(C2, y, t, fill="#eef5fa", stroke="#2b6f8a"))

rows_adm = [136, 194, 252, 310, 368, 472, 530, 588]
uc_adm = ["用户与角色权限管理", "维护物种图鉴与封面", "管理活动 / 公告 / 区域", "处理评价与反馈", "配置 AI 提示词与参数", "审计操作 / 登录日志", "查看系统运行监控", "查看数据可视化大屏"]
for y, t in zip(rows_adm, uc_adm):
    parts.append(ell(C3, y, t, w=226, fill="#fdf7ea", stroke="#b87a16"))

# 观测员汇流线（上方通道 + 两条纵向汇流线）
parts.append(f'<path d="M164 250 H{TRUNK_L} V106 H{TRUNK_R} V364" stroke="#1f7a5a" stroke-width="1.5" fill="none"/>')
for y in rows_top:
    parts.append(f'<path d="M{TRUNK_L} {y} H{X_L-2}" stroke="#1f7a5a" stroke-width="1.5"/>')
    parts.append(f'<path d="M{TRUNK_R} {y} H{X_R-2}" stroke="#1f7a5a" stroke-width="1.5"/>')
# 审核专家汇流线（下方通道 + 两条纵向汇流线）
parts.append(f'<path d="M164 560 H{TRUNK_L} V684 H{TRUNK_R} V472" stroke="#2b6f8a" stroke-width="1.5" fill="none"/>')
for y in rows_bot:
    parts.append(f'<path d="M{TRUNK_L} {y} H{X_L-2}" stroke="#2b6f8a" stroke-width="1.5"/>')
    parts.append(f'<path d="M{TRUNK_R} {y} H{X_R-2}" stroke="#2b6f8a" stroke-width="1.5"/>')
# 管理员辐射线
for y in rows_adm:
    parts.append(f'<path d="M1098 330 L{C3+113+2} {y}" stroke="#1f7a5a" stroke-width="1.5" fill="none"/>')

# 本地 AI 引擎节点
parts.append('<rect x="548" y="406" width="168" height="30" rx="15" fill="#fff3d6" stroke="#c58a22" stroke-width="1.5"/>')
parts.append('<text x="632" y="426" text-anchor="middle" font-size="12.5" font-weight="700" fill="#7a5512">«system» 本地 AI 引擎</text>')
def dline(x1, y1, x2, y2):
    return f'<path d="M{x1} {y1} L{x2} {y2}" stroke="#b08430" stroke-width="1.6" stroke-dasharray="5 4" fill="none" marker-end="url(#ar)"/>'
parts.append(dline(556, 406, 448, 207))   # 拍照识物
parts.append(dline(630, 406, 634, 276))   # AI 问答
parts.append(dline(566, 436, 448, 569))   # AI 审核辅助建议
parts.append(dline(654, 436, 640, 622))   # AI 审核周报

# 参与者
parts.append(actor(132, 250, "观测员", "普通注册用户"))
parts.append(actor(132, 560, "审核专家", "生物教研组 / 学生专家"))
parts.append(actor(1128, 330, "管理员", "系统运维与内容管理"))

# 说明
parts.append('<text x="272" y="748" font-size="11.8" fill="#5b6f66">说明：实线表示参与者与用例之间的关联；虚线表示该用例在执行业务时调用本地 AI 引擎（Ollama qwen3.5-9b 与 ONNX Runtime MobileNetV2）。</text>')
parts.append('<text x="272" y="770" font-size="11.8" fill="#5b6f66">角色权限：观测员（USER）可使用观测、识物、问答、图鉴、活动等前台功能；审核专家（EXPERT）额外具备审核、活动管理、物种维护权限；管理员（ADMIN）拥有全部权限。</text>')
parts.append('</svg>')
open(OUT, "w", encoding="utf-8").write("\n".join(parts))
print("written", OUT)
