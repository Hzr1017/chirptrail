# -*- coding: utf-8 -*-
"""把 SVG 设计图以 2 倍分辨率渲染成 PNG（使用系统 Edge）"""
import os, sys
from playwright.sync_api import sync_playwright

def render(svg_path, out_png, scale=2):
    with sync_playwright() as p:
        b = p.chromium.launch(channel="msedge", headless=True)
        import re
        head = open(svg_path, encoding="utf-8").read(600)
        m = re.search(r'viewBox="0 0 (\d+) (\d+)"', head)
        w, h = (int(m.group(1)), int(m.group(2))) if m else (1240, 830)
        ctx = b.new_context(viewport={"width": w, "height": h}, device_scale_factor=scale)
        pg = ctx.new_page()
        pg.goto("file:///" + svg_path.replace("\\", "/"))
        pg.wait_for_timeout(400)
        pg.screenshot(path=out_png, clip={"x": 0, "y": 0, "width": w, "height": h})
        b.close()
    print("saved", out_png)

if __name__ == "__main__":
    src = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.abspath(__file__))
    if os.path.isdir(src):
        for f in sorted(os.listdir(src)):
            if f.endswith(".svg"):
                render(os.path.join(src, f), os.path.join(src, f[:-4] + ".png"))
    else:
        render(src, src[:-4] + ".png")
