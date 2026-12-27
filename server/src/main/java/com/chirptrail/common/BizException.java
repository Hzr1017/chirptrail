package com.chirptrail.common;

/** 业务异常：携带业务状态码，由 ApiServlet 统一转换为 Result.fail(code, message) */
public class BizException extends RuntimeException {
    private final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BizException(String message) {
        this(400, message);
    }

    public int getCode() { return code; }
}
