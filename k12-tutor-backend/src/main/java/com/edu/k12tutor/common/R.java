package com.edu.k12tutor.common;

import lombok.Data;

/**
 * ============================================================
 * 统一响应封装类 R
 * ------------------------------------------------------------
 * 后端所有 REST 接口的统一返回结构（契约约定）:
 * <pre>
 * { "code": 0, "msg": "success", "data": ... }
 * </pre>
 * code=0 表示成功, 非 0 表示失败。
 *
 * 使用示例:
 *   return R.ok(data);          // 成功携带数据
 *   return R.fail("错误提示");   // 业务失败
 * ============================================================
 *
 * @param <T> 业务数据类型
 */
@Data
public class R<T> {

    /** 业务状态码: 0=成功, 非0=失败 */
    private int code;

    /** 提示文案 */
    private String msg;

    /** 业务数据载荷（可为对象、数组、null） */
    private T data;

    public R() {
    }

    public R(int code, String msg, T data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    /**
     * 成功，无数据
     */
    public static <T> R<T> ok() {
        return new R<>(0, "success", null);
    }

    /**
     * 成功，携带数据
     */
    public static <T> R<T> ok(T data) {
        return new R<>(0, "success", data);
    }

    /**
     * 业务失败，默认错误码 1
     */
    public static <T> R<T> fail(String msg) {
        return new R<>(1, msg, null);
    }

    /**
     * 业务失败，自定义错误码
     */
    public static <T> R<T> fail(int code, String msg) {
        return new R<>(code, msg, null);
    }
}
