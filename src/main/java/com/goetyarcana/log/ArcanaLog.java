package com.goetyarcana.log;

import com.goetyarcana.GoetyArcanaMod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 结构化日志 + 事件环形缓冲。
 *
 * <p>正式版也包含本类：默认只输出 WARN 及以上，排障时用
 * {@code -Dgoetyarcana.debug=true} 或 {@code /goetyarcana log level debug} 打开。</p>
 *
 * <p>所有输出都带 {@code [ARCA][<分类>]} 前缀，方便在 {@code latest.log} 里 grep；
 * 同时把最近 {@link #CAPACITY} 条写进内存缓冲，供 {@code /goetyarcana log dump} 一次性导出。</p>
 */
public final class ArcanaLog {

    /** 日志分类：排障时按分类过滤。 */
    public enum Cat {
        COMBAT("combat"),
        ARMOR("armor"),
        EXECUTE("execute"),
        HOMING("homing"),
        NETWORK("network"),
        ANIMATION("animation"),
        DEV("dev"),
        MISC("misc");

        public final String id;

        Cat(String id) {
            this.id = id;
        }
    }

    public record Line(long tick, String level, Cat cat, String message) {
        @Override
        public String toString() {
            return "t=" + tick + " [" + level + "][" + cat.id + "] " + message;
        }
    }

    private static final int CAPACITY = 200;
    private static final Deque<Line> RING = new ArrayDeque<>(CAPACITY);
    private static volatile boolean debug = Boolean.getBoolean("goetyarcana.debug");

    private ArcanaLog() {
    }

    public static void setDebug(boolean value) {
        debug = value;
    }

    public static boolean isDebug() {
        return debug;
    }

    public static void debug(Cat cat, String format, Object... args) {
        if (debug) {
            log("DEBUG", cat, format, args);
        } else {
            // 非调试模式也留痕到环形缓冲，避免"打开日志时现场已经过去了"
            remember("DEBUG", cat, format, args);
        }
    }

    public static void info(Cat cat, String format, Object... args) {
        log("INFO", cat, format, args);
    }

    public static void warn(Cat cat, String format, Object... args) {
        log("WARN", cat, format, args);
    }

    /** 最近 {@code count} 条（最多 {@link #CAPACITY}）。 */
    public static List<Line> recent(int count) {
        List<Line> all = new ArrayList<>(RING);
        int from = Math.max(0, all.size() - Math.min(count, CAPACITY));
        return all.subList(from, all.size());
    }

    private static void log(String level, Cat cat, String format, Object... args) {
        String msg = format(format, args);
        rememberLine(level, cat, msg);
        String rendered = "[ARCA][" + cat.id + "] " + msg;
        switch (level) {
            case "WARN" -> GoetyArcanaMod.LOGGER.warn(rendered);
            case "INFO" -> GoetyArcanaMod.LOGGER.info(rendered);
            default -> GoetyArcanaMod.LOGGER.debug(rendered);
        }
    }

    private static void remember(String level, Cat cat, String format, Object... args) {
        rememberLine(level, cat, format(format, args));
    }

    private static void rememberLine(String level, Cat cat, String msg) {
        long tick = -1L;
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level != null) {
                tick = mc.level.getGameTime();
            }
        } catch (Throwable ignored) {
            // 服务端或加载早期没有客户端实例，退化为 -1
        }
        synchronized (RING) {
            if (RING.size() >= CAPACITY) {
                RING.removeFirst();
            }
            RING.addLast(new Line(tick, level, cat, msg));
        }
    }

    private static String format(String format, Object... args) {
        if (args == null || args.length == 0) {
            return format;
        }
        try {
            return String.format(format, args);
        } catch (RuntimeException e) {
            return format + " " + java.util.Arrays.toString(args);
        }
    }
}
