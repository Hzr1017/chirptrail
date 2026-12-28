package com.chirptrail.lite;

import android.app.ActivityManager;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.Log;
import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 注入到 WebView 的原生桥（window.CtNative）：图像识别、端侧大模型问答、模型状态与管理入口。
 * 所有方法都由 WebView 的 JavaBridge 线程同步调用，返回值统一为 JSON 字符串。
 */
public final class CtNative {
    private static final String TAG = "CtNative";
    public static final String PREF_NAME = "ct_lite";
    public static final String DEFAULT_MODEL_FILE = "Qwen3.5-4B-Q4_K_M.gguf";

    public interface UiListener {
        void onOpenModelManager();
        void onModelStateChanged();
    }

    public interface ProgressListener {
        void onProgress(long copied, long total);
    }

    private static CtNative sInstance;

    private final Context appCtx;
    private final OnnxClassifier onnx = new OnnxClassifier();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object loadLock = new Object();

    private volatile UiListener ui;
    private volatile boolean loading = false;
    private volatile String loadError = null;
    private volatile String modelDesc = null;
    private volatile long loadMs = 0;
    private volatile long modelParams = 0;
    private volatile File loadedFile = null;

    // 设备画像（依据 12GB 内存 / 8 核大核自动适配）
    final long totalRam;
    final int cores;
    final int nCtx;
    final int genThreads;

    public static synchronized CtNative get(Context ctx) {
        if (sInstance == null) sInstance = new CtNative(ctx.getApplicationContext());
        return sInstance;
    }

    private CtNative(Context appCtx) {
        this.appCtx = appCtx;
        ActivityManager am = (ActivityManager) appCtx.getSystemService(Context.ACTIVITY_SERVICE);
        long ram = 4L * 1024 * 1024 * 1024;
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            if (mi.totalMem > 0) ram = mi.totalMem;
        }
        this.totalRam = ram;
        this.cores = Runtime.getRuntime().availableProcessors();
        this.nCtx = ram >= 10L * 1024 * 1024 * 1024 ? 8192 : (ram >= 5L * 1024 * 1024 * 1024 ? 4096 : 2048);
        this.genThreads = cores >= 8 ? 6 : Math.max(2, Math.min(4, cores));
    }

    public void setUiListener(UiListener l) { this.ui = l; }

    public boolean isOnnxReady() { return onnx.isReady(); }

    /** 预热图像识别模型（拷贝 14 MB ONNX 到私有目录并创建会话） */
    public void initOnnxAsync() {
        Thread t = new Thread(() -> {
            try { onnx.init(appCtx); } catch (Throwable t2) { Log.e(TAG, "onnx init failed", t2); }
            notifyState();
        }, "ct-onnx-init");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ 目录与文件

    /** 模型目录：优先外部私有目录（/sdcard/Android/data/<pkg>/files/models），卸载即清理 */
    public File modelsDir() {
        File base = appCtx.getExternalFilesDir(null);
        File dir = new File(base != null ? base : appCtx.getFilesDir(), "models");
        if (!dir.exists()) //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        return dir;
    }

    private List<File> candidateDirs() {
        List<File> ds = new ArrayList<>();
        ds.add(modelsDir());
        ds.add(new File(appCtx.getFilesDir(), "models"));
        return ds;
    }

    public File findModelFile() {
        File best = null;
        for (File dir : candidateDirs()) {
            File[] fs = dir.listFiles();
            if (fs == null) continue;
            for (File f : fs) {
                String n = f.getName().toLowerCase();
                if (!n.endsWith(".gguf") || !f.isFile() || f.length() < 16L * 1024 * 1024) continue;
                if (best == null) { best = f; continue; }
                String bn = best.getName().toLowerCase();
                boolean fPrefer = n.contains("qwen") && n.contains("4b");
                boolean bPrefer = bn.contains("qwen") && bn.contains("4b");
                if (fPrefer && !bPrefer) best = f;
                else if (fPrefer == bPrefer && f.length() > best.length()) best = f;
            }
        }
        return best;
    }

    public boolean isInstalled() { return findModelFile() != null; }

    public boolean isReady() { return loadedFile != null && LlamaBridge.isLoaded(); }

    public boolean isLoading() { return loading; }

    public String getLoadError() { return loadError; }

    public long getLoadMs() { return loadMs; }

    public String getModelDesc() { return modelDesc; }

    public long getModelParams() { return modelParams; }

    public String modelLabel() {
        File f = findModelFile();
        String n = f != null ? f.getName().toLowerCase() : "";
        if (n.contains("4b")) return "Qwen3.5-4B (Q4_K_M)";
        if (n.contains("2b")) return "Qwen3.5-2B (Q4_K_M)";
        if (n.contains("9b")) return "Qwen3.5-9B";
        return "Qwen3.5 (端侧 GGUF)";
    }

    // ------------------------------------------------------------------ 模型加载

    /** 阻塞式确保模型已加载（供 chat 桥调用；加载中会等待同一把锁） */
    public boolean ensureLoaded() {
        if (LlamaBridge.isLoaded()) return true;
        synchronized (loadLock) {
            if (LlamaBridge.isLoaded()) return true;
            File f = findModelFile();
            if (f == null) { loadError = "未安装文本大模型"; return false; }
            loading = true;
            loadError = null;
            notifyState();
            try {
                Log.i(TAG, "loading llama model: " + f.getAbsolutePath() + " nCtx=" + nCtx + " threads=" + genThreads);
                String raw = LlamaBridge.nativeLoad(f.getAbsolutePath(), nCtx, genThreads);
                JSONObject o = new JSONObject(raw);
                if (o.optBoolean("ok")) {
                    loadedFile = f;
                    modelDesc = o.optString("desc", "");
                    loadMs = o.optLong("loadMs", 0);
                    modelParams = o.optLong("nParams", 0);
                    loadError = null;
                    loading = false;
                    notifyState();
                    return true;
                }
                loadError = o.optString("error", "模型加载失败");
            } catch (Throwable t) {
                loadError = "模型加载异常：" + t.getMessage();
                Log.e(TAG, "ensureLoaded failed", t);
            }
            loading = false;
            notifyState();
            return false;
        }
    }

    /** 后台预热：应用启动或导入完成后调用，避免首次对话等待 */
    public void ensureLoadedAsync() {
        if (loading || isReady() || !isInstalled()) return;
        Thread t = new Thread(() -> ensureLoaded(), "ct-model-load");
        t.setDaemon(true);
        t.start();
    }

    private void notifyState() {
        main.post(() -> {
            UiListener l = ui;
            if (l != null) l.onModelStateChanged();
        });
    }

    // ------------------------------------------------------------------ JS 桥：状态

    @JavascriptInterface
    public String modelStatus() {
        try {
            File f = findModelFile();
            JSONObject o = new JSONObject();
            o.put("bridge", true);
            o.put("onnx", onnx.isReady());
            o.put("installed", f != null);
            o.put("ready", isReady());
            o.put("loading", loading);
            o.put("model", modelLabel());
            o.put("file", f != null ? f.getName() : "");
            o.put("fileMb", f != null ? Math.round(f.length() / 1048576.0) : 0);
            o.put("nCtx", nCtx);
            o.put("threads", genThreads);
            o.put("loadMs", loadMs);
            if (loadError != null) o.put("error", loadError);
            return o.toString();
        } catch (Throwable t) {
            return "{\"installed\":false,\"ready\":false,\"bridge\":true,\"error\":\"" + safe(t.getMessage()) + "\"}";
        }
    }

    /** 供“我的 → 端侧模型”入口调用 */
    @JavascriptInterface
    public void openModelManager() {
        main.post(() -> {
            UiListener l = ui;
            if (l != null) l.onOpenModelManager();
        });
    }

    // ------------------------------------------------------------------ JS 桥：图像识别

    @JavascriptInterface
    public String classify(String dataUrl) {
        try {
            if (!onnx.isReady()) onnx.init(appCtx);
            if (!onnx.isReady()) return "{\"ok\":false,\"error\":\"onnx-init-failed\"}";
            return onnx.classify(dataUrl);
        } catch (Throwable t) {
            Log.e(TAG, "classify failed", t);
            return "{\"ok\":false,\"error\":\"" + safe(String.valueOf(t)) + "\"}";
        }
    }

    // ------------------------------------------------------------------ JS 桥：大模型对话

    @JavascriptInterface
    public String chat(String messagesJson, int maxTokens) {
        JSONObject out = new JSONObject();
        try {
            if (!isInstalled()) {
                out.put("ok", false);
                out.put("error", "no-model");
                out.put("installed", false);
                return out.toString();
            }
            if (!ensureLoaded()) {
                out.put("ok", false);
                out.put("error", loadError != null ? loadError : "load-failed");
                out.put("installed", true);
                return out.toString();
            }

            JSONArray arr = new JSONArray(messagesJson == null ? "[]" : messagesJson);
            List<String> roles = new ArrayList<>();
            List<String> contents = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.optJSONObject(i);
                if (m == null) continue;
                String role = m.optString("role", "user");
                if (!"system".equals(role) && !"assistant".equals(role)) role = "user";
                String c = m.optString("content", "");
                if (c == null || c.trim().isEmpty()) continue;
                if (c.length() > 3200) c = c.substring(0, 3200);
                roles.add(role);
                contents.add(c);
            }
            if (roles.isEmpty()) {
                out.put("ok", false);
                out.put("error", "empty-messages");
                return out.toString();
            }
            // 只保留 1 条 system + 最近 8 条，防止超出上下文
            if (roles.size() > 9) {
                List<String> nr = new ArrayList<>();
                List<String> nc = new ArrayList<>();
                int start = 0;
                if ("system".equals(roles.get(0))) { nr.add(roles.get(0)); nc.add(contents.get(0)); start = 1; }
                int keep = 8 - (nr.size());
                int from = Math.max(start, roles.size() - keep);
                for (int i = from; i < roles.size(); i++) { nr.add(roles.get(i)); nc.add(contents.get(i)); }
                roles = nr; contents = nc;
            }

            int mt = maxTokens <= 0 ? 320 : Math.min(maxTokens, 768);
            long t0 = System.currentTimeMillis();
            String raw = LlamaBridge.nativeGenerate(
                    roles.toArray(new String[0]), contents.toArray(new String[0]), mt, 0.65f);
            JSONObject r = new JSONObject(raw);
            if (r.optBoolean("ok")) {
                String reply = r.optString("reply", "");
                if (reply.trim().isEmpty()) {
                    // 极少数情况下模型只输出了思考块：同样视为失败，让 H5 走规则兜底
                    out.put("ok", false);
                    out.put("error", "empty-reply");
                    return out.toString();
                }
                r.put("model", modelLabel());
                r.put("costMs", System.currentTimeMillis() - t0);
                return r.toString();
            }
            r.put("error", r.optString("error", "generate-failed"));
            return r.toString();
        } catch (Throwable t) {
            Log.e(TAG, "chat failed", t);
            try {
                out.put("ok", false);
                out.put("error", String.valueOf(t.getMessage()));
                return out.toString();
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":\"chat-failed\"}";
            }
        }
    }

    // ------------------------------------------------------------------ 模型导入

    public static String queryDisplayName(ContentResolver cr, Uri uri) {
        String name = null;
        try (Cursor c = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) name = c.getString(i);
            }
        } catch (Exception ignore) {}
        if (name == null || name.trim().isEmpty()) {
            String p = uri.getLastPathSegment();
            name = p != null ? p.substring(p.lastIndexOf('/') + 1) : DEFAULT_MODEL_FILE;
        }
        return name;
    }

    public static long querySize(ContentResolver cr, Uri uri) {
        try (Cursor c = cr.query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.SIZE);
                if (i >= 0 && !c.isNull(i)) return c.getLong(i);
            }
        } catch (Exception ignore) {}
        return -1;
    }

    /**
     * 把用户选中的 GGUF 文件流式拷贝到模型目录（先写 import.tmp，完成后原子改名），
     * 结束后刷新状态并在后台预加载。返回导入后的文件。
     */
    public File importModel(Uri uri, String displayName, ProgressListener pl) throws Exception {
        ContentResolver cr = appCtx.getContentResolver();
        long total = querySize(cr, uri);
        String name = displayName == null ? DEFAULT_MODEL_FILE : displayName.trim();
        if (!name.toLowerCase().endsWith(".gguf")) name = name + ".gguf";
        name = name.replace('/', '_').replace('\\', '_');

        File dir = modelsDir();
        long usable = dir.getUsableSpace();
        if (total > 0 && usable < total + 256L * 1024 * 1024) {
            throw new IllegalStateException("存储空间不足：需要约 " + (total / 1048576 + 256) + " MB，可用 " + (usable / 1048576) + " MB");
        }

        File tmp = new File(dir, "import.tmp");
        if (tmp.exists()) //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        File dst = new File(dir, name);

        byte[] buf = new byte[4 << 20];
        long copied = 0, lastReport = 0;
        try (InputStream in = cr.openInputStream(uri); OutputStream out = new FileOutputStream(tmp)) {
            if (in == null) throw new IllegalStateException("无法读取所选文件");
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                copied += n;
                long now = System.currentTimeMillis();
                if (pl != null && (now - lastReport > 200 || (total > 0 && copied >= total))) {
                    lastReport = now;
                    pl.onProgress(copied, total);
                }
            }
            out.flush();
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw e;
        }
        if (copied < 16L * 1024 * 1024) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new IllegalStateException("所选文件不是有效的 GGUF 模型（仅 " + (copied / 1048576) + " MB）");
        }
        // 清理旧模型文件，再原子改名
        for (File old : dir.listFiles()) {
            String n = old.getName().toLowerCase();
            if (old.isFile() && n.endsWith(".gguf") && !old.getName().equals(name)) {
                //noinspection ResultOfMethodCallIgnored
                old.delete();
            }
        }
        if (dst.exists()) //noinspection ResultOfMethodCallIgnored
            dst.delete();
        if (!tmp.renameTo(dst)) throw new IllegalStateException("写入模型文件失败");
        notifyState();
        ensureLoadedAsync();
        return dst;
    }

    private static String safe(String s) {
        return s == null ? "" : s.replace("\\", "/").replace("\"", "'").replace("\n", " ");
    }
}
