package com.chirptrail.ai;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本地图像分类器：ONNX Runtime + MobileNetV2（ImageNet 预训练，ONNX opset 13）。
 * 负责：图片解码 → 短边缩放至 256 → 中心裁剪 224×224 → 归一化 → 前向推理 → Softmax → TopK。
 * 模型输出 1000 个 ImageNet 类别概率，由业务层通过 species.ai_class_index 映射为校园物种候选。
 */
public final class ImageClassifier {

    public static class Pred {
        public int index;
        public String label;
        public float prob;
    }

    private static final int INPUT_SIZE = 224;
    private static final int RESIZE_SHORT = 256;
    private static final float[] MEAN = {0.485f, 0.456f, 0.406f};
    private static final float[] STD = {0.229f, 0.224f, 0.225f};

    private static OrtEnvironment env;
    private static OrtSession session;
    private static String inputName;
    private static List<String> labels = new ArrayList<>();
    private static volatile boolean available = false;
    private static String loadError = "未初始化";

    private ImageClassifier() {}

    public static synchronized void init(String modelPath, String labelsPath) {
        try {
            Path mp = Path.of(modelPath);
            Path lp = Path.of(labelsPath);
            if (!Files.exists(mp) || !Files.exists(lp)) {
                loadError = "模型文件不存在: " + modelPath;
                return;
            }
            labels = Files.readAllLines(lp, StandardCharsets.UTF_8);
            env = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            opts.setIntraOpNumThreads(Math.max(2, Runtime.getRuntime().availableProcessors() / 2));
            session = env.createSession(mp.toString(), opts);
            inputName = session.getInputNames().iterator().next();
            available = true;
            loadError = "";
        } catch (Throwable e) {
            available = false;
            loadError = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }

    public static boolean available() { return available; }
    public static String loadError() { return loadError; }
    public static String modelName() { return "mobilenetv2-7 (ONNX Runtime)"; }

    /** 读取图片宽高（不解码全部像素失败时返回 null） */
    public static int[] dimension(byte[] bytes) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            return img == null ? null : new int[]{img.getWidth(), img.getHeight()};
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 对图片字节进行分类。
     * @return 置信度降序的前 topK 个类别；图片无法解码时抛出 IllegalArgumentException
     */
    public static List<Pred> classify(byte[] imageBytes, int topK) throws Exception {
        if (!available) throw new IllegalStateException("图像识别模型未就绪：" + loadError);
        BufferedImage src = ImageIO.read(new ByteArrayInputStream(imageBytes));
        if (src == null) throw new IllegalArgumentException("无法解码图片，请上传 JPG / PNG / WEBP 格式图片");
        float[] data = preprocess(src);
        long[] shape = {1, 3, INPUT_SIZE, INPUT_SIZE};
        try (OnnxTensor tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape);
             OrtSession.Result res = session.run(Map.of(inputName, tensor))) {
            float[][] logits = (float[][]) res.get(0).getValue();
            float[] probs = softmax(logits[0]);
            List<Pred> all = new ArrayList<>(probs.length);
            for (int i = 0; i < probs.length; i++) {
                Pred p = new Pred();
                p.index = i;
                p.label = i < labels.size() ? labels.get(i) : ("class_" + i);
                p.prob = probs[i];
                all.add(p);
            }
            all.sort(Comparator.comparingDouble((Pred p) -> p.prob).reversed());
            return new ArrayList<>(all.subList(0, Math.min(topK, all.size())));
        }
    }

    /** 预处理：短边等比缩放到 256，中心裁剪 224，按 ImageNet 均值方差标准化，NCHW 排布 */
    private static float[] preprocess(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        double scale = (double) RESIZE_SHORT / Math.min(w, h);
        int nw = Math.max(RESIZE_SHORT, (int) Math.round(w * scale));
        int nh = Math.max(RESIZE_SHORT, (int) Math.round(h * scale));
        BufferedImage scaled = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();
        int x0 = (nw - INPUT_SIZE) / 2;
        int y0 = (nh - INPUT_SIZE) / 2;
        float[] data = new float[3 * INPUT_SIZE * INPUT_SIZE];
        int[] rgb = new int[INPUT_SIZE * INPUT_SIZE];
        scaled.getRGB(x0, y0, INPUT_SIZE, INPUT_SIZE, rgb, 0, INPUT_SIZE);
        for (int y = 0; y < INPUT_SIZE; y++) {
            for (int x = 0; x < INPUT_SIZE; x++) {
                int c = rgb[y * INPUT_SIZE + x];
                int r = (c >> 16) & 0xFF;
                int gg = (c >> 8) & 0xFF;
                int b = c & 0xFF;
                int idx = y * INPUT_SIZE + x;
                data[idx] = (r / 255f - MEAN[0]) / STD[0];
                data[INPUT_SIZE * INPUT_SIZE + idx] = (gg / 255f - MEAN[1]) / STD[1];
                data[2 * INPUT_SIZE * INPUT_SIZE + idx] = (b / 255f - MEAN[2]) / STD[2];
            }
        }
        return data;
    }

    private static float[] softmax(float[] logits) {
        float max = Float.NEGATIVE_INFINITY;
        for (float v : logits) if (v > max) max = v;
        double sum = 0;
        float[] out = new float[logits.length];
        for (int i = 0; i < logits.length; i++) {
            out[i] = (float) Math.exp(logits[i] - max);
            sum += out[i];
        }
        for (int i = 0; i < out.length; i++) out[i] = (float) (out[i] / sum);
        return out;
    }

    /** 预加载一次模型（避免首个请求等待），返回模型输入输出信息用于监控页展示 */
    public static Map<String, Object> info() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("available", available);
        m.put("error", loadError);
        m.put("input", inputName == null ? "" : inputName);
        m.put("classes", labels.size());
        try {
            if (available) m.put("output", session.getOutputNames().toString());
        } catch (Exception ignored) { }
        return m;
    }
}
