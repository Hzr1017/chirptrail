# -*- coding: utf-8 -*-
"""多端实时互联端到端测试（WebSocket 推送 + 扫码登录 + 断线补发）。
依赖：pip install websocket-client
用法：D:\\python3.12\\python.exe server/test/sync_e2e.py
测试结束后自动清理测试公告与测试观测记录，不遗留脏数据。
"""
import base64
import json
import queue
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

import websocket

BASE = "http://127.0.0.1:8080"
WS_BASE = "ws://127.0.0.1:8080"
opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))

PASS, FAIL = [], []


def call(method, path, body=None, tk=None):
    url = BASE + path
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    headers = {"Accept": "application/json"}
    if data is not None:
        headers["Content-Type"] = "application/json; charset=utf-8"
    if tk:
        headers["Authorization"] = "Bearer " + tk
    req = urllib.request.Request(url, data=data, method=method, headers=headers)
    try:
        with opener.open(req, timeout=20) as r:
            return r.status, json.loads(r.read().decode("utf-8-sig"))
    except urllib.error.HTTPError as e:
        try:
            return e.code, json.loads(e.read().decode("utf-8-sig"))
        except Exception:
            return e.code, {"msg": "http error"}


def check(name, cond, detail=""):
    if cond:
        PASS.append(name)
        print(f"[PASS] {name} {detail}")
    else:
        FAIL.append(name)
        print(f"[FAIL] {name} {detail}")


class WsClient:
    def __init__(self, token, since=0):
        self.q = queue.Queue()
        self.ws = websocket.create_connection(f"{WS_BASE}/ws/push?token={token}&since={since}", timeout=8)
        self.last_seq = since
        self.closed = False
        self.t = threading.Thread(target=self._reader, daemon=True)
        self.t.start()

    def _reader(self):
        while not self.closed:
            try:
                txt = self.ws.recv()
            except Exception:
                break
            if not txt or txt == "pong":
                continue
            try:
                obj = json.loads(txt)
            except Exception:
                continue
            if obj.get("seq"):
                self.last_seq = max(self.last_seq, int(obj["seq"]))
            self.q.put(obj)

    def wait_for(self, ev_type, timeout=6, pred=None):
        deadline = time.time() + timeout
        while time.time() < deadline:
            try:
                obj = self.q.get(timeout=max(0.1, deadline - time.time()))
            except queue.Empty:
                break
            if obj.get("type") == ev_type and (pred is None or pred(obj.get("data") or {})):
                return obj
        return None

    def close(self):
        self.closed = True
        try:
            self.ws.close()
        except Exception:
            pass


def make_png(w=80, h=80):
    import struct
    import zlib

    def chunk(tag, data):
        c = struct.pack(">I", len(data)) + tag + data
        return c + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = b"".join(b"\x00" + b"\x2f\x9e\x6e" * w for _ in range(h))
    return (b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 6))
            + chunk(b"IEND", b""))


def main():
    # 0. 局域网地址探测（排除 VMware 虚拟网卡）
    st, r = call("GET", "/api/public/lan-info")
    lan = r.get("data") or {}
    print("lan-info:", lan.get("ip"), lan.get("url"), "qr:", lan.get("qrContent"))
    check("局域网 IP 自动探测排除虚拟网卡", st == 200 and lan.get("ip") not in ("192.168.192.1", "192.168.245.1"), lan.get("ip"))
    cq = json.loads(lan.get("qrContent") or "{}")
    check("连接二维码内容格式正确", cq.get("t") == "connect" and cq.get("url", "").startswith("http://"))

    # 1. 登录手机用户（观测员）与电脑管理员
    st, ru = call("POST", "/api/auth/demo-login", {"role": "USER"})
    user_tk = ru["data"]["token"]
    user_info = ru["data"]["user"]
    st, ra = call("POST", "/api/auth/demo-login", {"role": "ADMIN"})
    admin_tk = ra["data"]["token"]

    admin_ws = WsClient(admin_tk)
    user_ws = WsClient(user_tk)
    time.sleep(0.4)
    st, ps = call("GET", "/api/push/status", tk=user_tk)
    check("WebSocket 双端握手鉴权上线", (ps.get("data") or {}).get("online", 0) >= 2, f"online={ (ps.get('data') or {}).get('online') }")

    # 无效 token 必须被拒绝（服务端握手后立即发送关闭帧并断开）
    try:
        bad = websocket.create_connection(WS_BASE + "/ws/push?token=bad-token", timeout=5)
        try:
            msg = bad.recv()
            rejected = (msg == "" or msg is None)
        except Exception:
            rejected = True
        bad.close()
    except Exception:
        rejected = True
    check("无效 Token 的 WebSocket 连接被拒绝", rejected)

    # 2. 扫码登录电脑流程
    st, rt = call("POST", "/api/auth/qr/ticket")
    ticket = rt["data"]["ticket"]
    qr_obj = json.loads(rt["data"]["qrContent"])
    check("PC 创建扫码登录票据", st == 200 and qr_obj.get("t") == "login" and len(ticket) == 32)

    st0, rs0 = call("GET", "/api/auth/qr/status?ticket=" + ticket)
    check("确认前票据状态为 PENDING", rs0.get("data", {}).get("status") == "PENDING")

    st, _ = call("POST", "/api/auth/qr/scan", {"ticket": ticket}, user_tk)
    _, rs1 = call("GET", "/api/auth/qr/status?ticket=" + ticket)
    check("手机扫码后 PC 端状态变 SCANNED", rs1.get("data", {}).get("status") == "SCANNED")

    st, _ = call("POST", "/api/auth/qr/confirm", {"ticket": ticket}, user_tk)
    _, rs2 = call("GET", "/api/auth/qr/status?ticket=" + ticket)
    auth = (rs2.get("data") or {}).get("auth") or {}
    pc_token = auth.get("token", "")
    st_me, rme = call("GET", "/api/auth/me", tk=pc_token)
    check("手机确认后 PC 获取独立 JWT 并可用于鉴权",
          rs2.get("data", {}).get("status") == "CONFIRMED" and st_me == 200
          and rme.get("data", {}).get("username") == user_info.get("username"))

    _, rs3 = call("GET", "/api/auth/qr/status?ticket=" + ticket)
    check("票据一次性消费（再次查询失效）", rs3.get("data", {}).get("status") in ("EXPIRED", "CONSUMED"))

    st_conf_again, _ = call("POST", "/api/auth/qr/confirm", {"ticket": ticket}, user_tk)
    check("已消费票据不可重复授权", st_conf_again in (400, 410))

    # 3. 手机上报观测 -> 电脑端实时收到 observation.created
    png_bytes = make_png(80, 80)
    boundary = "----CtBoundaryE2E"
    body = (
        (f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"e2e_test.png\"\r\n"
         "Content-Type: image/png\r\n\r\n").encode("utf-8") + png_bytes + f"\r\n--{boundary}--\r\n".encode("utf-8")
    )
    req_up = urllib.request.Request(BASE + "/api/file/upload", data=body, method="POST", headers={
        "Authorization": "Bearer " + user_tk, "Content-Type": f"multipart/form-data; boundary={boundary}"
    })
    with opener.open(req_up, timeout=20) as resp_up:
        ru_img = json.loads(resp_up.read().decode("utf-8-sig"))
    img_id = (ru_img.get("data") or {}).get("imageId")
    check("multipart 图片上传成功", img_id is not None, str(ru_img.get("msg")))
    _, r_reg = call("GET", "/api/region/list", tk=user_tk)
    regs = r_reg.get("data") or []
    region_id = regs[0]["id"] if regs else None
    _, r_sp = call("GET", "/api/species/page?page=1&size=1", tk=user_tk)
    sp_items = (r_sp.get("data") or {}).get("list") or (r_sp.get("data") or {}).get("records") or []
    sp0 = sp_items[0] if sp_items else {}
    sp_id = sp0.get("id")
    sp_cat = sp0.get("category") or "BIRD"
    sp_name = sp0.get("nameCn") or "珠颈斑鸠"

    st, r_obs = call("POST", "/api/observation", {
        "proposedName": sp_name, "category": sp_cat, "regionId": region_id, "count": 1,
        "observedAt": time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(time.time() - 60)), "description": "多端实时互联自动联调记录",
        "imageIds": [img_id] if img_id else []
    }, user_tk)
    obs_id = (r_obs.get("data") or {}).get("id")
    check("手机端提交观测成功", st == 200 and obs_id is not None, str(r_obs.get("msg")))

    ev_created = admin_ws.wait_for("observation.created", pred=lambda d: d.get("id") == obs_id)
    check("电脑管理端实时收到新上报推送", ev_created is not None,
          (ev_created or {}).get("data", {}).get("name", ""))

    # 4. 电脑端驳回审核 -> 手机端实时收到 observation.audited（随后撤回清理测试数据）
    st_aud, r_aud = call("POST", f"/api/audit/{obs_id}", {"action": "REJECT", "remark": "联调测试：图片为测试图，请补拍真实照片"}, admin_tk)
    ev_audited = user_ws.wait_for("observation.audited", pred=lambda d: d.get("id") == obs_id)
    if ev_audited is None:
        leftover = []
        while not user_ws.q.empty():
            leftover.append(user_ws.q.get_nowait())
        print("audit response:", st_aud, r_aud, "leftover user events:", leftover)
    check("手机端实时收到审核结果与理由推送",
          ev_audited is not None and ev_audited["data"].get("approved") is False
          and "联调测试" in (ev_audited["data"].get("remark") or ""),
          (ev_audited or {}).get("data", {}).get("speciesName", ""))

    st_del, _ = call("DELETE", f"/api/observation/{obs_id}", tk=user_tk)
    check("测试观测记录已撤回清理", st_del == 200)

    # 5. 电脑发公告 -> 全员实时收到 notice.created
    st_n1, r_n1 = call("POST", "/api/notice", {
        "title": "多端互联联调测试公告A", "content": "验证 WebSocket 全员广播功能，测试后自动删除。", "status": 1
    }, admin_tk)
    nid1 = r_n1.get("data")
    if not isinstance(nid1, int):
        print("notice create failed:", st_n1, r_n1)
    ev_n_admin = admin_ws.wait_for("notice.created", pred=lambda d: d.get("id") == nid1)
    ev_n_user = user_ws.wait_for("notice.created", pred=lambda d: d.get("id") == nid1)
    check("公告发布后电脑与手机同时实时收到广播", ev_n_admin is not None and ev_n_user is not None)

    # 6. 断线期间的消息在重连时按 since 自动补发
    last_seq_before_close = user_ws.last_seq
    user_ws.close()
    time.sleep(0.4)
    _, r_n2 = call("POST", "/api/notice", {
        "title": "断线补发测试公告B", "content": "模拟手机切后台断线期间发布的公告，重连后应补发。", "status": 1
    }, admin_tk)
    nid2 = r_n2.get("data")
    time.sleep(0.4)
    user_ws2 = WsClient(user_tk, since=last_seq_before_close)
    ev_replay = user_ws2.wait_for("notice.created", pred=lambda d: d.get("id") == nid2)
    check("断线重连自动补发离线期间的公告", ev_replay is not None)
    user_ws2.close()

    # 清理测试公告
    call("DELETE", f"/api/notice/{nid1}", tk=admin_tk)
    call("DELETE", f"/api/notice/{nid2}", tk=admin_tk)
    admin_ws.close()
    print(f"\n汇总：PASS={len(PASS)} FAIL={len(FAIL)}")
    if FAIL:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
