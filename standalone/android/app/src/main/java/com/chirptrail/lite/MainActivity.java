package com.chirptrail.lite;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.ConsoleMessage;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 虫鸣鸟迹 · 安卓单机版主界面：
 *  - 用 WebView 承载同源离线 H5（https://appassets.androidplatform.net/assets/www/index.html），
 *    所有资源（www / seed / uploads）通过 shouldInterceptRequest 从 APK assets 直读，零网络依赖；
 *  - 注入 window.CtNative：ONNX MobileNetV2 识物 + llama.cpp 端侧大模型；
 *  - 原生模型管理面板：导入 GGUF、预加载、查看设备适配参数。
 */
public class MainActivity extends Activity {
    private static final String TAG = "ChirpTrail";
    private static final String HOST = "appassets.androidplatform.net";
    private static final String START_URL = "https://" + HOST + "/assets/www/index.html";
    private static final int REQ_FILE = 1001;
    private static final int REQ_IMPORT = 1002;

    private FrameLayout root;
    private WebView webView;
    private CtNative ct;
    private ModelPanel panel;
    private SharedPreferences prefs;
    private ValueCallback<Uri[]> filePathCallback;

    private boolean importing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.setStatusBarColor(Color.parseColor("#1F7A5A"));

        ct = CtNative.get(this);
        prefs = getSharedPreferences(CtNative.PREF_NAME, MODE_PRIVATE);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.WHITE);

        webView = new WebView(this);
        configureWebView();
        root.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        panel = new ModelPanel(this, ct, new ModelPanel.Listener() {
            @Override public void onPickModel() { startPickModel(); }
            @Override public void onPreload() {
                panel.setProgress(-1, null);
                ct.ensureLoadedAsync();
                panel.refresh();
            }
            @Override public void onCloseClicked(boolean installed) { panel.hide(); }
        });
        root.addView(panel.getView(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);

        ct.setUiListener(new CtNative.UiListener() {
            @Override public void onOpenModelManager() { panel.show(); }
            @Override public void onModelStateChanged() { runOnUiThread(this::onModelState); }
            private void onModelState() {
                if (ct.isReady() && !ct.isLoading()) {
                    panel.setProgress(-1, null);
                    notifyWebModelChanged();
                }
                if (panel.isShowing()) panel.refresh();
            }
        });

        ct.initOnnxAsync();
        ct.ensureLoadedAsync();
        webView.loadUrl(START_URL);

        // 首次启动且未安装大模型：主动弹出模型面板，告知如何导入
        if (!ct.isInstalled() && !prefs.getBoolean("model_prompted", false)) {
            prefs.edit().putBoolean("model_prompted", true).apply();
            root.postDelayed(() -> { if (!isFinishing() && !ct.isInstalled()) panel.show(); }, 900);
        }
    }

    // ------------------------------------------------------------------ WebView 配置

    @SuppressWarnings("deprecation")
    private void configureWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);                      // 固定字号，避免系统字体缩放破坏版式
        s.setDefaultTextEncodingName("utf-8");
        s.setLoadWithOverviewMode(false);
        s.setUseWideViewPort(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Build.VERSION.SDK_INT < 33) {
            s.setForceDark(WebSettings.FORCE_DARK_OFF);   // H5 为浅色设计，禁止系统强制深色
        }

        webView.setBackgroundColor(Color.WHITE);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        WebView.setWebContentsDebuggingEnabled(true);

        webView.addJavascriptInterface(ct, "CtNative");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return intercept(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (HOST.equals(u.getHost())) return false;
                // 单机版不发起外部跳转
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                Log.i(TAG, "page finished: " + url);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, android.webkit.WebResourceError error) {
                Log.w(TAG, "web error: " + request.getUrl() + " -> " + error.getDescription());
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                    filePathCallback = null;
                }
                filePathCallback = callback;
                try {
                    String[] accept = params != null ? params.getAcceptTypes() : null;
                    boolean imageOnly = false;
                    if (accept != null) {
                        for (String a : accept) {
                            if (a != null && a.toLowerCase(Locale.US).contains("image/")) { imageOnly = true; break; }
                        }
                    }
                    Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                    pick.addCategory(Intent.CATEGORY_OPENABLE);
                    pick.setType(imageOnly ? "image/*" : "*/*");
                    pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(Intent.createChooser(pick, "选择图片"), REQ_FILE);
                    return true;
                } catch (Exception e) {
                    filePathCallback = null;
                    callback.onReceiveValue(null);
                    toast("无法打开文件选择器");
                    return false;
                }
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage cm) {
                Log.d(TAG, "[h5] " + cm.message() + " @" + cm.sourceId() + ":" + cm.lineNumber());
                return true;
            }
        });
    }

    // ------------------------------------------------------------------ 离线资源拦截（assets 直读）

    private WebResourceResponse intercept(Uri uri) {
        if (uri == null || !HOST.equals(uri.getHost())) return null;
        String path = uri.getPath();
        if (path == null || path.isEmpty()) path = "/";
        String asset;
        if (path.startsWith("/assets/")) {
            asset = path.substring(1);                                    // assets/www/...
        } else if (path.startsWith("/seed/")) {
            asset = path.substring(1);                                    // assets/seed/...
        } else if (path.startsWith("/uploads/")) {
            asset = "seed/uploads/" + path.substring("/uploads/".length());
        } else if (path.equals("/")) {
            asset = "www/index.html";
        } else {
            return notFound();
        }
        if (asset.contains("..")) return notFound();
        try {
            InputStream is = getAssets().open(asset);
            String mime = mimeOf(asset);
            boolean text = mime.startsWith("text/") || mime.contains("json") || mime.contains("javascript")
                    || mime.contains("svg") || mime.contains("xml");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                return new WebResourceResponse(mime, text ? "utf-8" : null, 200, "OK", null, is);
            }
            return new WebResourceResponse(mime, text ? "utf-8" : null, is);
        } catch (IOException e) {
            Log.w(TAG, "asset not found: " + asset);
            return notFound();
        }
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("application/json", "utf-8", 404, "Not Found", null,
                new ByteArrayInputStream("{\"code\":404,\"msg\":\"not found\"}".getBytes(StandardCharsets.UTF_8)));
    }

    private static String mimeOf(String path) {
        String p = path.toLowerCase(Locale.US);
        int q = p.indexOf('?');
        if (q >= 0) p = p.substring(0, q);
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html";
        if (p.endsWith(".js") || p.endsWith(".mjs")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".gif")) return "image/gif";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".ico")) return "image/x-icon";
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".woff")) return "font/woff";
        if (p.endsWith(".ttf")) return "font/ttf";
        if (p.endsWith(".txt")) return "text/plain";
        if (p.endsWith(".wasm")) return "application/wasm";
        if (p.endsWith(".onnx")) return "application/octet-stream";
        if (p.endsWith(".map")) return "application/json";
        return "application/octet-stream";
    }

    // ------------------------------------------------------------------ 模型导入 / 文件选择

    private void startPickModel() {
        if (importing) { toast("正在导入中，请稍候…"); return; }
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(Intent.createChooser(i, "选择 GGUF 模型文件（Qwen3.5-4B-Q4_K_M.gguf）"), REQ_IMPORT);
        } catch (Exception e) {
            panel.setError("没有可用的文件选择器，请先在系统中安装「文件」应用");
        }
    }

    private void runImport(final Uri uri, final String name, final long size) {
        importing = true;
        panel.show();
        panel.setProgress(0, "准备导入 " + name + " …");
        new Thread(() -> {
            try {
                File dst = ct.importModel(uri, name, (copied, total) -> {
                    final int pm;
                    final String txt;
                    if (total > 0) {
                        pm = (int) Math.min(1000, copied * 1000L / total);
                        txt = String.format(Locale.US, "正在导入… %d%%（%.0f / %.0f MB）", pm / 10, copied / 1048576.0, total / 1048576.0);
                    } else {
                        pm = 0;
                        txt = String.format(Locale.US, "正在导入… %.0f MB", copied / 1048576.0);
                    }
                    runOnUiThread(() -> panel.setProgress(pm, txt));
                });
                runOnUiThread(() -> {
                    importing = false;
                    panel.setProgress(1000, "导入完成：" + dst.getName() + "（" + (dst.length() / 1048576) + " MB），正在加载大模型…");
                    panel.refresh();
                });
            } catch (final Throwable t) {
                Log.e(TAG, "import failed", t);
                runOnUiThread(() -> {
                    importing = false;
                    panel.setError("导入失败：" + t.getMessage());
                });
            }
        }, "ct-model-import").start();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null) {
                if (data.getData() != null) {
                    result = new Uri[]{data.getData()};
                } else if (data.getClipData() != null && data.getClipData().getItemCount() > 0) {
                    result = new Uri[]{data.getClipData().getItemAt(0).getUri()};
                }
            }
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(result);
                filePathCallback = null;
            }
            return;
        }
        if (requestCode == REQ_IMPORT) {
            if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
            Uri uri = data.getData();
            String name = CtNative.queryDisplayName(getContentResolver(), uri);
            long size = CtNative.querySize(getContentResolver(), uri);
            if (!name.toLowerCase(Locale.US).endsWith(".gguf")) {
                panel.show();
                panel.setError("请选择以 .gguf 结尾的模型文件（当前选择：" + name + "）");
                toast("请选择 .gguf 模型文件");
                return;
            }
            if (size > 0 && size < 16L * 1024 * 1024) {
                panel.show();
                panel.setError("所选文件过小（" + (size / 1048576) + " MB），不是有效的 GGUF 模型");
                return;
            }
            runImport(uri, name, size);
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    // ------------------------------------------------------------------ 其他

    private void notifyWebModelChanged() {
        if (webView != null) {
            webView.evaluateJavascript("(function(){try{window.dispatchEvent(new Event('ct-model-changed'))}catch(e){}})()", null);
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override
    public void onBackPressed() {
        if (panel != null && panel.isShowing()) { panel.hide(); return; }
        if (webView != null && webView.canGoBack()) { webView.goBack(); return; }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        if (webView != null) webView.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    protected void onDestroy() {
        if (ct != null) ct.setUiListener(null);
        if (webView != null) {
            root.removeView(webView);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
