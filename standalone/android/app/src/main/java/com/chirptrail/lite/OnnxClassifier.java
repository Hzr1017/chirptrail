package com.chirptrail.lite;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * 端侧图像分类：ONNX Runtime Mobile + MobileNetV2（ImageNet 1000 类）。
 * 预处理与离线验证脚本一致：缩放到 256×256 → 中心裁剪 224×224 → /255 → ImageNet 均值方差归一化 → NCHW。
 * 输出 Top-5（index/prob/label），由 H5 适配器按物种表的 aiClassIndex 映射为校园物种候选。
 */
final class OnnxClassifier {
    private static final int SIZE = 224;
    private static final int RESIZED = 256;
    private static final int CROP = (RESIZED - SIZE) / 2;
    private static final float[] MEAN = {0.485f, 0.456f, 0.406f};
    private static final float[] STD = {0.229f, 0.224f, 0.225f};
    private static final String ASSET_MODEL = "models/mobilenetv2.onnx";
    private static final String ASSET_LABELS = "models/imagenet_classes.txt";

    private OrtEnvironment env;
    private OrtSession session;
    private String[] labels = new String[0];
    private boolean ready = false;
    private String initError = null;

    synchronized void init(Context ctx) {
        if (ready || session != null) return;
        try {
            env = OrtEnvironment.getEnvironment();

            // 首次运行把模型从 assets 拷贝到私有目录（14 MB）
            File dir = new File(ctx.getFilesDir(), "onnx");
            if (!dir.exists()) dir.mkdirs();
            File modelFile = new File(dir, "mobilenetv2.onnx");
            if (!modelFile.exists() || modelFile.length() < 1024 * 1024) {
                copyAsset(ctx, ASSET_MODEL, modelFile);
            }

            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setIntraOpNumThreads(Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors())));
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            session = env.createSession(modelFile.getAbsolutePath(), opts);

            // ImageNet 标签（仅用于展示 topImageNet，不参与物种映射）
            try (InputStream is = ctx.getAssets().open(ASSET_LABELS);
                 BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                java.util.List<String> ls = new java.util.ArrayList<>();
                String line;
                while ((line = br.readLine()) != null) {
                    if (!line.trim().isEmpty()) ls.add(line.trim());
                }
                labels = ls.toArray(new String[0]);
            } catch (Exception ignore) { /* 标签缺失不影响识别 */ }

            ready = true;
        } catch (Throwable t) {
            initError = String.valueOf(t);
            ready = false;
        }
    }

    private static void copyAsset(Context ctx, String asset, File dst) throws Exception {
        File tmp = new File(dst.getParentFile(), dst.getName() + ".tmp");
        try (InputStream in = ctx.getAssets().open(asset); FileOutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        }
        if (dst.exists()) dst.delete();
        if (!tmp.renameTo(dst)) throw new IllegalStateException("无法写入 " + dst.getName());
    }

    synchronized boolean isReady() { return ready; }

    synchronized String statusJson() {
        return "{\"ready\":" + ready + ",\"model\":\"MobileNetV2 (ONNX Runtime Mobile)\"" +
                (initError == null ? "" : ",\"error\":\"" + initError.replace("\"", "'") + "\"") + "}";
    }

    synchronized String classify(String dataUrl) {
        long t0 = System.currentTimeMillis();
        if (!ready) {
            return "{\"ok\":false,\"error\":\"onnx-not-ready\"}";
        }
        Bitmap src = null;
        Bitmap scaled = null;
        try {
            byte[] bytes = decodeDataUrl(dataUrl);
            if (bytes == null || bytes.length == 0) return "{\"ok\":false,\"error\":\"bad-image\"}";

            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            src = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
            if (src == null) return "{\"ok\":false,\"error\":\"decode-failed\"}";

            scaled = Bitmap.createScaledBitmap(src, RESIZED, RESIZED, true);
            int[] px = new int[RESIZED * RESIZED];
            scaled.getPixels(px, 0, RESIZED, 0, 0, RESIZED, RESIZED);

            final int plane = SIZE * SIZE;
            float[] data = new float[3 * plane];
            for (int y = 0; y < SIZE; y++) {
                final int row = (y + CROP) * RESIZED + CROP;
                for (int x = 0; x < SIZE; x++) {
                    int c = px[row + x];
                    int p = y * SIZE + x;
                    data[p]             = (((c >> 16) & 0xFF) / 255f - MEAN[0]) / STD[0];
                    data[plane + p]     = (((c >> 8) & 0xFF) / 255f - MEAN[1]) / STD[1];
                    data[2 * plane + p] = ((c & 0xFF) / 255f - MEAN[2]) / STD[2];
                }
            }

            long[] shape = {1, 3, SIZE, SIZE};
            Map<String, OnnxTensor> inputs = new HashMap<>();
            OnnxTensor input = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape);
            inputs.put("input", input);
            float[] logits;
            try (OrtSession.Result result = session.run(inputs)) {
                Object v = result.get(0).getValue();
                if (v instanceof float[][]) {
                    logits = ((float[][]) v)[0];
                } else if (v instanceof float[]) {
                    logits = (float[]) v;
                } else {
                    return "{\"ok\":false,\"error\":\"unexpected-output\"}";
                }
            } finally {
                input.close();
            }

            // softmax + Top-5
            float max = -Float.MAX_VALUE;
            for (float v : logits) if (v > max) max = v;
            double sum = 0;
            for (float v : logits) sum += Math.exp(v - max);
            final int K = 5;
            int[] topIdx = new int[K];
            float[] topProb = new float[K];
            boolean[] used = new boolean[K];
            for (int k = 0; k < K; k++) {
                float best = -Float.MAX_VALUE;
                int bi = -1;
                for (int i = 0; i < logits.length; i++) {
                    boolean skip = false;
                    for (int j = 0; j < k; j++) if (topIdx[j] == i) { skip = true; break; }
                    if (!skip && logits[i] > best) { best = logits[i]; bi = i; }
                }
                if (bi < 0) break;
                topIdx[k] = bi;
                topProb[k] = (float) (Math.exp(best - max) / sum);
            }

            JSONArray arr = new JSONArray();
            for (int k = 0; k < K; k++) {
                if (topIdx[k] < 0) continue;
                JSONObject it = new JSONObject();
                it.put("index", topIdx[k]);
                it.put("prob", Math.round(topProb[k] * 100000f) / 100000f);
                it.put("label", topIdx[k] < labels.length ? labels[topIdx[k]] : ("class_" + topIdx[k]));
                arr.put(it);
            }
            JSONObject out = new JSONObject();
            out.put("ok", true);
            out.put("top", arr);
            out.put("model", "MobileNetV2 (ONNX Runtime Mobile)");
            out.put("costMs", System.currentTimeMillis() - t0);
            return out.toString();
        } catch (Throwable t) {
            try {
                JSONObject err = new JSONObject();
                err.put("ok", false);
                err.put("error", String.valueOf(t));
                return err.toString();
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":\"classify-failed\"}";
            }
        } finally {
            if (scaled != null && scaled != src) scaled.recycle();
            if (src != null) src.recycle();
        }
    }

    private static byte[] decodeDataUrl(String dataUrl) {
        if (dataUrl == null) return null;
        String s = dataUrl.trim();
        int comma = s.indexOf(',');
        if (s.startsWith("data:") && comma > 0) {
            String meta = s.substring(5, comma);
            String payload = s.substring(comma + 1);
            if (meta.contains("base64")) return Base64.decode(payload, Base64.DEFAULT);
            return null;
        }
        // 没有 data: 前缀时按纯 base64 处理
        return Base64.decode(s, Base64.DEFAULT);
    }
}
