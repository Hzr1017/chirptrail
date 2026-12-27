package com.chirptrail.common;

import java.util.concurrent.atomic.AtomicLong;

/** 运行期指标计数器：请求总数、错误数、AI 调用数，用于系统监控页面展示 */
public final class Metrics {
    private Metrics() {}

    public static final long START_TIME = System.currentTimeMillis();
    public static final AtomicLong REQUESTS = new AtomicLong();
    public static final AtomicLong ERRORS = new AtomicLong();
    public static final AtomicLong AI_CALLS = new AtomicLong();
    public static final AtomicLong AI_FALLBACKS = new AtomicLong();
    public static final AtomicLong AUDITS = new AtomicLong();
    public static final AtomicLong OBSERVATIONS = new AtomicLong();

    public static long uptimeSeconds() { return (System.currentTimeMillis() - START_TIME) / 1000; }
}
