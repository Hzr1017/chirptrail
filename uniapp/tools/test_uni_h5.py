# -*- coding: utf-8 -*-
"""uni-app H5 端到端验证（离线模式）：登录、首页、图鉴、识物上报、问答、活动、公告、我的。"""
import os, sys, time
from playwright.sync_api import sync_playwright

BASE = os.environ.get("UNI_BASE", "http://localhost:5173")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOT = os.path.join(ROOT, "shots")
IMG = r"E:/chirptrail/uniapp/static/uploads/species/sp1_1.jpg"
os.makedirs(SHOT, exist_ok=True)


def run():
    with sync_playwright() as p:
        b = p.chromium.launch(channel="msedge", headless=True, args=["--disable-gpu"])
        ctx = b.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=2, locale="zh-CN", is_mobile=True, has_touch=True)
        pg = ctx.new_page()
        errs = []
        pg.on("console", lambda m: errs.append("console." + m.type + ": " + m.text[:160]) if m.type == "error" else None)
        pg.on("pageerror", lambda e: errs.append("pageerror: " + str(e)[:200]))

        def txt():
            return " ".join(pg.inner_text("body").split())

        def shot(name):
            pg.screenshot(path=os.path.join(SHOT, name + ".png"), full_page=False)

        def wait_text(s, timeout=15000):
            try:
                pg.wait_for_function("(s) => document.body.innerText.includes(s)", arg=s, timeout=timeout)
                return True
            except Exception:
                return False

        def go(page, wait):
            pg.goto(BASE + "/#/pages/" + page, wait_until="domcontentloaded")
            wait_text(wait, 20000)
            pg.wait_for_timeout(700)

        # 切到离线模式并刷新
        pg.goto(BASE + "/", wait_until="domcontentloaded")
        pg.wait_for_timeout(3000)
        pg.evaluate("localStorage.setItem('ct_uni_local','1')")
        pg.reload(wait_until="domcontentloaded")
        pg.wait_for_timeout(4000)
        print("login page:", txt()[:110])
        pg.get_by_text("登 录", exact=True).click()
        ok = wait_text("今天也在校园里", 20000)
        pg.wait_for_timeout(1200)
        print("home ok=%s url=%s text=%s" % (ok, pg.url.split("#")[-1], txt()[:120]))
        shot("u01_home")

        # 物种图鉴
        go("species/species", "共收录")
        pg.wait_for_timeout(1000)
        print("species:", txt()[:120])
        shot("u02_species")
        pg.locator(".sp-item").first.click()
        wait_text("物种简介", 15000)
        pg.wait_for_timeout(1000)
        print("species detail:", txt()[:120])
        shot("u03_species_detail")
        # AI 科普
        try:
            pg.get_by_text("生成科普介绍", exact=True).click()
            pg.wait_for_timeout(1500)
            print("intro:", txt()[txt().find("AI 物种科普"):][:160])
        except Exception as e:
            print("intro err", str(e)[:120])
        shot("u04_species_intro")

        # 识物上报
        go("identify/identify", "AI 识物上报")
        pg.wait_for_timeout(1000)
        with pg.expect_file_chooser(timeout=10000) as fc:
            pg.get_by_text("拍照 / 从相册选择", exact=True).click()
        fc.value.set_files(IMG)
        ok = wait_text("AI 识别候选", 20000)
        pg.wait_for_timeout(1500)
        print("identify after upload ok=%s:" % ok, txt()[txt().find("AI 识别"):][:180])
        shot("u05_identify")
        try:
            pg.locator("textarea").first.fill("叶背发现一只白色蝴蝶，翅面有黑斑，停歇在花坛边缘的菜叶上，体长约2厘米")
            pg.wait_for_timeout(400)
        except Exception as e:
            print("fill err", str(e)[:120])
        pg.get_by_text("提交观测", exact=True).click()
        pg.wait_for_timeout(3000)
        print("after submit url:", pg.url.split("#")[-1], "text:", txt()[:140])
        shot("u06_myobs")
        try:
            pg.locator(".o-item").first.click()
            wait_text("观测记录详情", 10000)
            pg.wait_for_timeout(800)
            print("obs detail:", txt()[:130])
            shot("u07_obs_detail")
        except Exception as e:
            print("obs detail err", str(e)[:120])

        # 问答
        go("chat/chat", "AI 自然助手")
        pg.wait_for_timeout(1200)
        try:
            pg.locator(".prompt").first.click()
            wait_text("离线模板回答", 15000)
            pg.wait_for_timeout(1200)
            print("chat:", txt()[:220])
        except Exception as e:
            print("chat err", str(e)[:150])
        shot("u08_chat")

        # 活动
        go("activities/activities", "自然观察活动")
        pg.wait_for_timeout(1000)
        print("activities:", txt()[:120])
        shot("u09_activities")
        if pg.locator(".act-item").count():
            pg.locator(".act-item").first.click()
            wait_text("活动介绍", 15000)
            pg.wait_for_timeout(1000)
            print("act detail:", txt()[:140])
            shot("u10_activity_detail")

        # 公告
        go("notices/notices", "校园公告")
        pg.wait_for_timeout(800)
        if pg.locator(".n-item").count():
            pg.locator(".n-item").first.click()
            pg.wait_for_timeout(1200)
            print("notice:", txt()[:120])
        shot("u11_notice")

        # 我的
        go("mine/mine", "我的观测")
        pg.wait_for_timeout(1200)
        print("mine:", txt()[:140])
        shot("u12_mine")
        try:
            pg.get_by_text("关于平台", exact=True).click()
            pg.wait_for_timeout(800)
            print("about:", txt()[txt().find("关于虫鸣鸟迹"):][:150])
            shot("u13_about")
        except Exception as e:
            print("about err", str(e)[:120])

        print("ERRORS:", errs if errs else "none")
        b.close()


if __name__ == "__main__":
    run()
