# -*- coding: utf-8 -*-
"""Playwright 自动截图脚本：先调用演示登录接口取令牌写入 localStorage，再逐页截图。
用法：python capture.py pc|mobile [只截指定名称,...]
"""
import json, os, sys, time, urllib.request
from playwright.sync_api import sync_playwright

BASE = "http://127.0.0.1:8080"
OUT = r"E:/chirptrail/docs/screenshots"

def api(path, payload=None):
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(BASE + path, data=data, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=20) as r:
        return json.loads(r.read().decode("utf-8"))

def token(role="ADMIN"):
    r = api("/api/auth/demo-login", {"role": role})
    assert r.get("code") == 200, r
    return r["data"]["token"], r["data"]["user"]

PC_PAGES = [
    ("01_login", "/login", 1200, False, None),
    ("02_dashboard", "/dashboard", 4000, True, None),
    ("03_species", "/species", 2500, False, None),
    ("04_identify", "/identify", 1800, False, None),
    ("05_chat", "/chat?q=" + __import__("urllib.parse").parse.quote("菜粉蝶有什么识别特征？和哪些物种容易混淆？"), 16000, False, None),
    ("06_my_obs", "/mine", 2500, False, None),
    ("07_audit", "/audit", 3000, False, None),
    ("08_observations", "/observations", 2500, False, None),
    ("09_users", "/users", 2200, False, None),
    ("10_activities", "/activities", 2200, False, None),
    ("11_feedbacks", "/feedbacks", 2000, False, None),
    ("12_notices", "/notices", 2000, False, None),
    ("13_regions", "/regions", 2000, False, None),
    ("14_ai_config", "/ai-config", 2500, False, None),
    ("15_monitor", "/monitor", 3000, False, None),
    ("16_logs", "/logs", 2000, False, None),
    ("17_profile", "/profile", 2000, False, None),
]

M_PAGES = [
    ("m01_login", "/m/#/login", 1500, False),
    ("m02_home", "/m/#/home", 3000, False),
    ("m03_identify", "/m/#/identify", 2000, False),
    ("m04_chat", "/m/#/chat?q=" + __import__("urllib.parse").parse.quote("第一次去观鸟，需要准备什么？"), 16000, False),
    ("m05_activities", "/m/#/activities", 2200, False),
    ("m06_mine", "/m/#/mine", 2200, True),
    ("m07_species", "/m/#/species", 2200, False),
    ("m08_species_detail", "/m/#/species/1", 3000, True),
    ("m09_my_obs", "/m/#/my-obs", 2200, False),
    ("m10_activity_detail", "/m/#/activity/1", 2500, True),
    ("m11_notices", "/m/#/notices", 2000, False),
]

def main():
    mode = sys.argv[1] if len(sys.argv) > 1 else "pc"
    only = set(sys.argv[2].split(",")) if len(sys.argv) > 2 and sys.argv[2] else None
    tok, user = token("USER" if mode == "mobile" else "ADMIN")
    with sync_playwright() as p:
        browser = p.chromium.launch(channel="msedge", headless=True, args=["--disable-gpu", "--hide-scrollbars"])
        if mode == "pc":
            ctx = browser.new_context(viewport={"width": 1440, "height": 900}, device_scale_factor=1, locale="zh-CN")
        else:
            ctx = browser.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=2, is_mobile=True, has_touch=True, locale="zh-CN")
            ctx.add_init_script("localStorage.setItem('ct_m_token', %s); localStorage.setItem('ct_m_user', %s);" % (json.dumps(tok), json.dumps(json.dumps(user, ensure_ascii=False))))
        page = ctx.new_page()
        logs = []
        page.on("console", lambda m: logs.append(f"[{m.type}] {m.text}") if m.type in ("error",) else None)
        page.on("pageerror", lambda e: logs.append(f"[pageerror] {e}"))
        if mode == "pc":
            page.goto(BASE + "/login", wait_until="domcontentloaded")
            page.evaluate("(a) => { localStorage.setItem('ct_token', a[0]); localStorage.setItem('ct_user', a[1]); }", [tok, json.dumps(user, ensure_ascii=False)])
            pages = PC_PAGES
        else:
            page.goto(BASE + "/m/", wait_until="domcontentloaded")
            pages = M_PAGES
        for item in pages:
            name, path, wait, full = item[0], item[1], item[2], item[3]
            if only and name not in only:
                continue
            try:
                if mode == "pc" and name == "01_login":
                    page.goto(BASE + "/login", wait_until="domcontentloaded")
                    page.evaluate("() => { localStorage.clear(); }")
                page.goto(BASE + path, wait_until="domcontentloaded")
                if mode == "pc" and name != "01_login":
                    page.evaluate("(a) => { localStorage.setItem('ct_token', a[0]); localStorage.setItem('ct_user', a[1]); }", [tok, json.dumps(user, ensure_ascii=False)])
                    page.reload(wait_until="domcontentloaded")
                    page.wait_for_timeout(600)
                page.wait_for_timeout(wait)
                if name == "01_login":
                    pass
                out = os.path.join(OUT, mode, name + ".png")
                page.screenshot(path=out, full_page=full)
                print("saved", out)
            except Exception as e:
                print("FAIL", name, e)
        # 大屏单独用 1600x900
        if mode == "pc" and (not only or "18_screen" in only):
            page2 = ctx.new_page()
            page2.goto(BASE + "/login", wait_until="domcontentloaded")
            page2.evaluate("(a) => { localStorage.setItem('ct_token', a[0]); localStorage.setItem('ct_user', a[1]); }", [tok, json.dumps(user, ensure_ascii=False)])
            page2.set_viewport_size({"width": 1600, "height": 900})
            page2.goto(BASE + "/screen", wait_until="domcontentloaded")
            page2.wait_for_timeout(4500)
            out = os.path.join(OUT, mode, "18_screen.png")
            page2.screenshot(path=out)
            print("saved", out)
        if logs:
            print("--- console errors ---")
            for l in logs[:30]:
                print(l)
        browser.close()

if __name__ == "__main__":
    main()
