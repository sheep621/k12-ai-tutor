package com.edu.k12tutor.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * ============================================================
 * 全局异常处理器
 * ------------------------------------------------------------
 * 职责:
 *   1. 捕获 BizException 业务异常 -> 返回 R.fail(code, msg)
 *   2. 捕获参数校验异常 -> 提取第一条校验错误信息返回
 *   3. 兜底捕获所有未知异常 -> 记录日志并返回统一错误提示,
 *      保证前端永远收到 {code,msg,data} 结构, 不出现原始 500 页面
 * ============================================================
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 业务异常: Service 层主动抛出, 提示文案直接透传给前端
     */
    @ExceptionHandler(BizException.class)
    public R<Void> handleBiz(BizException e) {
        log.warn("业务异常: {}", e.getMessage());
        return R.fail(e.getCode(), e.getMessage());
    }

    /**
     * 参数校验异常: @Valid 校验不通过时触发
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public R<Void> handleValid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(err -> err.getField() + " " + err.getDefaultMessage())
                .orElse("参数校验失败");
        log.warn("参数校验异常: {}", msg);
        return R.fail(msg);
    }

    /**
     * 兜底异常: 打印完整堆栈便于排查, 前端只收到友好提示
     */
    @ExceptionHandler(Exception.class)
    public R<Void> handleOther(Exception e) {
        log.error("系统异常", e);
        return R.fail(500, "系统繁忙, 请稍后重试");
    }
}
