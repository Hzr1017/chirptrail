# -*- coding: utf-8 -*-
"""虫鸣鸟迹 API 冒烟测试：只依赖标准库，输出中不打印任何登录凭据。"""
import json
import sys
import time
import urllib.request
import urllib.error
import urllib.parse
import uuid

BASE = "http://127.0.0.1:8080"
results = []


def call(method, path, body=None, tk=None, raw=False, ctype="application/json"):
    url = BASE + urllib.parse.quote(path, safe="/?&=%:,+()[]")
    data = None
    headers = {"Accept": "application/json"}
    if body is not None:
        if raw:
            data = body
            headers["Content-Type"] = ctype
        else:
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
            headers["Content-Type"] = "application/json; charset=utf-8"
    if tk:
        headers["Authorization"] = "Bearer " + tk
    req = urllib.request.Request(url, data=data, method=method, headers=headers)
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            txt = r.read().decode("utf-8-sig", "replace")
            try:
                return r.status, json.loads(txt), int((time.time() - t0) * 1000)
            except Exception:
                return r.status, {"code": r.status, "msg": "OK", "data": {"raw": txt}}, int((time.time() - t0) * 1000)
    except urllib.error.HTTPError as e:
        txt = e.read().decode("utf-8", "replace")
        try:
            return e.code, json.loads(txt), int((time.time() - t0) * 1000)
        except Exception:
            return e.code, {"code": e.code, "msg": txt[:100]}, int((time.time() - t0) * 1000)


def check(name, method, path, expect=200, body=None, tk=None, show=None):
    st, js, ms = call(method, path, body, tk)
    code = js.get("code") if isinstance(js, dict) else None
    ok = (st == expect) or (code == expect)
    brief = ""
    data = js.get("data") if isinstance(js, dict) else None
    if show and data is not None:
        try:
            brief = show(data)
        except Exception as e:
            brief = "show-error:" + str(e)
    elif isinstance(data, dict):
        brief = "keys=" + ",".join(list(data.keys())[:8])
    elif isinstance(data, list):
        brief = "list[%d]" % len(data)
    elif isinstance(data, str):
        brief = data[:40]
    results.append((ok, name, st, code, ms, brief))
    print(("PASS" if ok else "FAIL"), "|", name, "| http", st, "| code", code, "|", ms, "ms |", (js.get("msg") if isinstance(js, dict) else "")[:30], "|", brief)
    return data


def multipart(fields, files):
    boundary = "----chirp" + uuid.uuid4().hex
    out = []
    for k, v in fields.items():
        out.append(("--" + boundary + "\r\n").encode())
        out.append(('Content-Disposition: form-data; name="%s"\r\n\r\n' % k).encode())
        out.append(str(v).encode("utf-8") + b"\r\n")
    for k, (fn, content, ct) in files.items():
        out.append(("--" + boundary + "\r\n").encode())
        out.append(('Content-Disposition: form-data; name="%s"; filename="%s"\r\n' % (k, fn)).encode())
        out.append(("Content-Type: %s\r\n\r\n" % ct).encode())
        out.append(content + b"\r\n")
    out.append(("--" + boundary + "--\r\n").encode())
    return b"".join(out), "multipart/form-data; boundary=" + boundary


def main():
    print("=" * 100)
    print("虫鸣鸟迹 API 冒烟测试  base =", BASE)
    print("=" * 100)

    # ---------- 1. 公共接口
    check("公共配置", "GET", "/api/public/config", show=lambda d: "site=%s demo=%s model=%s" % (d.get("siteName"), d.get("demoMode"), d.get("aiModel")))
    check("公开公告列表", "GET", "/api/public/notices?limit=5", show=lambda d: "count=%d" % len(d))
    check("图形验证码", "GET", "/api/auth/captcha", show=lambda d: "id=%s imgLen=%d" % (d.get("captchaId"), len(d.get("image", ""))))

    # ---------- 2. 未登录 / 越权
    check("未登录访问受保护接口 -> 401", "GET", "/api/stats/overview", expect=401, show=lambda d: str(d))
    check("不存在的接口 -> 404", "GET", "/api/not-exists", expect=404, tk=None, show=lambda d: str(d)[:40])

    # ---------- 3. 三种角色登录
    admin = call("POST", "/api/auth/demo-login", {"role": "ADMIN"})[1]["data"]
    expert = call("POST", "/api/auth/demo-login", {"role": "EXPERT"})[1]["data"]
    user = call("POST", "/api/auth/demo-login", {"role": "USER"})[1]["data"]
    t_admin, t_expert, t_user = admin["token"], expert["token"], user["token"]
    print("PASS | 三种角色演示登录 | admin=%s expert=%s user=%s | %s" % (admin["user"]["nickname"], expert["user"]["nickname"], user["user"]["nickname"], user["user"]["role"]))
    results.append((True, "三种角色演示登录", 200, 200, 0, "ok"))

    check("当前用户信息", "GET", "/api/auth/me", tk=t_user, show=lambda d: "nickname=%s role=%s points=%s" % (d.get("nickname"), d.get("role"), d.get("points")))
    check("普通用户访问审核队列 -> 403", "GET", "/api/audit/queue", expect=403, tk=t_user)
    check("普通用户访问监控接口 -> 403", "GET", "/api/stats/monitor", expect=403, tk=t_user)
    check("普通用户访问用户管理 -> 403", "GET", "/api/user/page", expect=403, tk=t_user)

    # ---------- 4. 管理端只读接口
    check("系统信息", "GET", "/api/system/info", tk=t_admin, show=lambda d: "version=%s routes=%s llm=%s vision=%s" % (d.get("version"), d.get("routes"), d["llm"].get("model"), d["vision"].get("available")))
    check("大屏聚合数据", "GET", "/api/stats/dashboard", tk=t_admin, show=lambda d: "keys=%s topSpecies=%d" % (",".join(d.keys()), len(d.get("topSpecies", []))))
    check("系统监控", "GET", "/api/stats/monitor", tk=t_admin, show=lambda d: "used=%sMB/%sMB requests=%s aiCalls=%s" % (d.get("jvmUsedMb"), d.get("jvmMaxMb"), d.get("requests"), d.get("aiCalls")))
    check("月度趋势", "GET", "/api/stats/trend?months=12", tk=t_admin, show=lambda d: "months=%s total=%s" % (len(d.get("months", [])), sum(d.get("total", []))))
    check("类群分布", "GET", "/api/stats/category", tk=t_admin, show=lambda d: " ; ".join("%s=%s(通过%s)" % (x.get("name"), x.get("total"), x.get("approved")) for x in d))
    check("区域分布", "GET", "/api/stats/region", tk=t_admin, show=lambda d: " ; ".join("%s=%.1f%%" % (x.get("name"), x.get("percent", 0)) for x in d[:3]))
    check("热门物种", "GET", "/api/stats/top-species?limit=5", tk=t_admin, show=lambda d: " ; ".join("%s(%s)" % (x.get("name"), x.get("value")) for x in d))
    check("积分排行榜", "GET", "/api/user/ranking?limit=5", tk=t_user, show=lambda d: " ; ".join("%s(%s)" % (x.get("nickname"), x.get("points")) for x in d))
    check("区域列表", "GET", "/api/region/list", tk=t_admin, show=lambda d: "count=%d" % len(d))

    # ---------- 5. 物种图鉴
    check("物种分页", "GET", "/api/species/page?page=1&size=5&category=鸟类", tk=t_user, show=lambda d: "total=%s first=%s" % (d.get("total"), d["records"][0].get("nameCn") if d.get("records") else "-"))
    check("物种详情", "GET", "/api/species/1", tk=t_user, show=lambda d: "name=%s favorited=%s obs=%d" % (d.get("nameCn"), d.get("favorited"), len(d.get("recentObservations", []))))
    check("类群统计", "GET", "/api/species/category-stats", tk=t_user, show=lambda d: " ; ".join("%s=%s" % (x.get("name"), x.get("speciesCount")) for x in d))

    # ---------- 6. 观测与审核
    check("观测审核列表", "GET", "/api/observation/admin-page?page=1&size=5&status=PENDING", tk=t_admin, show=lambda d: "total=%s" % d.get("total"))
    check("观测队列(待审)", "GET", "/api/audit/queue?page=1&size=5", tk=t_expert, show=lambda d: "total=%s first=%s" % (d.get("total"), d["records"][0].get("proposedName") if d.get("records") else "-"))
    check("我的观测", "GET", "/api/observation/my?page=1&size=5", tk=t_user, show=lambda d: "total=%s" % d.get("total"))
    check("我的观测统计", "GET", "/api/observation/my/stats", tk=t_user, show=lambda d: json.dumps(d, ensure_ascii=False)[:110])
    check("最新通过观测", "GET", "/api/observation/recent?limit=5", tk=t_user, show=lambda d: "count=%d" % len(d))
    check("审核日志", "GET", "/api/audit/logs?page=1&size=5", tk=t_expert, show=lambda d: "total=%s" % d.get("total"))
    check("CSV 导出", "GET", "/api/observation/export?status=APPROVED", tk=t_admin, show=lambda d: "rows=%d" % max(0, str(d.get("raw", "")).count("\r\n") - 1))

    # ---------- 7. AI 能力
    check("模型连通性自检", "GET", "/api/ai/ping", tk=t_admin, show=lambda d: "ok=%s reply=%s costMs=%s vision=%s" % (d.get("ok"), d.get("reply"), d.get("costMs"), d.get("visionAvailable")))
    check("每日小贴士", "GET", "/api/ai/tip", tk=t_user, show=lambda d: str(d.get("tip"))[:50])
    check("AI 调用统计", "GET", "/api/ai/stats", tk=t_admin, show=lambda d: "total=%s successRate=%s fallbackRate=%s chatAnswers=%s" % (d.get("total"), d.get("successRate"), d.get("fallbackRate"), d.get("chatAnswers")))
    check("AI 调用日志", "GET", "/api/ai/logs?page=1&size=5", tk=t_admin, show=lambda d: "total=%s" % d.get("total"))
    check("物种科普简介(大模型)", "GET", "/api/ai/species/1/intro", tk=t_user, show=lambda d: "fallback=%s costMs=%s intro=%s" % (d.get("fallback"), d.get("costMs"), str(d.get("intro"))[:60].replace("\n", " ")))
    check("描述润色(大模型)", "POST", "/api/ai/polish", tk=t_user, body={"text": "在草坪看到一只白色蝴蝶，飞来飞去", "category": "昆虫"}, show=lambda d: "fallback=%s text=%s" % (d.get("fallback"), str(d.get("text") or d.get("polished") or d)[:80].replace("\n", " ")))

    # 取一条待审核记录做审核建议
    q = call("GET", "/api/audit/queue?page=1&size=1", None, t_expert)[1].get("data", {}).get("records", [])
    if q:
        oid = q[0]["id"]
        check("审核辅助建议(大模型) #%s" % oid, "GET", "/api/ai/audit-advice/%s" % oid, tk=t_expert, show=lambda d: "suggestion=%s risk=%s fallback=%s costMs=%s" % (d.get("suggestion"), d.get("riskLevel"), d.get("fallback"), d.get("costMs")))

    # 智能问答（检索增强 + 多轮）
    ans = check("AI 问答(物种检索增强)", "POST", "/api/chat/send", tk=t_user, body={"message": "菜粉蝶长什么样子？和它容易混淆的物种有哪些？", "scene": "SPECIES"},
                show=lambda d: "session=%s costMs=%s fallback=%s refs=%s reply=%s" % (d.get("sessionId"), d.get("costMs"), d.get("fallback"), ",".join(d.get("refs") or []), str(d.get("reply"))[:70].replace("\n", " ")))
    if ans:
        check("会话列表", "GET", "/api/chat/sessions", tk=t_user, show=lambda d: "count=%d" % len(d))
        check("会话消息", "GET", "/api/chat/messages?sessionId=%s" % ans.get("sessionId"), tk=t_user, show=lambda d: "count=%d" % len(d))
    check("AI 问答(AI 使用指引)", "POST", "/api/chat/send", tk=t_user, body={"message": "如何提交一条观测记录？积分怎么获得？", "scene": "GUIDE"}, show=lambda d: "costMs=%s fallback=%s reply=%s" % (d.get("costMs"), d.get("fallback"), str(d.get("reply"))[:70].replace("\n", " ")))
    check("生态洞察周报(大模型)", "GET", "/api/ai/weekly-report", tk=t_admin, show=lambda d: "fallback=%s costMs=%s len=%d head=%s" % (d.get("fallback"), d.get("costMs"), len(str(d.get("report"))), str(d.get("report"))[:50].replace("\n", " ")))

    # ---------- 8. 其它后台接口
    check("用户分页", "GET", "/api/user/page?page=1&size=5", tk=t_admin, show=lambda d: "total=%s" % d.get("total"))
    check("公告管理分页", "GET", "/api/notice/page?page=1&size=5", tk=t_admin, show=lambda d: "total=%s" % d.get("total"))
    check("活动分页", "GET", "/api/activity/page?page=1&size=5", tk=t_admin, show=lambda d: "total=%s" % d.get("total"))
    check("活动列表(移动端)", "GET", "/api/activity/list", tk=t_user, show=lambda d: "count=%d" % len(d))
    check("活动详情", "GET", "/api/activity/5", tk=t_user, show=lambda d: "title=%s mySignup=%s signed=%s" % (d.get("title"), d.get("mySignup"), d.get("signupCount")))
    check("字典分页", "GET", "/api/dict/page?page=1&size=10", tk=t_admin, show=lambda d: "total=%s" % d.get("total"))
    check("提示词模板", "GET", "/api/dict/prompts", tk=t_admin, show=lambda d: "keys=%s" % ",".join(list(d.keys())))
    check("反馈分页", "GET", "/api/feedback/page?page=1&size=5", tk=t_admin, show=lambda d: "total=%s" % d.get("total"))
    check("反馈统计", "GET", "/api/feedback/stats", tk=t_admin, show=lambda d: "total=%s pending=%s avgRating=%s" % (d.get("total"), d.get("pending"), d.get("avgRating")))
    check("操作日志", "GET", "/api/log/oper?page=1&size=5", tk=t_admin, show=lambda d: "total=%s" % d.get("total"))
    check("登录日志", "GET", "/api/log/login?page=1&size=5", tk=t_admin, show=lambda d: "total=%s" % d.get("total"))
    check("日志汇总", "GET", "/api/log/summary", tk=t_admin, show=lambda d: "operToday=%s loginToday=%s" % (d.get("operToday"), d.get("loginToday")))

    # ---------- 9. 参数校验与业务异常
    check("提交观测缺少图片 -> 400", "POST", "/api/observation", expect=400, tk=t_user,
          body={"proposedName": "测试物种", "category": "昆虫", "regionId": 1, "count": 1, "observedAt": "2026-12-27 10:00:00", "description": "测试"})
    check("提交观测非法类群 -> 400", "POST", "/api/observation", expect=400, tk=t_user,
          body={"proposedName": "测试物种", "category": "不存在类群", "regionId": 1, "count": 1, "observedAt": "2026-12-27 10:00:00", "description": "测试"})
    check("重复演示登录角色回退为普通用户", "POST", "/api/auth/demo-login", body={"role": "GUEST"}, show=lambda d: "role=%s" % d["user"]["role"])

    # ---------- 汇总
    passed = sum(1 for r in results if r[0])
    print("-" * 100)
    print("合计 %d 项，通过 %d 项，失败 %d 项" % (len(results), passed, len(results) - passed))
    if passed != len(results):
        print("失败明细：")
        for r in results:
            if not r[0]:
                print("   ", r[1], "http", r[2], "code", r[3], r[5])
    return 0 if passed == len(results) else 1


if __name__ == "__main__":
    sys.exit(main())
