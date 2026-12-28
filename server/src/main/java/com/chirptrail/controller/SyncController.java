package com.chirptrail.controller;

import com.chirptrail.framework.Router;
import com.chirptrail.push.PushHub;
import com.chirptrail.service.QrLoginService;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 多端实时互联接口：扫码登录票据、局域网服务器信息、在线推送状态 */
public final class SyncController {
    private SyncController() {}

    public static void register(Router r) {
        r.post("/api/auth/qr/ticket", "PUBLIC", null, null, ctx -> QrLoginService.createTicket());

        r.get("/api/auth/qr/status", "PUBLIC", null, null, ctx ->
                QrLoginService.status(ctx.q("ticket"), ctx.ip(), ctx.ua()));

        r.post("/api/auth/qr/scan", "LOGIN", null, null, ctx -> QrLoginService.scan(ctx.str("ticket")));

        r.post("/api/auth/qr/confirm", "LOGIN", "多端互联", "确认电脑扫码登录", ctx ->
                QrLoginService.confirm(ctx.str("ticket"), ctx.uid()));

        r.get("/api/public/lan-info", "PUBLIC", null, null, ctx -> {
            int port = ctx.req.getLocalPort() > 0 ? ctx.req.getLocalPort() : 8080;
            return lanInfo(port);
        });

        r.get("/api/push/status", "LOGIN", null, null, ctx -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("online", PushHub.onlineCount());
            m.put("seq", PushHub.currentSeq());
            m.put("clients", PushHub.snapshotClients());
            return m;
        });
    }

    /** 自动探测局域网地址：排除 VMware / VirtualBox / Hyper-V 虚拟网卡与回环地址，WLAN/物理网卡优先 */
    private static Map<String, Object> lanInfo(int port) {
        List<Map<String, String>> candidates = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                try {
                    if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                    String label = ((ni.getName() == null ? "" : ni.getName()) + " "
                            + (ni.getDisplayName() == null ? "" : ni.getDisplayName())).toLowerCase();
                    boolean virtual = label.contains("vmware") || label.contains("virtualbox")
                            || label.contains("hyper-v") || label.contains("vethernet") || label.contains("radmin");
                    Enumeration<InetAddress> addrs = ni.getInetAddresses();
                    while (addrs.hasMoreElements()) {
                        InetAddress a = addrs.nextElement();
                        if (!(a instanceof Inet4Address) || a.isLoopbackAddress() || a.isLinkLocalAddress()) continue;
                        String ip = a.getHostAddress();
                        if (!isPrivateLan(ip)) continue;
                        int priority = virtual ? 3 : (isLikelyVirtualSubnet(ip) ? 2 : (ifaceHint(ni) ? 0 : 1));
                        Map<String, String> item = new LinkedHashMap<>();
                        item.put("ip", ip);
                        item.put("url", "http://" + ip + ":" + port);
                        item.put("priority", String.valueOf(priority));
                        item.put("iface", ni.getDisplayName() == null ? ni.getName() : ni.getDisplayName());
                        candidates.add(item);
                    }
                } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
        candidates.sort((a, b) -> Integer.compare(Integer.parseInt(a.get("priority")), Integer.parseInt(b.get("priority"))));

        String bestIp = candidates.isEmpty() ? "127.0.0.1" : candidates.get(0).get("ip");
        String url = "http://" + bestIp + ":" + port;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ip", bestIp);
        out.put("port", port);
        out.put("url", url);
        out.put("qrContent", "{\"t\":\"connect\",\"url\":\"" + url + "\"}");
        out.put("candidates", candidates);
        return out;
    }

    private static boolean ifaceHint(NetworkInterface ni) {
        String s = ((ni.getName() == null ? "" : ni.getName()) + " " + (ni.getDisplayName() == null ? "" : ni.getDisplayName())).toLowerCase();
        return s.contains("wi-fi") || s.contains("wireless") || s.contains("wlan");
    }

    private static boolean isPrivateLan(String ip) {
        return ip.startsWith("192.168.") || ip.startsWith("10.") || ip.matches("^172\\.(1[6-9]|2\\d|3[01])\\..*");
    }

    private static boolean isLikelyVirtualSubnet(String ip) {
        return ip.startsWith("192.168.192.") || ip.startsWith("192.168.245.");
    }
}
