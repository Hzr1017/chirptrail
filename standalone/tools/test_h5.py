# -*- coding: utf-8 -*-
"""桌面浏览器（模拟手机视口）端到端验证单机版 H5：登录、首页、图鉴、识物上报、问答、活动、公告、我的。"""
import os, sys, time
from playwright.sync_api import sync_playwright
BASE = "http://127.0.0.1:5188"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOT = os.path.join(ROOT, "shots")
IMG = os.path.join(ROOT, "android", "app", "src", "main", "assets", "seed", "uploads", "species", "sp1_1.jpg")

def run():
    with sync_playwright() as p:
        b = p.chromium.launch(channel="msedge", headless=True, args=["--disable-gpu"])
        ctx = b.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=2, locale="zh-CN", is_mobile=True, has_touch=True)
        pg = ctx.new_page()
        errs = []
        pg.on("console", lambda m: errs.append("console." + m.type + ": " + m.text[:140]) if m.type == "error" else None)
        pg.on("pageerror", lambda e: errs.append("pageerror: " + str(e)[:160]))
        pg.on("requestfailed", lambda r: errs.append("reqfail: " + r.url[:120]))
        def txt(): return " ".join(pg.inner_text("body").split())
        def shot(name): pg.screenshot(path=os.path.join(SHOT, name + ".png"), full_page=False)

        pg.goto(BASE + "/#/login", wait_until="domcontentloaded"); pg.wait_for_timeout(2200)
        print("login page:", txt()[:80])
        pg.get_by_role("button", name="登 录").click(); pg.wait_for_timeout(2500)
        print("after login url:", pg.url.split("#")[-1], "| text:", txt()[:90])
        shot("t01_home")

        pg.goto(BASE + "/#/species"); pg.wait_for_timeout(1600)
        print("species:", txt()[:110]); shot("t02_species")
        pg.locator(".sp-item").first.click(); pg.wait_for_timeout(1800)
        print("species detail:", txt()[:120]); shot("t03_species_detail")

        pg.goto(BASE + "/#/identify"); pg.wait_for_timeout(1600)
        pg.set_input_files("input[type=file]", IMG); pg.wait_for_timeout(4500)
        t = txt(); print("identify after upload:", t[t.find("AI 识别"):t.find("AI 识别")+180] if "AI 识别" in t else t[:160]); shot("t04_identify")
        try:
            pg.locator("textarea").first.fill("叶背发现一只白色蝴蝶，翅面有黑斑，停歇在花坛边缘的菜叶上，体长约2厘米")
            pg.wait_for_timeout(300)
        except Exception as e: print("fill err", e)
        pg.get_by_role("button", name="提交观测").click(); pg.wait_for_timeout(2500)
        print("after submit url:", pg.url.split("#")[-1], "| text:", txt()[:140]); shot("t05_myobs")
        try:
            pg.locator(".o-item").first.click(); pg.wait_for_timeout(1500); shot("t06_obs_detail"); print("obs detail:", txt()[:130])
            pg.locator(".van-popup__close-icon, .van-overlay").first.click(force=True); pg.wait_for_timeout(500)
        except Exception as e: print("detail err", str(e)[:100])

        pg.goto(BASE + "/#/chat"); pg.wait_for_timeout(1500)
        pg.locator(".prompt").first.click(); pg.wait_for_timeout(3500)
        print("chat:", txt()[:200]); shot("t07_chat")

        pg.goto(BASE + "/#/activities"); pg.wait_for_timeout(1500); print("activities:", txt()[:110]); shot("t08_activities")
        pg.locator(".act-item").first.click(); pg.wait_for_timeout(1500); print("act detail:", txt()[:130]); shot("t09_activity_detail")

        pg.goto(BASE + "/#/notices"); pg.wait_for_timeout(1200)
        pg.locator(".n-item").first.click(); pg.wait_for_timeout(1200); print("notice:", txt()[:110]); shot("t10_notice")

        pg.goto(BASE + "/#/mine"); pg.wait_for_timeout(1400); print("mine:", txt()[:120]); shot("t11_mine")
        print("ERRORS:", errs if errs else "none")
        b.close()

if __name__ == "__main__":
    run()
