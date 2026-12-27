import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/**
 * 虫鸣鸟迹 · 桌面启动器
 * 一个可独立运行的 Windows 桌面小程序：一键启动 / 停止 MySQL、Ollama、Tomcat，
 * 实时显示三项服务状态，打开 PC 端 / 移动端 / 数据大屏，并提供环境自检、初始化数据库、
 * 环境设置与创建桌面快捷方式。所有路径均可在 launcher.properties 或“设置”窗口中修改，
 * 未配置时自动探测本机常见安装位置，便于拷贝到其他电脑上使用。
 */
public class Launcher {

    static final String VERSION = "1.0.0";

    // ---------------- 颜色与字体 ----------------
    static final Color BG = new Color(0xF3, 0xF6, 0xF4);
    static final Color GREEN = new Color(0x1F, 0x7A, 0x5A);
    static final Color GREEN_DARK = new Color(0x17, 0x62, 0x4A);
    static final Color GREEN_SOFT = new Color(0xE3, 0xF1, 0xEA);
    static final Color GREEN_HOVER = new Color(0xCF, 0xE7, 0xDA);
    static final Color TEXT = new Color(0x1F, 0x2A, 0x26);
    static final Color SUB = new Color(0x6B, 0x77, 0x72);
    static final Color LINE = new Color(0xE1, 0xE8, 0xE4);
    static final Color ORANGE = new Color(0xB8, 0x6E, 0x16);
    static final Color ORANGE_SOFT = new Color(0xFB, 0xEE, 0xDA);
    static final Color GRAY_SOFT = new Color(0xEC, 0xF0, 0xEE);
    static final Color BTN_SOFT = new Color(0xEE, 0xF2, 0xF0);
    static final Color BTN_SOFT_HOVER = new Color(0xE0, 0xE8, 0xE3);

    static final String[] CFG_KEYS = {
            "mysql.home", "mysql.ini", "ollama.exe", "ollama.models", "java.home", "tomcat.home",
            "db.user", "db.password", "ai.model", "app.sql-dir", "url.pc", "url.mobile", "url.screen"
    };

    static Path baseDir;
    static Path cfgFile;
    static final Properties cfg = new Properties();
    static JFrame frame;

    // ---------------- 三项服务 ----------------
    static class Svc {
        final String key, title, desc;
        final int port;
        final boolean required;
        volatile Process proc;
        volatile boolean starting;

        Svc(String key, String title, String desc, int port, boolean required) {
            this.key = key; this.title = title; this.desc = desc; this.port = port; this.required = required;
        }

        boolean ours() { return proc != null && proc.isAlive(); }
    }

    static final Svc MYSQL = new Svc("mysql", "MySQL 数据库", "存储 17 张业务表与 1860 条演示观测数据（端口 3306）", 3306, true);
    static final Svc OLLAMA = new Svc("ollama", "Ollama 大模型", "本地提供问答、科普、润色与审核建议，未启动时 AI 自动降级（端口 11434）", 11434, false);
    static final Svc TOMCAT = new Svc("tomcat", "Tomcat 应用服务", "PC 端、移动端与数据大屏的 Web 入口（端口 8080）", 8080, true);
    static final Svc[] SVCS = {MYSQL, OLLAMA, TOMCAT};

    static final Map<Svc, Pill> PILLS = new LinkedHashMap<>();
    static final Map<Svc, RButton> BTNS = new LinkedHashMap<>();

    // ============================================================
    //  配置读取 / 保存 / 自动探测
    // ============================================================

    static Path resolveBaseDir() {
        String ap = System.getProperty("jpackage.app-path");
        if (ap != null && !ap.trim().isEmpty()) {
            Path p = Paths.get(ap).toAbsolutePath().getParent();
            if (p != null) return p;
        }
        return Paths.get("").toAbsolutePath();
    }

    static void loadCfg() {
        if (Files.isRegularFile(cfgFile)) {
            try (Reader r = new InputStreamReader(Files.newInputStream(cfgFile), StandardCharsets.UTF_8)) {
                cfg.load(r);
            } catch (Exception ignored) { }
        }
    }

    static void saveCfg() {
        StringBuilder sb = new StringBuilder();
        sb.append("# 虫鸣鸟迹 桌面启动器配置文件（UTF-8）。路径留空表示自动探测；换电脑时主要修改这里。\n");
        sb.append("# mysql.home=MySQL 安装目录（其下有 bin\\mysqld.exe）；mysql.ini=my.ini 路径（可空）\n");
        sb.append("# ollama.exe=Ollama 可执行文件；ollama.models=模型目录（可空）；java.home=JDK 目录；tomcat.home=Tomcat 目录\n");
        sb.append("# db.user / db.password=MySQL 账号密码（启动 Tomcat 时以环境变量注入）；ai.model=大模型名称（可空，用服务端配置）\n");
        sb.append("# app.sql-dir=SQL 脚本目录（含 schema.sql / data.sql / patch_images.sql，用于“初始化数据库”）\n");
        for (String k : CFG_KEYS) sb.append(k).append("=").append(cfg.getProperty(k, "")).append("\n");
        try {
            Files.write(cfgFile, sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(frame, "保存配置失败：" + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
        }
    }

    static String cfgVal(String key) {
        String v = cfg.getProperty(key);
        return v == null ? "" : v.trim();
    }

    static String env(String key) {
        String v = System.getenv(key);
        return v == null ? "" : v.trim();
    }

    /** 在 PATH 中查找可执行文件，返回完整路径或 null */
    static String where(String exeName) {
        String path = env("PATH");
        for (String dir : path.split(File.pathSeparator)) {
            if (dir.trim().isEmpty()) continue;
            try {
                Path p = Paths.get(dir.trim(), exeName);
                if (Files.isRegularFile(p)) return p.toString();
            } catch (Exception ignored) { }
        }
        return null;
    }

    static List<Path> subDirs(String parent) {
        List<Path> out = new ArrayList<>();
        try {
            Path dir = Paths.get(parent);
            if (Files.isDirectory(dir)) {
                try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
                    for (Path p : ds) if (Files.isDirectory(p)) out.add(p);
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    static Path detectMysqlHome() {
        List<String> cands = new ArrayList<>();
        if (!env("MYSQL_HOME").isEmpty()) cands.add(env("MYSQL_HOME"));
        cands.add("E:/mysql/mysql-8.4.9-winx64");
        for (Path p : subDirs("E:/mysql")) cands.add(p.toString());
        for (Path p : subDirs("D:/mysql")) cands.add(p.toString());
        for (Path p : subDirs("C:/Program Files/MySQL")) cands.add(p.toString());
        String w = where("mysqld.exe");
        if (w != null) cands.add(Paths.get(w).getParent().getParent().toString());
        for (String c : cands) {
            try {
                if (Files.isRegularFile(Paths.get(c, "bin", "mysqld.exe"))) return Paths.get(c);
            } catch (Exception ignored) { }
        }
        return null;
    }

    static Path detectTomcatHome() {
        List<String> cands = new ArrayList<>();
        if (!env("CATALINA_HOME").isEmpty()) cands.add(env("CATALINA_HOME"));
        cands.add(baseDir.resolve("runtime").resolve("tomcat").toString());
        for (Path p : subDirs("E:/tools")) cands.add(p.toString());
        for (Path p : subDirs("D:/tools")) cands.add(p.toString());
        for (Path p : subDirs("C:/")) if (p.getFileName().toString().toLowerCase().startsWith("apache-tomcat")) cands.add(p.toString());
        for (String c : cands) {
            try {
                if (Files.isRegularFile(Paths.get(c, "bin", "bootstrap.jar"))) return Paths.get(c);
            } catch (Exception ignored) { }
        }
        return null;
    }

    static Path detectJavaHome() {
        List<String> cands = new ArrayList<>();
        if (!env("JAVA_HOME").isEmpty()) cands.add(env("JAVA_HOME"));
        cands.add(baseDir.resolve("runtime").resolve("jdk").toString());
        for (Path p : subDirs("E:/tools")) cands.add(p.toString());
        for (Path p : subDirs("C:/Program Files/Java")) cands.add(p.toString());
        for (Path p : subDirs("D:/Program Files/Java")) cands.add(p.toString());
        String w = where("java.exe");
        if (w != null) cands.add(Paths.get(w).getParent().getParent().toString());
        for (String c : cands) {
            try {
                if (Files.isRegularFile(Paths.get(c, "bin", "java.exe"))) return Paths.get(c);
            } catch (Exception ignored) { }
        }
        return null;
    }

    static Path detectOllamaExe() {
        List<String> cands = new ArrayList<>();
        if (!env("OLLAMA_EXE").isEmpty()) cands.add(env("OLLAMA_EXE"));
        cands.add("E:/Ollama/ollama.exe");
        cands.add(baseDir.resolve("runtime").resolve("ollama").resolve("ollama.exe").toString());
        if (!env("LOCALAPPDATA").isEmpty()) cands.add(Paths.get(env("LOCALAPPDATA"), "Programs", "Ollama", "ollama.exe").toString());
        String w = where("ollama.exe");
        if (w != null) cands.add(w);
        String w2 = where("ollama");
        if (w2 != null) cands.add(w2);
        for (String c : cands) {
            try {
                if (Files.isRegularFile(Paths.get(c))) return Paths.get(c);
            } catch (Exception ignored) { }
        }
        return null;
    }

    static Path mysqlHome() {
        String v = cfgVal("mysql.home");
        if (!v.isEmpty() && Files.isRegularFile(Paths.get(v, "bin", "mysqld.exe"))) return Paths.get(v);
        return detectMysqlHome();
    }

    static Path mysqlIni() {
        String v = cfgVal("mysql.ini");
        if (!v.isEmpty() && Files.isRegularFile(Paths.get(v))) return Paths.get(v);
        Path home = mysqlHome();
        if (home != null && Files.isRegularFile(home.resolve("my.ini"))) return home.resolve("my.ini");
        return null;
    }

    static Path ollamaExe() {
        String v = cfgVal("ollama.exe");
        if (!v.isEmpty() && Files.isRegularFile(Paths.get(v))) return Paths.get(v);
        return detectOllamaExe();
    }

    static Path javaHome() {
        String v = cfgVal("java.home");
        if (!v.isEmpty() && Files.isRegularFile(Paths.get(v, "bin", "java.exe"))) return Paths.get(v);
        return detectJavaHome();
    }

    static Path tomcatHome() {
        String v = cfgVal("tomcat.home");
        if (!v.isEmpty() && Files.isRegularFile(Paths.get(v, "bin", "bootstrap.jar"))) return Paths.get(v);
        return detectTomcatHome();
    }

    static Path sqlDir() {
        String v = cfgVal("app.sql-dir");
        if (!v.isEmpty()) return Paths.get(v);
        Path p = baseDir.resolve("sql");
        if (Files.isDirectory(p)) return p;
        Path p2 = Paths.get("E:/chirptrail/sql");
        if (Files.isDirectory(p2)) return p2;
        return p;
    }

    static String url(String key, String def) {
        String v = cfgVal(key);
        return v.isEmpty() ? def : v;
    }

    // ============================================================
    //  服务命令构建 / 启动 / 停止 / 端口探测
    // ============================================================

    static class Cmd {
        List<String> args = new ArrayList<>();
        Map<String, String> env = new LinkedHashMap<>();
        Path workDir;
        Path logFile;
        Path exe;
    }

    static Cmd cmdOf(Svc s) {
        Cmd c = new Cmd();
        c.logFile = baseDir.resolve("logs").resolve(s.key + ".log");
        if (s == MYSQL) {
            Path home = mysqlHome();
            if (home == null) return c;
            c.exe = home.resolve("bin").resolve("mysqld.exe");
            c.args.add(c.exe.toString());
            Path ini = mysqlIni();
            if (ini != null) c.args.add("--defaults-file=" + ini.toAbsolutePath());
            c.args.add("--console");
            c.workDir = home;
        } else if (s == OLLAMA) {
            Path exe = ollamaExe();
            if (exe == null) return c;
            c.exe = exe;
            c.args.add(exe.toString());
            c.args.add("serve");
            c.workDir = exe.getParent();
            if (!cfgVal("ollama.models").isEmpty()) c.env.put("OLLAMA_MODELS", cfgVal("ollama.models"));
        } else if (s == TOMCAT) {
            Path jh = javaHome();
            Path th = tomcatHome();
            if (jh == null || th == null) return c;
            c.exe = jh.resolve("bin").resolve("java.exe");
            String cp = th.resolve("bin").resolve("bootstrap.jar") + ";" + th.resolve("bin").resolve("tomcat-juli.jar");
            c.args.add(c.exe.toString());
            c.args.add("-Djava.util.logging.config.file=" + th.resolve("conf").resolve("logging.properties"));
            c.args.add("-Djava.util.logging.manager=org.apache.juli.ClassLoaderLogManager");
            c.args.add("-Djdk.tls.ephemeralDHKeySize=2048");
            c.args.add("-Djava.protocol.handler.pkgs=org.apache.catalina.webresources");
            c.args.add("-Dignore.endorsed.dirs=");
            c.args.add("-classpath");
            c.args.add(cp);
            c.args.add("-Dcatalina.base=" + th);
            c.args.add("-Dcatalina.home=" + th);
            c.args.add("-Djava.io.tmpdir=" + th.resolve("temp"));
            c.args.add("org.apache.catalina.startup.Bootstrap");
            c.args.add("start");
            c.workDir = th.resolve("bin");
            c.env.put("JAVA_HOME", jh.toString());
            c.env.put("CATALINA_HOME", th.toString());
            // 把启动器中的数据库/模型设置以环境变量注入后端（application.properties 支持 CHIRPTRAIL_ 前缀覆盖）
            String dbUser = cfgVal("db.user");
            if (!dbUser.isEmpty()) c.env.put("CHIRPTRAIL_DB_USER", dbUser);
            String dbPwd = cfgVal("db.password");
            if (!dbPwd.isEmpty()) c.env.put("CHIRPTRAIL_DB_PASSWORD", dbPwd);
            String model = cfgVal("ai.model");
            if (!model.isEmpty()) c.env.put("CHIRPTRAIL_AI_MODEL", model);
        }
        return c;
    }

    static boolean portOpen(int port) {
        try (Socket sock = new Socket()) {
            sock.connect(new InetSocketAddress("127.0.0.1", port), 350);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static long timeoutOf(Svc s) {
        if (s == MYSQL) return 45000;
        if (s == OLLAMA) return 20000;
        return 50000;
    }

    static boolean startSvc(Svc s, java.util.function.Consumer<String> log) {
        if (portOpen(s.port)) {
            log.accept(s.title + " 已在运行");
            return false;
        }
        Cmd c = cmdOf(s);
        if (c.exe == null || !Files.isRegularFile(c.exe)) {
            log.accept("未找到 " + s.title + " 的可执行文件，请在“设置”中指定路径");
            return false;
        }
        try {
            Files.createDirectories(c.logFile.getParent());
            ProcessBuilder pb = new ProcessBuilder(c.args);
            if (c.workDir != null) pb.directory(c.workDir.toFile());
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(c.logFile.toFile()));
            pb.environment().putAll(c.env);
            s.starting = true;
            s.proc = pb.start();
            log.accept("正在启动 " + s.title + " ...");
            return true;
        } catch (Exception ex) {
            s.starting = false;
            log.accept("启动 " + s.title + " 失败：" + ex.getMessage());
            return false;
        }
    }

    static void stopSvc(Svc s) {
        Process p = s.proc;
        s.proc = null;
        if (p == null || !p.isAlive()) return;
        if (s == MYSQL) {
            // 优先用 mysqladmin shutdown 让 InnoDB 正常落盘，失败再强制结束
            try {
                Path home = mysqlHome();
                if (home != null) {
                    Path adm = home.resolve("bin").resolve("mysqladmin.exe");
                    if (Files.isRegularFile(adm)) {
                        List<String> c = new ArrayList<>();
                        c.add(adm.toString());
                        c.add("-uroot");
                        String pw = cfgVal("db.password");
                        if (!pw.isEmpty()) c.add("-p" + pw);
                        c.add("shutdown");
                        ProcessBuilder pb = new ProcessBuilder(c);
                        pb.redirectErrorStream(true);
                        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(baseDir.resolve("logs").resolve("mysql.log").toFile()));
                        Process a = pb.start();
                        a.waitFor(6, java.util.concurrent.TimeUnit.SECONDS);
                    }
                }
            } catch (Exception ignored) { }
        }
        p.descendants().forEach(ProcessHandle::destroy);
        p.destroy();
        try {
            if (!p.waitFor(6, java.util.concurrent.TimeUnit.SECONDS)) {
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly();
            }
        } catch (InterruptedException ignored) { }
    }

    static String lanIp() {
        String[] virtKeys = {"vmware", "virtual", "vethernet", "hyper-v", "tap", "radmin", "bluetooth", "loopback", "docker", "wsl", "vpn", "teredo", "isatap"};
        try {
            String fallback = null;
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String name = (ni.getName() + " " + ni.getDisplayName()).toLowerCase();
                boolean virt = false;
                for (String k : virtKeys) if (name.contains(k)) { virt = true; break; }
                for (Enumeration<InetAddress> as = ni.getInetAddresses(); as.hasMoreElements(); ) {
                    InetAddress a = as.nextElement();
                    if (!(a instanceof Inet4Address) || !a.isSiteLocalAddress()) continue;
                    if (!virt) return a.getHostAddress();
                    if (fallback == null) fallback = a.getHostAddress();
                }
            }
            return fallback;
        } catch (Exception ignored) { }
        return null;
    }

    // ============================================================
    //  GUI 组件
    // ============================================================

    static Font font(int style, float size) {
        return new Font("Microsoft YaHei UI", style, Math.round(size));
    }

    /** 圆角按钮（自绘，避免系统外观忽略背景色） */
    static class RButton extends JButton {
        final Color bg, fg, hoverBg;
        final int radius = 10;
        final boolean outline;

        RButton(String text, Color bg, Color fg, Color hoverBg) {
            super(text);
            this.bg = bg; this.fg = fg; this.hoverBg = hoverBg;
            this.outline = (bg == null);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setFont(font(Font.BOLD, 14f));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) { repaint(); }
                public void mouseExited(MouseEvent e) { repaint(); }
            });
        }

        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            boolean over = getModel().isRollover() && isEnabled();
            if (outline) {
                Color border = isEnabled() ? (over ? GREEN : LINE) : LINE;
                g2.setColor(Color.WHITE);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), radius, radius));
                g2.setColor(border);
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1.5f, getHeight() - 1.5f, radius, radius));
            } else {
                Color c = !isEnabled() ? new Color(0xC9, 0xD3, 0xCE) : (over ? hoverBg : bg);
                g2.setColor(c);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), radius, radius));
            }
            g2.setColor(isEnabled() ? fg : (outline ? SUB : Color.WHITE));
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            String t = getText() == null ? "" : getText();
            int tw = fm.stringWidth(t);
            int ty = (getHeight() + fm.getAscent() - fm.getDescent()) / 2;
            if (t.contains("\n")) {
                String[] parts = t.split("\n");
                int total = parts.length * fm.getHeight();
                int y = (getHeight() - total) / 2 + fm.getAscent();
                for (String part : parts) {
                    g2.drawString(part, (getWidth() - fm.stringWidth(part)) / 2, y);
                    y += fm.getHeight();
                }
            } else {
                g2.drawString(t, (getWidth() - tw) / 2, ty);
            }
            g2.dispose();
        }
    }

    static RButton btn(String text, Color bg, Color fg, Color hoverBg, int w, int h, float size) {
        RButton b = new RButton(text, bg, fg, hoverBg);
        b.setFont(font(Font.BOLD, size));
        b.setPreferredSize(new Dimension(w, h));
        b.setMaximumSize(new Dimension(w, h));
        b.setMinimumSize(new Dimension(w, h));
        return b;
    }

    static RButton btn(String text, Color bg, Color fg, Color hoverBg) {
        return new RButton(text, bg, fg, hoverBg);
    }

    /** 胶囊形状态标签 */
    static class Pill extends JLabel {
        Color bg = GRAY_SOFT;

        Pill(String text) {
            super(text, SwingConstants.CENTER);
            setFont(font(Font.BOLD, 12f));
            setForeground(SUB);
            setPreferredSize(new Dimension(80, 26));
            setOpaque(false);
        }

        void set(String text, Color bg, Color fg) {
            setText(text);
            this.bg = bg;
            setForeground(fg);
            repaint();
        }

        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 白色圆角卡片 */
    static class Card extends JPanel {
        Card() {
            super(new BorderLayout(12, 0));
            setOpaque(false);
            setBorder(new EmptyBorder(14, 18, 14, 16));
        }

        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Color.WHITE);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 14, 14));
            g2.setColor(LINE);
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 2f, getHeight() - 2f, 14, 14));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 绿色渐变标题栏 */
    static class Header extends JPanel {
        Header() {
            setOpaque(false);
            setPreferredSize(new Dimension(100, 104));
        }

        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setPaint(new GradientPaint(0, 0, new Color(0x1B, 0x6E, 0x51), getWidth(), getHeight(), new Color(0x2E, 0x9E, 0x77)));
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.setColor(new Color(255, 255, 255, 20));
            g2.fillOval(getWidth() - 170, -70, 240, 240);
            g2.setColor(new Color(255, 255, 255, 14));
            g2.fillOval(getWidth() - 70, 46, 130, 130);
            g2.setColor(Color.WHITE);
            g2.setFont(font(Font.BOLD, 26f));
            g2.drawString("虫鸣鸟迹", 28, 52);
            int w = g2.getFontMetrics().stringWidth("虫鸣鸟迹");
            g2.setFont(font(Font.BOLD, 15f));
            g2.drawString("校园生物多样性观测平台", 28 + w + 14, 50);
            g2.setColor(new Color(255, 255, 255, 205));
            g2.setFont(font(Font.PLAIN, 12f));
            g2.drawString("桌面启动器 v" + VERSION + "  ·  一键启动 MySQL / Ollama / Tomcat，直达 PC 端、移动端与数据大屏", 29, 76);
            g2.dispose();
        }
    }

    static void setStatusSafe(String text) {
        SwingUtilities.invokeLater(() -> setStatus(text));
    }

    static JLabel statusLabel;

    static void setStatus(String text) {
        if (statusLabel != null) statusLabel.setText(text);
    }

    // ============================================================
    //  界面搭建
    // ============================================================

    static void buildUi() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) { }

        frame = new JFrame("虫鸣鸟迹 · 桌面启动器");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.setSize(800, 640);
        frame.setMinimumSize(new Dimension(800, 640));
        frame.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);
        frame.setContentPane(root);

        root.add(new Header(), BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(16, 18, 6, 18));
        for (Svc s : SVCS) {
            JPanel card = buildCard(s);
            card.setAlignmentX(Component.LEFT_ALIGNMENT);
            card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 88));
            card.setPreferredSize(new Dimension(760, 84));
            body.add(card);
            body.add(Box.createVerticalStrut(12));
        }

        // 第一行：一键启动 / 一键停止
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row1.setOpaque(false);
        row1.setAlignmentX(Component.LEFT_ALIGNMENT);
        RButton startAll = btn("一键启动全部服务", new Color(0x1F, 0x7A, 0x5A), Color.WHITE, GREEN_DARK, 340, 48, 15.5f);
        RButton stopAll = btn("一键停止", null, TEXT, null);
        stopAll.setPreferredSize(new Dimension(130, 48));
        stopAll.setMaximumSize(new Dimension(130, 48));
        stopAll.setMinimumSize(new Dimension(130, 48));
        stopAll.setFont(font(Font.BOLD, 14f));
        stopAll.setForeground(TEXT);
        row1.add(startAll);
        row1.add(Box.createHorizontalStrut(12));
        row1.add(stopAll);
        body.add(row1);
        body.add(Box.createVerticalStrut(14));

        // 第二行：打开三个端
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row2.setOpaque(false);
        row2.setAlignmentX(Component.LEFT_ALIGNMENT);
        RButton bPc = btn("打开 PC 端", GREEN_SOFT, GREEN_DARK, GREEN_HOVER, 150, 38, 13f);
        RButton bMob = btn("打开移动端 H5", GREEN_SOFT, GREEN_DARK, GREEN_HOVER, 168, 38, 13f);
        RButton bScreen = btn("打开数据大屏", GREEN_SOFT, GREEN_DARK, GREEN_HOVER, 150, 38, 13f);
        bPc.addActionListener(e -> openUrl(url("url.pc", "http://localhost:8080/")));
        bMob.addActionListener(e -> openUrl(url("url.mobile", "http://localhost:8080/m/")));
        bScreen.addActionListener(e -> openUrl(url("url.screen", "http://localhost:8080/screen")));
        row2.add(bPc);
        row2.add(Box.createHorizontalStrut(10));
        row2.add(bMob);
        row2.add(Box.createHorizontalStrut(10));
        row2.add(bScreen);
        body.add(row2);
        body.add(Box.createVerticalStrut(12));

        // 第三行：工具按钮
        JPanel row3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row3.setOpaque(false);
        row3.setAlignmentX(Component.LEFT_ALIGNMENT);
        RButton bCheck = btn("环境自检", BTN_SOFT, SUB, BTN_SOFT_HOVER, 104, 32, 12f);
        RButton bInit = btn("初始化数据库", BTN_SOFT, SUB, BTN_SOFT_HOVER, 124, 32, 12f);
        RButton bCfg = btn("设置...", BTN_SOFT, SUB, BTN_SOFT_HOVER, 92, 32, 12f);
        RButton bLog = btn("打开日志", BTN_SOFT, SUB, BTN_SOFT_HOVER, 104, 32, 12f);
        RButton bLnk = btn("创建桌面快捷方式", BTN_SOFT, SUB, BTN_SOFT_HOVER, 148, 32, 12f);
        bCheck.addActionListener(e -> showSelfCheck());
        bInit.addActionListener(e -> initDatabaseAsync());
        bCfg.addActionListener(e -> showSettings());
        bLog.addActionListener(e -> openDir(baseDir.resolve("logs")));
        bLnk.addActionListener(e -> createShortcut());
        row3.add(bCheck);
        row3.add(Box.createHorizontalStrut(8));
        row3.add(bInit);
        row3.add(Box.createHorizontalStrut(8));
        row3.add(bCfg);
        row3.add(Box.createHorizontalStrut(8));
        row3.add(bLog);
        row3.add(Box.createHorizontalStrut(8));
        row3.add(bLnk);
        body.add(row3);
        body.add(Box.createVerticalGlue());

        root.add(body, BorderLayout.CENTER);

        // 底部状态区（两行：状态信息 + 手机端地址）
        JPanel foot = new JPanel();
        foot.setLayout(new BoxLayout(foot, BoxLayout.Y_AXIS));
        foot.setOpaque(false);
        foot.setBorder(new EmptyBorder(2, 24, 12, 24));
        statusLabel = new JLabel("就绪");
        statusLabel.setFont(font(Font.PLAIN, 12f));
        statusLabel.setForeground(SUB);
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel phone = new JLabel(phoneHintText());
        phone.setFont(font(Font.PLAIN, 12f));
        phone.setForeground(SUB);
        phone.setAlignmentX(Component.LEFT_ALIGNMENT);
        foot.add(statusLabel);
        foot.add(Box.createVerticalStrut(5));
        foot.add(phone);
        root.add(foot, BorderLayout.SOUTH);

        // 事件
        startAll.addActionListener(e -> {
            startAll.setEnabled(false);
            startAll.setText("正在启动，请稍候...");
            new Thread(() -> {
                try {
                    for (Svc s : SVCS) {
                        if (portOpen(s.port)) continue;
                        startSvc(s, Launcher::setStatusSafe);
                        long end = System.currentTimeMillis() + timeoutOf(s);
                        while (System.currentTimeMillis() < end && !portOpen(s.port) && s.proc != null && s.proc.isAlive()) {
                            try { Thread.sleep(350); } catch (InterruptedException ignored) { break; }
                        }
                        s.starting = false;
                        if (!portOpen(s.port)) {
                            if (s.required) {
                                setStatusSafe(s.title + " 启动失败，已停止后续启动，请查看日志或运行“环境自检”");
                                break;
                            } else {
                                setStatusSafe(s.title + " 未启动，AI 问答与科普将自动降级为知识库回复");
                            }
                        }
                    }
                    if (portOpen(TOMCAT.port)) {
                        setStatusSafe("系统已就绪，可以打开 PC 端 / 移动端 / 数据大屏");
                    }
                } finally {
                    SwingUtilities.invokeLater(() -> {
                        startAll.setEnabled(true);
                        startAll.setText("一键启动全部服务");
                    });
                }
            }, "start-all").start();
        });

        stopAll.addActionListener(e -> {
            stopAll.setEnabled(false);
            new Thread(() -> {
                try {
                    setStatusSafe("正在停止服务...");
                    for (int i = SVCS.length - 1; i >= 0; i--) stopSvc(SVCS[i]);
                    setStatusSafe("已停止由启动器启动的服务");
                } finally {
                    SwingUtilities.invokeLater(() -> stopAll.setEnabled(true));
                }
            }, "stop-all").start();
        });

        frame.addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                boolean any = false;
                for (Svc s : SVCS) if (s.ours()) any = true;
                if (any) {
                    int r = JOptionPane.showConfirmDialog(frame,
                            "退出将停止由启动器启动的 MySQL / Ollama / Tomcat。\n确定要退出吗？",
                            "退出确认", JOptionPane.YES_NO_OPTION);
                    if (r != JOptionPane.YES_OPTION) return;
                }
                for (int i = SVCS.length - 1; i >= 0; i--) stopSvc(SVCS[i]);
                System.exit(0);
            }
        });

        javax.swing.Timer timer = new javax.swing.Timer(1500, e -> refresh());
        timer.setInitialDelay(0);
        timer.start();
        frame.setVisible(true);
    }

    static JPanel buildCard(Svc s) {
        Card card = new Card();
        JPanel left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setOpaque(false);
        JLabel t = new JLabel(s.title);
        t.setFont(font(Font.BOLD, 15.5f));
        t.setForeground(TEXT);
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel d = new JLabel(s.desc);
        d.setFont(font(Font.PLAIN, 12f));
        d.setForeground(SUB);
        d.setAlignmentX(Component.LEFT_ALIGNMENT);
        left.add(Box.createVerticalGlue());
        left.add(t);
        left.add(Box.createVerticalStrut(5));
        left.add(d);
        left.add(Box.createVerticalGlue());
        card.add(left, BorderLayout.CENTER);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        right.setOpaque(false);
        Pill pill = new Pill("检测中");
        RButton b = btn("启动", GREEN_SOFT, GREEN_DARK, GREEN_HOVER, 92, 32, 12.5f);
        b.addActionListener(e -> {
            if (portOpen(s.port)) {
                new Thread(() -> {
                    setStatusSafe("正在停止 " + s.title + " ...");
                    stopSvc(s);
                    setStatusSafe(s.title + " 已停止");
                }, "stop-" + s.key).start();
            } else {
                new Thread(() -> {
                    boolean ok = startSvc(s, Launcher::setStatusSafe);
                    if (ok) {
                        long end = System.currentTimeMillis() + timeoutOf(s);
                        while (System.currentTimeMillis() < end && !portOpen(s.port) && s.proc != null && s.proc.isAlive()) {
                            try { Thread.sleep(350); } catch (InterruptedException ignored) { break; }
                        }
                        boolean up = portOpen(s.port);
                        setStatusSafe(up ? s.title + " 启动成功" : s.title + " 启动超时或失败，请查看日志");
                    }
                    s.starting = false;
                }, "start-" + s.key).start();
            }
        });
        PILLS.put(s, pill);
        BTNS.put(s, b);
        right.add(pill);
        right.add(b);
        card.add(right, BorderLayout.EAST);
        return card;
    }

    static void refresh() {
        for (Svc s : SVCS) {
            Pill p = PILLS.get(s);
            RButton b = BTNS.get(s);
            if (p == null || b == null) continue;
            boolean up = portOpen(s.port);
            if (s.starting) {
                p.set("启动中…", ORANGE_SOFT, ORANGE);
                b.setText("启动中");
                b.setEnabled(false);
            } else if (up) {
                p.set("运行中", GREEN_SOFT, GREEN_DARK);
                if (s.ours()) {
                    b.setText("停止");
                    b.setEnabled(true);
                } else {
                    b.setText("外部启动");
                    b.setEnabled(false);
                }
            } else {
                Cmd c = cmdOf(s);
                boolean has = c.exe != null && Files.isRegularFile(c.exe);
                if (has) {
                    p.set("未启动", GRAY_SOFT, SUB);
                    b.setText("启动");
                    b.setEnabled(true);
                } else {
                    p.set("未找到", ORANGE_SOFT, ORANGE);
                    b.setText("启动");
                    b.setEnabled(false);
                }
            }
        }
    }

    static String phoneHintText() {
        String ip = lanIp();
        String m = url("url.mobile", "http://localhost:8080/m/");
        String base = m.replace("localhost", ip == null ? "localhost" : ip);
        return "手机与电脑连接同一 Wi-Fi 后，手机浏览器或“虫鸣鸟迹”安卓 App 访问：" + base;
    }

    // ============================================================
    //  功能：打开链接 / 环境自检 / 初始化数据库 / 设置 / 快捷方式
    // ============================================================

    static void openUrl(String u) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(u));
                return;
            }
        } catch (Exception ignored) { }
        try {
            new ProcessBuilder("cmd", "/c", "start", "", u).start();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, "无法打开浏览器，请手动访问：" + u, "提示", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    static void openDir(Path dir) {
        try {
            Files.createDirectories(dir);
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(dir.toFile());
                return;
            }
        } catch (Exception ignored) { }
        try {
            new ProcessBuilder("explorer.exe", dir.toString()).start();
        } catch (Exception ignored) { }
    }

    static String mark(boolean ok) {
        return ok ? "✓" : "✗";
    }

    static void showSelfCheck() {
        StringBuilder sb = new StringBuilder();
        Path mh = mysqlHome();
        boolean mysqlOk = mh != null && Files.isRegularFile(mh.resolve("bin").resolve("mysqld.exe"));
        sb.append(mark(mysqlOk)).append(" MySQL：").append(mysqlOk ? mh.toString() : "未找到（需要安装 MySQL 8.x，并在“设置”中指定目录）\n");
        if (mysqlOk) {
            if (Files.isRegularFile(mh.resolve("bin").resolve("mysql.exe"))) sb.append("    · mysql 客户端：").append(mh.resolve("bin").resolve("mysql.exe")).append("\n");
            Path ini = mysqlIni();
            sb.append("    · 配置文件：").append(ini == null ? "（未找到 my.ini，将使用默认参数）" : ini.toString()).append("\n");
            sb.append("    · 3306 端口：").append(portOpen(3306) ? "运行中" : "未启动").append("\n");
        }
        Path jh = javaHome();
        boolean javaOk = jh != null && Files.isRegularFile(jh.resolve("bin").resolve("java.exe"));
        sb.append(mark(javaOk)).append(" JDK：").append(javaOk ? jh.toString() : "未找到（需要 JDK 17，并在“设置”中指定目录）\n");
        Path th = tomcatHome();
        boolean tomcatOk = th != null && Files.isRegularFile(th.resolve("bin").resolve("bootstrap.jar"));
        sb.append(mark(tomcatOk)).append(" Tomcat：").append(tomcatOk ? th.toString() : "未找到（需要 Tomcat 9，并在“设置”中指定目录）\n");
        if (tomcatOk) {
            boolean webOk = Files.isRegularFile(th.resolve("webapps").resolve("ROOT").resolve("index.html"));
            sb.append("    · 已部署应用：").append(webOk ? "是（webapps/ROOT/index.html 存在）" : "否（请把源代码中的 server、web、mobile 构建后执行 deploy.sh 部署，或拷贝已部署的 ROOT 目录）").append("\n");
            sb.append("    · 8080 端口：").append(portOpen(8080) ? "运行中" : "未启动").append("\n");
        }
        Path oe = ollamaExe();
        boolean ollamaOk = oe != null && Files.isRegularFile(oe);
        sb.append(mark(ollamaOk)).append(" Ollama（可选）：").append(ollamaOk ? oe.toString() : "未找到（不安装也能运行，AI 问答/科普将降级为知识库回复）\n");
        if (ollamaOk) sb.append("    · 11434 端口：").append(portOpen(11434) ? "运行中" : "未启动").append("\n");
        Path sd = sqlDir();
        boolean sqlOk = Files.isRegularFile(sd.resolve("schema.sql")) && Files.isRegularFile(sd.resolve("data.sql")) && Files.isRegularFile(sd.resolve("patch_images.sql"));
        sb.append(mark(sqlOk)).append(" SQL 脚本：").append(sqlOk ? sd.toString() : "未找到（“初始化数据库”需要 schema.sql / data.sql / patch_images.sql）\n");
        String ip = lanIp();
        sb.append("\n手机访问地址：http://").append(ip == null ? "<电脑局域网IP>" : ip).append(":8080/m/\n");
        sb.append("配置文件夹：").append(baseDir).append("\n");
        sb.append("提示：缺失的项目点击下方“设置...”手动指定路径，保存后立即生效。");

        JTextArea ta = new JTextArea(sb.toString());
        ta.setEditable(false);
        ta.setFont(font(Font.PLAIN, 12.5f));
        ta.setBackground(new Color(0xFA, 0xFC, 0xFB));
        ta.setBorder(new EmptyBorder(10, 12, 10, 12));
        ta.setCaretPosition(0);
        JScrollPane sp = new JScrollPane(ta);
        sp.setPreferredSize(new Dimension(660, 360));
        JOptionPane.showMessageDialog(frame, sp, "环境自检", JOptionPane.INFORMATION_MESSAGE);
    }

    static void initDatabaseAsync() {
        Path sd = sqlDir();
        Path mh = mysqlHome();
        String info = "将依次执行：\n  " + sd.resolve("schema.sql") + "\n  " + sd.resolve("data.sql") + "\n  " + sd.resolve("patch_images.sql")
                + "\n\n注意：schema.sql 会重建同名数据表，数据库中的原有数据将被清空！\n确定继续吗？";
        if (JOptionPane.showConfirmDialog(frame, info, "初始化数据库", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        new Thread(() -> {
            setStatusSafe("正在初始化数据库...");
            String result = initDatabase();
            setStatusSafe("数据库初始化流程结束");
            SwingUtilities.invokeLater(() -> {
                JTextArea ta = new JTextArea(result);
                ta.setEditable(false);
                ta.setFont(font(Font.PLAIN, 12.5f));
                ta.setLineWrap(true);
                ta.setWrapStyleWord(true);
                ta.setBorder(new EmptyBorder(10, 12, 10, 12));
                JScrollPane sp = new JScrollPane(ta);
                sp.setPreferredSize(new Dimension(560, 240));
                JOptionPane.showMessageDialog(frame, sp, "初始化数据库结果", JOptionPane.INFORMATION_MESSAGE);
            });
        }, "init-db").start();
    }

    static String initDatabase() {
        Path mh = mysqlHome();
        if (mh == null) return "未找到 MySQL 目录，请在“设置”中指定。";
        Path exe = mh.resolve("bin").resolve("mysql.exe");
        if (!Files.isRegularFile(exe)) return "未找到 mysql 客户端：" + exe;
        Path sd = sqlDir();
        String[] files = {"schema.sql", "data.sql", "patch_images.sql"};
        for (String f : files) if (!Files.isRegularFile(sd.resolve(f))) return "缺少 SQL 文件：" + sd.resolve(f);
        String pw = cfgVal("db.password");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < files.length; i++) {
            List<String> c = new ArrayList<>();
            c.add(exe.toString());
            c.add("-uroot");
            c.add("--default-character-set=utf8mb4");
            if (!pw.isEmpty()) c.add("-p" + pw);
            if (i > 0) c.add("chirptrail");
            ProcessBuilder pb = new ProcessBuilder(c);
            pb.redirectErrorStream(true);
            pb.redirectInput(sd.resolve(files[i]).toFile());
            try {
                Process p = pb.start();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                try (InputStream in = p.getInputStream()) { in.transferTo(bo); }
                int code = p.waitFor();
                String msg = bo.toString(StandardCharsets.UTF_8).trim();
                out.append(files[i]).append("：退出码 ").append(code).append("\n");
                if (code != 0) {
                    out.append(msg).append("\n");
                    return out.append("初始化失败，请检查 MySQL 是否已启动、账号密码是否正确。").toString();
                }
            } catch (Exception ex) {
                return out.append("执行 ").append(files[i]).append(" 失败：").append(ex.getMessage()).toString();
            }
        }
        return out.append("数据库初始化完成。现在可以点击“一键启动全部服务”。").toString();
    }

    static void showSettings() {
        JDialog d = new JDialog(frame, "环境与参数设置", true);
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(new EmptyBorder(16, 18, 12, 18));
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 4, 6, 4);
        gc.anchor = GridBagConstraints.WEST;

        String[][] fields = {
                {"mysql.home", "MySQL 安装目录（含 bin\\mysqld.exe）"},
                {"mysql.ini", "my.ini 配置文件（可留空）"},
                {"ollama.exe", "Ollama 可执行文件（可留空，AI 将降级）"},
                {"ollama.models", "Ollama 模型目录（可留空）"},
                {"java.home", "JDK 目录（含 bin\\java.exe）"},
                {"tomcat.home", "Tomcat 目录（含 bin\\bootstrap.jar）"},
                {"db.user", "数据库用户名（默认 root）"},
                {"db.password", "数据库密码（默认空）"},
                {"ai.model", "大模型名称（可留空，用服务端配置）"},
                {"app.sql-dir", "SQL 脚本目录（含 schema.sql 等）"},
        };
        Map<String, JTextField> tf = new LinkedHashMap<>();
        int row = 0;
        for (String[] f : fields) {
            JLabel l = new JLabel(f[1]);
            l.setFont(font(Font.PLAIN, 12.5f));
            l.setForeground(TEXT);
            gc.gridx = 0; gc.gridy = row; gc.weightx = 0; gc.fill = GridBagConstraints.NONE;
            p.add(l, gc);
            JTextField t = new JTextField(34);
            t.setFont(font(Font.PLAIN, 12.5f));
            t.setText(effectiveForEdit(f[0]));
            gc.gridx = 1; gc.weightx = 1; gc.fill = GridBagConstraints.HORIZONTAL;
            p.add(t, gc);
            tf.put(f[0], t);
            row++;
        }
        JPanel bts = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        bts.setOpaque(false);
        RButton cancel = btn("取消", null, TEXT, null);
        cancel.setPreferredSize(new Dimension(88, 36));
        cancel.setMaximumSize(new Dimension(88, 36));
        cancel.setMinimumSize(new Dimension(88, 36));
        RButton save = btn("保存", GREEN, Color.WHITE, GREEN_DARK, 98, 36, 13f);
        cancel.addActionListener(e -> d.dispose());
        save.addActionListener(e -> {
            for (Map.Entry<String, JTextField> en : tf.entrySet()) {
                cfg.setProperty(en.getKey(), en.getValue().getText().trim());
            }
            saveCfg();
            d.dispose();
            setStatus("设置已保存，新的路径立即生效");
            refresh();
        });
        bts.add(cancel);
        bts.add(save);
        gc.gridx = 0; gc.gridy = row; gc.gridwidth = 2; gc.weightx = 1; gc.fill = GridBagConstraints.HORIZONTAL;
        gc.insets = new Insets(14, 4, 4, 4);
        p.add(bts, gc);

        d.setContentPane(p);
        d.pack();
        d.setLocationRelativeTo(frame);
        d.setVisible(true);
    }

    static String effectiveForEdit(String key) {
        String v = cfgVal(key);
        if (!v.isEmpty()) return v;
        switch (key) {
            case "mysql.home": return mysqlHome() == null ? "" : mysqlHome().toString();
            case "mysql.ini": return mysqlIni() == null ? "" : mysqlIni().toString();
            case "ollama.exe": return ollamaExe() == null ? "" : ollamaExe().toString();
            case "java.home": return javaHome() == null ? "" : javaHome().toString();
            case "tomcat.home": return tomcatHome() == null ? "" : tomcatHome().toString();
            case "db.user": return "root";
            case "app.sql-dir": return sqlDir().toString();
            default: return "";
        }
    }

    static void createShortcut() {
        String exe = System.getProperty("jpackage.app-path");
        if (exe == null || exe.trim().isEmpty()) exe = baseDir.resolve("虫鸣鸟迹.exe").toString();
        String exeQ = exe.replace("'", "''");
        String dirQ = baseDir.toString().replace("'", "''");
        String ps = "$ws = New-Object -ComObject WScript.Shell; "
                + "$desktop = [Environment]::GetFolderPath('Desktop'); "
                + "$s = $ws.CreateShortcut((Join-Path $desktop '虫鸣鸟迹.lnk')); "
                + "$s.TargetPath = '" + exeQ + "'; "
                + "$s.WorkingDirectory = '" + dirQ + "'; "
                + "$s.IconLocation = '" + exeQ + ",0'; "
                + "$s.Description = '虫鸣鸟迹 · 校园生物多样性观测平台'; "
                + "$s.Save(); Write-Output 'OK'";
        try {
            ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-Command", ps);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream in = p.getInputStream()) { in.transferTo(bo); }
            int code = p.waitFor();
            String out = bo.toString(StandardCharsets.UTF_8);
            if (code == 0 && out.contains("OK")) {
                JOptionPane.showMessageDialog(frame, "已在桌面创建快捷方式：虫鸣鸟迹", "完成", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(frame, "创建快捷方式失败：" + out.trim(), "提示", JOptionPane.WARNING_MESSAGE);
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, "创建快捷方式失败：" + e.getMessage(), "提示", JOptionPane.WARNING_MESSAGE);
        }
    }

    // ============================================================
    //  入口（--check 为无界面自检，用于自动化验证）
    // ============================================================

    public static void main(String[] args) {
        baseDir = resolveBaseDir();
        cfgFile = baseDir.resolve("launcher.properties");
        loadCfg();

        if (args.length > 0 && ("--start-all".equals(args[0]) || "--cycle".equals(args[0]) || "--status".equals(args[0]))) {
            String mode = args[0];
            StringBuilder sb = new StringBuilder();
            if ("--start-all".equals(mode) || "--cycle".equals(mode)) {
                for (Svc s : SVCS) {
                    if (portOpen(s.port)) {
                        sb.append(s.key).append(": already running\n");
                        continue;
                    }
                    startSvc(s, line -> sb.append(line).append("\n"));
                    long end = System.currentTimeMillis() + timeoutOf(s);
                    while (System.currentTimeMillis() < end && !portOpen(s.port) && s.proc != null && s.proc.isAlive()) {
                        try { Thread.sleep(300); } catch (InterruptedException e) { break; }
                    }
                    s.starting = false;
                    sb.append(s.key).append(": port ").append(s.port).append(" open=").append(portOpen(s.port)).append("\n");
                }
            }
            if ("--cycle".equals(mode)) {
                for (int i = SVCS.length - 1; i >= 0; i--) stopSvc(SVCS[i]);
            }
            for (Svc s : SVCS) sb.append("final ").append(s.key).append(" port ").append(s.port).append(" open=").append(portOpen(s.port)).append("\n");
            System.out.println(sb);
            try {
                Files.createDirectories(baseDir.resolve("logs"));
                Files.write(baseDir.resolve("logs").resolve("launcher-cli.txt"), sb.toString().getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) { }
            return;
        }

        if (args.length > 0 && "--check".equals(args[0]) || args.length > 0 && "--check".equals(args[args.length - 1])) {
            StringBuilder sb = new StringBuilder();
            sb.append("baseDir      = ").append(baseDir).append("\n");
            sb.append("cfgFile      = ").append(cfgFile).append(Files.isRegularFile(cfgFile) ? " (exists)" : " (missing)").append("\n");
            sb.append("mysql.home   = ").append(mysqlHome()).append("\n");
            sb.append("mysql.ini    = ").append(mysqlIni()).append("\n");
            sb.append("ollama.exe   = ").append(ollamaExe()).append("\n");
            sb.append("java.home    = ").append(javaHome()).append("\n");
            sb.append("tomcat.home  = ").append(tomcatHome()).append("\n");
            sb.append("sqlDir       = ").append(sqlDir()).append("\n");
            sb.append("lanIp        = ").append(lanIp()).append("\n");
            for (Svc s : SVCS) {
                Cmd c = cmdOf(s);
                sb.append(s.key).append(" port ").append(s.port).append(" open=").append(portOpen(s.port)).append(" exe=").append(c.exe).append("\n");
            }
            System.out.println(sb);
            try {
                Files.createDirectories(baseDir.resolve("logs"));
                Files.write(baseDir.resolve("logs").resolve("launcher-check.txt"), sb.toString().getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) { }
            return;
        }

        SwingUtilities.invokeLater(Launcher::buildUi);
    }
}
