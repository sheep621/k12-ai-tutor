package com.edu.k12tutor.common;

/**
 * ============================================================
 * 业务异常
 * ------------------------------------------------------------
 * Service 层校验失败（如用户名重复、资源不存在）时抛出,
 * 由 GlobalExceptionHandler 统一捕获并转换为 R.fail 返回,
 * 避免向前端暴露堆栈信息。
 * ============================================================
 */
public class BizException extends RuntimeException {

    /** 业务错误码, 默认 1 */
    private final int code;

    public BizException(String message) {
        super(message);
        this.code = 1;
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
