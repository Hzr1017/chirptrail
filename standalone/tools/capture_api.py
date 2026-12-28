# -*- coding: utf-8 -*-
"""抓取在线系统真实接口响应作为单机版本地适配层（localAdapter）的字段规格参考。只调用只读接口与 demo-login。"""
import json, urllib.request, urllib.error, os, sys
BASE = "http://127.0.0.1:8080"
OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "fixtures")
os.makedirs(OUT, exist_ok=True)

def call(path, payload=None, token=None):
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(BASE + path, data=data, headers={"Content-Type": "application/json"})
    if token: req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=150) as r:
            return json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        try: return json.loads(e.read().decode())
        except Exception: return {"code": e.code, "raw": True}

def save(name, obj):
    with open(os.path.join(OUT, name + ".json"), "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
    d = obj.get("data") if isinstance(obj, dict) else None
    if isinstance(d, list): info = "list[%d] keys=%s" % (len(d), list(d[0].keys())[:12] if d and isinstance(d[0], dict) else "")
    elif isinstance(d, dict): info = "dict keys=" + str(list(d.keys())[:16])
    else: info = repr(d)[:60]
    print("%-22s code=%s %s" % (name, obj.get("code") if isinstance(obj, dict) else "?", info))

tok = {}
for role in ("ADMIN", "EXPERT", "OBSERVER"):
    t = call("/api/auth/demo-login", {"role": role})
    save("auth_demo_" + role.lower(), t)
    if t.get("code") == 200: tok[role] = t["data"]["token"]
TOK = tok.get("ADMIN") or tok.get("OBSERVER") or ""
print("tokens:", {k: bool(v) for k, v in tok.items()})

get_list = [
 ("/api/public/config", "public_config"),
 ("/api/public/notices?limit=4", "public_notices4"),
 ("/api/public/notices?limit=30", "public_notices30"),
 ("/api/auth/captcha", "auth_captcha"),
 ("/api/region/list", "region_list"),
 ("/api/ai/tip", "ai_tip"),
 ("/api/species/page?page=1&size=10", "species_page"),
 ("/api/species/page?keyword=%E8%8F%9C&page=1&size=10", "species_page_kw"),
 ("/api/species/1", "species_detail"),
 ("/api/species/favorites/mine", "species_fav_mine"),
 ("/api/ai/species/1/intro", "ai_species_intro"),
 ("/api/chat/sessions", "chat_sessions"),
 ("/api/observation/recent?limit=6", "obs_recent"),
 ("/api/observation/my/stats", "obs_my_stats"),
 ("/api/observation/my?page=1&size=10", "obs_my"),
 ("/api/observation/1", "obs_detail"),
 ("/api/activity/list", "activity_list"),
 ("/api/activity/1", "activity_detail"),
]
for path, name in get_list:
    save(name, call(path, None, TOK))
for name, an in (("public_notices4", "public_notices4"), ("species_page", "species_page"), ("activity_list", "activity_list"), ("obs_recent", "obs_recent")):
    d = json.load(open(os.path.join(OUT, name + ".json"), encoding="utf-8")).get("data")
    first = d["list"][0]["id"] if isinstance(d, dict) and isinstance(d.get("list"), list) and d["list"] else (d[0]["id"] if isinstance(d, list) and d else None)
    if first is None: continue
    if name == "public_notices4": save("public_notice_detail", call("/api/public/notices/%s" % first, None, TOK))
    if name == "activity_list": save("activity_detail", call("/api/activity/%s" % first, None, TOK))
    if name == "obs_recent": save("obs_detail", call("/api/observation/%s" % first, None, TOK))
# 我的观测：用观测员账号
if tok.get("OBSERVER"):
    save("obs_my_observer", call("/api/observation/my?page=1&size=10", None, tok["OBSERVER"]))
    save("obs_my_stats_observer", call("/api/observation/my/stats", None, tok["OBSERVER"]))
    save("species_fav_mine_observer", call("/api/species/favorites/mine", None, tok["OBSERVER"]))
    s = call("/api/chat/sessions", None, tok["OBSERVER"])
    save("chat_sessions_observer", s)
    if s.get("code") == 200 and s["data"]:
        sid = s["data"][0]["id"]
        save("chat_messages", call("/api/chat/messages?sessionId=%s" % sid, None, tok["OBSERVER"]))
