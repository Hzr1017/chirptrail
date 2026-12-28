# -*- coding: utf-8 -*-
"""把在线系统 MySQL 数据导出为单机版（assets/seed）使用的 JSON 种子与压缩图片。"""
import json, os, re, subprocess, sys
from concurrent.futures import ThreadPoolExecutor
from PIL import Image

MYSQL = r"E:/mysql/mysql-8.4.9-winx64/bin/mysql.exe"
IMG_SRC = r"E:/chirptrail-data"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "android", "app", "src", "main", "assets", "seed")
os.makedirs(OUT, exist_ok=True)

def camel(s):
    p = s.split("_")
    return p[0] + "".join(x[:1].upper() + x[1:] for x in p[1:])

def q(sql):
    r = subprocess.run([MYSQL, "-uroot", "-N", "-B", "-r", "--default-character-set=utf8mb4", "-e", sql],
                       capture_output=True)
    if r.returncode != 0:
        raise RuntimeError(r.stderr.decode("utf-8", "replace"))
    return r.stdout.decode("utf-8")

def ts(v):
    if isinstance(v, str) and re.match(r"^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d+$", v):
        return v[:19]
    return v

def table(name, cols=None):
    if cols is None:
        cols = q("SELECT column_name FROM information_schema.columns WHERE table_schema='chirptrail' AND table_name='%s' ORDER BY ordinal_position;" % name).split()
    obj = "JSON_OBJECT(" + ",".join("'%s',`%s`" % (c, c) for c in cols) + ")"
    raw = q("SELECT JSON_ARRAYAGG(%s) FROM chirptrail.`%s`;" % (obj, name)) or "null"
    rows = json.loads(raw) or []
    out = []
    for r in rows:
        out.append({camel(k): ts(v) for k, v in r.items()})
    return out

def dump(name, data):
    p = os.path.join(OUT, name)
    with open(p, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
    print("%-18s %8.1f KB  rows=%s" % (name, os.path.getsize(p) / 1024, len(data) if isinstance(data, (list, dict)) else "-"))

print("== 导出表 ==")
users = table("sys_user", ["id", "username", "nickname", "avatar", "role", "email", "phone", "bio", "points", "status", "last_login_time", "create_time"])
species = table("species")
regions = table("region")
dicts = table("dict_data")
notices = table("notice")
acts = table("activity")
signups = table("activity_signup")
favs = table("species_favorite")
obs = table("observation")
imgs = table("observation_image")
audits = table("audit_log")
# 观测的 ai_candidates 为 JSON 字符串，解析成数组
for o in obs:
    ac = o.get("aiCandidates")
    if isinstance(ac, str) and ac:
        try: o["aiCandidates"] = json.loads(ac)
        except Exception: o["aiCandidates"] = []
    elif ac is None:
        o["aiCandidates"] = []
# 图片按观测分组
by_obs = {}
for im in imgs:
    by_obs.setdefault(str(im["observationId"]), []).append({k: im[k] for k in ("url", "originalName", "sizeKb", "width", "height")})
# 审核日志按观测分组
by_log = {}
for a in audits:
    by_log.setdefault(str(a["observationId"]), []).append({"action": a["action"], "remark": a.get("remark") or "", "createTime": a["createTime"], "auditorId": a["auditorId"]})

# 用户去掉敏感字段（无密码）
for u in users:
    for k in ("lastLoginIp",):
        u.pop(k, None)

dump("users.json", users)
dump("species.json", species)
dump("regions.json", regions)
dump("dicts.json", dicts)
dump("notices.json", notices)
dump("activities.json", acts)
dump("activity_signups.json", signups)
dump("favorites.json", favs)
dump("observations.json", obs)
dump("obs_images.json", by_obs)
dump("obs_logs.json", by_log)

print("== 压缩图片 ==")
jobs = []
for dp, dn, fn in os.walk(os.path.join(IMG_SRC, "uploads")):
    for f in fn:
        if f.lower().endswith((".jpg", ".jpeg", ".png", ".webp")):
            src = os.path.join(dp, f)
            rel = os.path.relpath(src, IMG_SRC).replace("\\", "/")
            jobs.append((src, rel))

def conv(job):
    src, rel = job
    dst = os.path.join(OUT, rel)
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    try:
        im = Image.open(src).convert("RGB")
        w, h = im.size
        seg = rel.split("/")[1] if rel.count("/") > 1 else ""
        maxw, qual = (400, 62) if seg == "obs" else (540, 74) if seg == "species" else (720, 76)
        if w > maxw:
            im = im.resize((maxw, int(h * maxw / w)), Image.LANCZOS)
        im.save(dst, "JPEG", quality=qual, optimize=True, progressive=True)
        return os.path.getsize(src), os.path.getsize(dst)
    except Exception as e:
        print("ERR", rel, e)
        return 0, 0

tot_src = tot_dst = 0
with ThreadPoolExecutor(8) as ex:
    for a, b in ex.map(conv, jobs):
        tot_src += a; tot_dst += b
print("images: %d 个, 原 %.1f MB -> 压缩后 %.1f MB" % (len(jobs), tot_src / 1048576, tot_dst / 1048576))

# 生成索引统计
meta = {
    "generatedAt": "2026-12-28",
    "counts": {"users": len(users), "species": len(species), "regions": len(regions), "observations": len(obs),
               "images": len(imgs), "favorites": len(favs), "activities": len(acts), "signups": len(signups),
               "notices": len(notices), "dicts": len(dicts), "auditLogs": len(audits)},
    "imageBytes": tot_dst,
}
dump("meta.json", meta)
print(json.dumps(meta, ensure_ascii=False))
