package com.chirptrail.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 虫鸣鸟迹 · 安卓客户端
 * 以系统 WebView 承载移动端 H5（/m/）。首次启动输入电脑端启动器显示的地址（如 192.168.1.100:8080），
 * 之后自动记住；支持 JavaScript、本地存储（登录令牌）、图片选择上传与返回键回退。
 */
public class MainActivity extends Activity {

    private static final int REQ_FILE = 1001;
    private static final String GREEN = "#1F7A5A";
    private static final String TEXT = "#1F2A26";
    private static final String SUB = "#6B7772";

    private SharedPreferences prefs;
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.setStatusBarColor(Color.parseColor(GREEN));
        w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
        prefs = getSharedPreferences("chirptrail", MODE_PRIVATE);
        String server = prefs.getString("server", "");
        if (server.isEmpty()) {
            showSetup(null);
        } else {
            showWeb(server);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams lp(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    /** 地址归一化：允许输入 "192.168.1.100"、"192.168.1.100:8080"、"http://192.168.1.100:8080/m/" 等写法 */
    private String normalize(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.startsWith("http://")) s = s.substring(7);
        else if (s.startsWith("https://")) s = s.substring(8);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        if (s.isEmpty()) return null;
        if (!s.contains(":")) s = s + ":8080";
        if (!s.matches("[A-Za-z0-9.\\-]+:\\d{1,5}")) return null;
        return "http://" + s;
    }

    /** 服务器地址设置页：首次启动或连接失败时显示 */
    private void showSetup(String err) {
        webView = null;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Color.WHITE);
        box.setPadding(dp(28), dp(60), dp(28), dp(24));

        TextView title = new TextView(this);
        title.setText("虫鸣鸟迹");
        title.setTextSize(28);
        title.setTextColor(Color.parseColor(GREEN));
        title.getPaint().setFakeBoldText(true);
        box.addView(title);

        TextView sub = new TextView(this);
        sub.setText("校园生物多样性观测 App");
        sub.setTextSize(15);
        sub.setTextColor(Color.parseColor(SUB));
        box.addView(sub, lp(0, 6, 0, 32));

        TextView hint = new TextView(this);
        hint.setText("请输入电脑端“虫鸣鸟迹启动器”底部显示的地址（手机与电脑需连接同一 Wi-Fi），例如 192.168.1.100:8080。");
        hint.setTextSize(14);
        hint.setTextColor(Color.parseColor("#3C4A44"));
        hint.setLineSpacing(0, 1.35f);
        box.addView(hint, lp(0, 0, 0, 14));

        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("192.168.1.100:8080");
        input.setTextSize(17);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(prefs.getString("server", ""));
        box.addView(input, lp(0, 0, 0, 22));

        Button go = new Button(this);
        go.setText("连接并进入");
        go.setAllCaps(false);
        go.setTextSize(17);
        go.setTextColor(Color.WHITE);
        go.setBackgroundColor(Color.parseColor(GREEN));
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String norm = normalize(input.getText().toString());
                if (norm == null) {
                    Toast.makeText(MainActivity.this, "地址格式不正确，例如 192.168.1.100:8080", Toast.LENGTH_SHORT).show();
                    return;
                }
                prefs.edit().putString("server", norm).apply();
                showWeb(norm);
            }
        });
        box.addView(go, lp(0, 0, 0, 18));

        if (err != null) {
            TextView e = new TextView(this);
            e.setText(err);
            e.setTextColor(Color.parseColor("#C0392B"));
            e.setTextSize(14);
            e.setLineSpacing(0, 1.3f);
            box.addView(e);
        }
        setContentView(box);
    }

    /** 用 WebView 打开移动端 H5（/m/ 为哈希路由单页应用） */
    private void showWeb(final String base) {
        webView = new WebView(this);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadsImagesAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                String scheme = u.getScheme();
                if (scheme != null && scheme.startsWith("http")) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) {
                }
                return true;
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                if (failingUrl != null && failingUrl.startsWith(base)) {
                    showSetup("无法连接到 " + base + "。\n请确认：\n1. 电脑上的“虫鸣鸟迹启动器”已点击“一键启动全部服务”；\n2. 手机与电脑连接在同一个 Wi-Fi；\n3. 电脑防火墙允许 8080 端口访问。");
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("image/*");
                    startActivityForResult(Intent.createChooser(i, "选择照片"), REQ_FILE);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        setContentView(webView);
        webView.loadUrl(base + "/m/");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCallback = null;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
