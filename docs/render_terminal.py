# -*- coding: utf-8 -*-
"""把终端文本输出渲染成深色终端风格 PNG（用于报告中的测试运行截图）
用法：python render_terminal.py <title> <txt_file> <out_png> [max_lines]
"""
import html, os, sys
from playwright.sync_api import sync_playwright

def main():
    title, txt, out = sys.argv[1], sys.argv[2], sys.argv[3]
    max_lines = int(sys.argv[4]) if len(sys.argv) > 4 else 0
    text = open(txt, encoding="utf-8", errors="replace").read().replace("\r\n", "\n").rstrip()
    lines = text.split("\n")
    if max_lines and len(lines) > max_lines:
        lines = lines[:max_lines] + ["... (共 %d 行，已截取前 %d 行)" % (len(lines), max_lines)]
    body = html.escape("\n".join(lines))
    # 简单着色：PASS 绿、FAIL 红、标题行黄
    body = body.replace("PASS", '<span style="color:#3ddc84">PASS</span>').replace("FAIL", '<span style="color:#ff5f56">FAIL</span>')
    page_html = f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
    body {{ margin:0; background:#0d1117; padding:22px 24px; font-family:'Cascadia Mono','Consolas','Courier New',monospace; }}
    .win {{ background:#0b0f14; border:1px solid #263140; border-radius:10px; overflow:hidden; box-shadow:0 18px 48px rgba(0,0,0,.45); }}
    .bar {{ display:flex; align-items:center; gap:8px; padding:10px 14px; background:#161c24; border-bottom:1px solid #263140; }}
    .dot {{ width:12px; height:12px; border-radius:50%; }}
    .title {{ color:#9fb3c8; font-size:13px; margin-left:8px; }}
    pre {{ margin:0; padding:16px 18px; color:#c9d6e2; font-size:12.5px; line-height:1.62; white-space:pre-wrap; word-break:break-all; }}
    .prompt {{ color:#3ddc84; }}
    </style></head><body><div class="win">
    <div class="bar"><span class="dot" style="background:#ff5f56"></span><span class="dot" style="background:#ffbd2e"></span><span class="dot" style="background:#27c93f"></span><span class="title">{html.escape(title)}</span></div>
    <pre><span class="prompt">PS E://chirptrail&gt;</span> {body}</pre>
    </div></body></html>"""
    tmp = out + ".html"
    open(tmp, "w", encoding="utf-8").write(page_html)
    with sync_playwright() as p:
        b = p.chromium.launch(channel="msedge", headless=True)
        pg = b.new_page(viewport={"width": 1280, "height": 400}, device_scale_factor=1.5)
        pg.goto("file:///" + tmp.replace("\\", "/"))
        pg.wait_for_timeout(300)
        pg.screenshot(path=out, full_page=True)
        b.close()
    os.remove(tmp)
    print("saved", out)

if __name__ == "__main__":
    main()
