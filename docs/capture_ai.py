# -*- coding: utf-8 -*-
"""交互态截图：AI 识别（上传真实物种照片后展示 Top-3 候选）"""
import json, os, urllib.request
from playwright.sync_api import sync_playwright

BASE = "http://127.0.0.1:8080"
OUT = r"E:/chirptrail/docs/screenshots"
IMG = r"E:/chirptrail-data/uploads/species/sp1_1.jpg"

def api(path, payload=None):
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(BASE + path, data=data, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=20) as r:
        return json.loads(r.read().decode("utf-8"))

tok = api("/api/auth/demo-login", {"role": "ADMIN"})["data"]["token"]
user = api("/api/auth/demo-login", {"role": "ADMIN"})["data"]["user"]

with sync_playwright() as p:
    b = p.chromium.launch(channel="msedge", headless=True, args=["--disable-gpu", "--hide-scrollbars"])
    # PC
    ctx = b.new_context(viewport={"width": 1440, "height": 900}, locale="zh-CN")
    pg = ctx.new_page()
    pg.goto(BASE + "/login", wait_until="domcontentloaded")
    pg.evaluate("(a) => { localStorage.setItem('ct_token', a[0]); localStorage.setItem('ct_user', a[1]); }", [tok, json.dumps(user, ensure_ascii=False)])
    pg.goto(BASE + "/identify", wait_until="domcontentloaded")
    pg.wait_for_timeout(1500)
    pg.set_input_files("input[type=file]", IMG)
    pg.wait_for_timeout(800)
    try:
        pg.click("button:has-text('识别')", timeout=3000)
    except Exception as e:
        print("click fallback", e)
    pg.wait_for_timeout(9000)
    pg.screenshot(path=os.path.join(OUT, "pc", "04_identify.png"), full_page=True)
    print("pc identify saved")
    ctx.close()

    # Mobile
    ctx = b.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=2, is_mobile=True, has_touch=True, locale="zh-CN")
    ctx.add_init_script("localStorage.setItem('ct_m_token', %s); localStorage.setItem('ct_m_user', %s);" % (json.dumps(tok), json.dumps(json.dumps(user, ensure_ascii=False))))
    pg = ctx.new_page()
    pg.goto(BASE + "/m/#/identify", wait_until="domcontentloaded")
    pg.wait_for_timeout(1800)
    pg.set_input_files("input[type=file]", IMG)
    pg.wait_for_timeout(10000)
    pg.screenshot(path=os.path.join(OUT, "mobile", "m03_identify.png"), full_page=True)
    print("mobile identify saved")
    b.close()
