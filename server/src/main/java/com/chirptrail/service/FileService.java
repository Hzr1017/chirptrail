package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.StrUtil;
import com.chirptrail.config.AppConfig;
import com.chirptrail.dao.ImageDao;

import javax.imageio.ImageIO;
import javax.servlet.http.Part;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 文件服务：图片上传校验（大小、扩展名、文件头魔数、可解码性）、UUID 重命名、按日期分目录存储、路径穿越防护。
 * 数据库只保存相对路径（uploads/yyyy/MM/dd/xxx.jpg），不保存磁盘绝对路径，便于迁移。
 */
public final class FileService {
    private FileService() {}

    public static Path uploadRoot() {
        Path root = Path.of(AppConfig.get("app.upload-dir", "E:/chirptrail-data")).toAbsolutePath().normalize();
        try { Files.createDirectories(root.resolve("uploads")); } catch (IOException ignored) { }
        return root;
    }

    /** 读取文件头判断真实图片类型，不信任前端扩展名 */
    public static String detectExt(byte[] b) {
        if (b == null || b.length < 12) return null;
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "jpg";
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "png";
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "webp";
        if (b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') return "gif";
        return null;
    }

    public static Map<String, Object> upload(Part part, long userId) {
        int maxMb = DictService.paramInt("upload_max_mb", AppConfig.getInt("upload.max-mb", 5));
        if (part.getSize() > maxMb * 1024L * 1024L) throw new BizException(413, "图片不能超过 " + maxMb + " MB");
        byte[] bytes;
        try {
            bytes = part.getInputStream().readAllBytes();
        } catch (IOException e) {
            throw new BizException(400, "文件读取失败");
        }
        if (bytes.length == 0) throw new BizException(400, "请选择要上传的图片");
        String ext = detectExt(bytes);
        if (ext == null) throw new BizException(400, "文件类型不合法，仅支持 JPG / PNG / WEBP 图片");
        if (!"jpg".equals(ext) && !"png".equals(ext) && !"webp".equals(ext)) throw new BizException(400, "仅支持 JPG / PNG / WEBP 图片");
        BufferedImage img;
        try {
            img = ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (Exception e) {
            img = null;
        }
        if (img == null) throw new BizException(400, "图片已损坏或格式不受支持");
        if (img.getWidth() < 60 || img.getHeight() < 60) throw new BizException(400, "图片尺寸过小（至少 60×60 像素）");

        String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));
        String name = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        String relative = "uploads/" + datePath + "/" + name;
        Path root = uploadRoot();
        Path target = root.resolve(relative).normalize();
        if (!target.startsWith(root)) throw new BizException(400, "非法的文件路径");
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new BizException(500, "文件保存失败，请稍后重试");
        }
        int sizeKb = (int) Math.max(1, bytes.length / 1024);
        String md5 = StrUtil.md5(bytes);
        long imageId = ImageDao.insert(userId, relative, StrUtil.trimTo(part.getSubmittedFileName(), 100), sizeKb, img.getWidth(), img.getHeight(), md5);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("imageId", imageId);
        out.put("path", relative);
        out.put("url", "/api/file/view?path=" + relative);
        out.put("sizeKb", sizeKb);
        out.put("width", img.getWidth());
        out.put("height", img.getHeight());
        out.put("md5", md5);
        return out;
    }

    /** 读取图片字节（带路径穿越校验） */
    public static byte[] read(String path) {
        if (StrUtil.isBlank(path)) throw new BizException(400, "缺少文件路径");
        String p = path.replace('\\', '/');
        if (p.startsWith("/")) p = p.substring(1);
        if (!p.startsWith("uploads/") || p.contains("..")) throw new BizException(400, "非法的文件路径");
        Path root = uploadRoot();
        Path target = root.resolve(p).normalize();
        if (!target.startsWith(root.resolve("uploads"))) throw new BizException(403, "禁止访问该路径");
        try {
            if (!Files.exists(target)) throw new BizException(404, "文件不存在或已被清理");
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new BizException(500, "文件读取失败");
        }
    }

    public static String contentType(String path) {
        String p = path.toLowerCase();
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".gif")) return "image/gif";
        return "image/jpeg";
    }
}
