package com.chirptrail.lite;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

/**
 * 原生「端侧 AI 模型」管理面板（不依赖 AndroidX，纯代码构建）。
 * 首次启动若未安装大模型会自动弹出；之后可从「我的 → 端侧模型」再次打开。
 */
final class ModelPanel {
    interface Listener {
        void onPickModel();
        void onPreload();
        void onCloseClicked(boolean installed);
    }

    private static final int ACCENT = Color.parseColor("#1F7A5A");
    private static final int ACCENT_SOFT = Color.parseColor("#EAF5EF");
    private static final int INK = Color.parseColor("#17241F");
    private static final int INK2 = Color.parseColor("#4B5F57");
    private static final int INK3 = Color.parseColor("#8A9B93");
    private static final int LINE = Color.parseColor("#E3ECE7");
    private static final int WARN = Color.parseColor("#C07A12");

    private final Context ctx;
    private final CtNative ct;
    private final Listener listener;
    private final FrameLayout view;

    private TextView tvDevice, tvOnnx, tvLlm, tvFile, tvCtx, tvProgress;
    private ProgressBar progress;
    private TextView btnImport, btnPreload, btnClose, btnDismiss;

    ModelPanel(Context ctx, CtNative ct, Listener listener) {
        this.ctx = ctx;
        this.ct = ct;
        this.listener = listener;
        this.view = build();
        view.setVisibility(View.GONE);
    }

    View getView() { return view; }

    boolean isShowing() { return view.getVisibility() == View.VISIBLE; }

    void show() {
        refresh();
        view.setVisibility(View.VISIBLE);
    }

    void hide() { view.setVisibility(View.GONE); }

    private int dp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics())); }

    private GradientDrawable round(int color, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) g.setStroke(dp(strokeDp), strokeColor);
        return g;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(dp(2), 1f);
        return t;
    }

    private LinearLayout row(String label) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, dp(9), 0, dp(9));
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = text(label, 12.5f, INK3, false);
        l.setLayoutParams(new LinearLayout.LayoutParams(dp(78), LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView v = text("—", 12.5f, INK, true);
        v.setGravity(Gravity.END);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(l);
        r.addView(v);
        View line = new View(ctx);
        line.setBackgroundColor(LINE);
        return r;
    }

    private FrameLayout build() {
        FrameLayout root = new FrameLayout(ctx);
        root.setBackgroundColor(Color.parseColor("#B3000000"));
        root.setClickable(true);

        ScrollView sv = new ScrollView(ctx);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        FrameLayout.LayoutParams svlp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        root.addView(sv, svlp);

        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);
        wrap.setPadding(dp(18), dp(24), dp(18), dp(24));
        sv.addView(wrap, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        // ---------- 卡片
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(Color.WHITE, 22, 0, 0));
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.setClickable(true);            // 吃掉点击，避免点到卡片关闭面板
        card.setElevation(dp(8));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wrap.addView(card, cardLp);

        // 标题行
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("端侧 AI 模型", 19.5f, INK, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = text("✕", 17f, INK3, false);
        close.setPadding(dp(10), dp(4), dp(2), dp(4));
        close.setOnClickListener(v -> listener.onCloseClicked(ct.isInstalled()));
        head.addView(title);
        head.addView(close);
        card.addView(head);

        TextView sub = text("单机版无需电脑后端：识物、问答与文本生成全部在本机完成，数据只保存在这台手机上。", 12.5f, INK2, false);
        sub.setPadding(0, dp(6), 0, dp(10));
        card.addView(sub);

        // 信息行
        card.addView(divider());
        tvDevice = addRow(card, "设备内存");
        tvOnnx = addRow(card, "图像识别");
        tvLlm = addRow(card, "文本大模型");
        tvFile = addRow(card, "模型文件");
        tvCtx = addRow(card, "推理配置");
        card.addView(divider());

        // 进度
        progress = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(8));
        plp.topMargin = dp(10);
        card.addView(progress, plp);

        tvProgress = text("", 12f, ACCENT, false);
        tvProgress.setPadding(0, dp(6), 0, 0);
        tvProgress.setVisibility(View.GONE);
        card.addView(tvProgress);

        // 说明
        TextView tip = text("安装：把电脑上的 Qwen3.5-4B-Q4_K_M.gguf（约 2.6 GB）通过数据线或网盘拷到手机，再点「导入 GGUF 模型」。导入后即可离线问答、润色与科普；未安装时仍可用规则识物与规则问答。", 12f, INK3, false);
        tip.setPadding(0, dp(10), 0, dp(12));
        tip.setLineSpacing(dp(3), 1f);
        card.addView(tip);

        // 按钮
        btnImport = makeButton("导入 GGUF 模型", true, false);
        btnImport.setOnClickListener(v -> listener.onPickModel());
        LinearLayout.LayoutParams full = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46));
        card.addView(btnImport, full);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(10);
        btnPreload = makeButton("预加载模型", false, false);
        btnClose = makeButton("关闭", false, false);
        btnPreload.setOnClickListener(v -> listener.onPreload());
        btnClose.setOnClickListener(v -> listener.onCloseClicked(ct.isInstalled()));
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, dp(44), 1f);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        half2.leftMargin = dp(10);
        row.addView(btnPreload, half);
        row.addView(btnClose, half2);
        card.addView(row, rlp);

        btnDismiss = text("先不安装，以离线规则模式体验", 12.5f, INK3, false);
        btnDismiss.setGravity(Gravity.CENTER);
        btnDismiss.setPadding(0, dp(14), 0, dp(2));
        btnDismiss.setOnClickListener(v -> listener.onCloseClicked(ct.isInstalled()));
        card.addView(btnDismiss);

        return root;
    }

    private View divider() {
        View v = new View(ctx);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.7f))));
        return v;
    }

    private TextView addRow(LinearLayout parent, String label) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, dp(8), 0, dp(8));
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = text(label, 12.5f, INK3, false);
        l.setLayoutParams(new LinearLayout.LayoutParams(dp(78), LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView v = text("—", 12.5f, INK, true);
        v.setGravity(Gravity.END);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(l);
        r.addView(v);
        parent.addView(r);
        return v;
    }

    private TextView makeButton(String label, boolean primary, boolean disabled) {
        TextView b = text(label, 14.5f, primary ? Color.WHITE : INK, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(primary ? round(ACCENT, 23, 0, 0) : round(Color.WHITE, 22, LINE, 1f));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(null);
        if (disabled) {
            b.setAlpha(0.45f);
            b.setClickable(false);
        }
        return b;
    }

    private static String fmtSize(long bytes) {
        if (bytes <= 0) return "0 MB";
        double mb = bytes / 1048576.0;
        if (mb >= 1024) return String.format(Locale.US, "%.2f GB", mb / 1024.0);
        return String.format(Locale.US, "%.0f MB", mb);
    }

    /** 根据 CtNative 当前状态刷新面板（加载/导入进度由外部通过 setProgress 设置） */
    void refresh() {
        double ramGb = ct.totalRam / 1073741824.0;
        tvDevice.setText(String.format(Locale.US, "%.1f GB · %d 核", ramGb, ct.cores));

        tvOnnx.setText(ct.isOnnxReady() ? "MobileNetV2 · 已就绪（内置）" : "MobileNetV2 · 初始化中…");
        tvOnnx.setTextColor(ct.isOnnxReady() ? INK : WARN);

        File f = ct.findModelFile();
        if (f == null) {
            tvLlm.setText("未安装 · 规则模式");
            tvLlm.setTextColor(WARN);
            tvFile.setText("—");
        } else if (ct.isReady()) {
            long ms = ct.getLoadMs();
            tvLlm.setText(ms > 0 ? "已就绪 · 加载耗时 " + (ms / 1000.0) + " s" : "已就绪");
            tvLlm.setTextColor(ACCENT);
            tvFile.setText(f.getName() + " · " + fmtSize(f.length()));
        } else if (ct.isLoading()) {
            tvLlm.setText("加载中…（首次加载约 5~20 秒）");
            tvLlm.setTextColor(WARN);
            tvFile.setText(f.getName() + " · " + fmtSize(f.length()));
        } else if (ct.getLoadError() != null) {
            tvLlm.setText("加载失败：" + ct.getLoadError());
            tvLlm.setTextColor(Color.parseColor("#C0392B"));
            tvFile.setText(f.getName() + " · " + fmtSize(f.length()));
        } else {
            tvLlm.setText("已安装 · 待加载");
            tvLlm.setTextColor(WARN);
            tvFile.setText(f.getName() + " · " + fmtSize(f.length()));
        }

        tvCtx.setText("上下文 " + ct.nCtx + " · 线程 " + ct.genThreads);

        boolean installed = f != null;
        btnImport.setText(installed ? "更换 GGUF 模型文件" : "导入 GGUF 模型");
        btnPreload.setAlpha(installed && !ct.isReady() && !ct.isLoading() ? 1f : 0.45f);
        btnPreload.setClickable(installed && !ct.isReady() && !ct.isLoading());
        btnClose.setText(installed ? "关闭" : "先体验离线模式");
        btnDismiss.setVisibility(installed ? View.GONE : View.VISIBLE);
    }

    void setProgress(int permille, String text) {
        if (permille < 0) {
            progress.setVisibility(View.GONE);
            tvProgress.setVisibility(View.GONE);
            return;
        }
        progress.setVisibility(View.VISIBLE);
        progress.setProgress(Math.max(0, Math.min(1000, permille)));
        tvProgress.setVisibility(View.VISIBLE);
        tvProgress.setText(text);
        tvProgress.setTextColor(ACCENT);
    }

    void setError(String text) {
        progress.setVisibility(View.GONE);
        tvProgress.setVisibility(View.VISIBLE);
        tvProgress.setText(text);
        tvProgress.setTextColor(Color.parseColor("#C0392B"));
    }
}
