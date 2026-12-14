package cn.smartcourse.exception;

import org.springframework.http.HttpStatus;

public class BusinessError extends RuntimeException {

    public final HttpStatus status;
    public final String code;
    public final Object details;

    public BusinessError(HttpStatus status, String code, String message, Object details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details;
    }

    public static BusinessError conflict(String code, String message) {
        return new BusinessError(HttpStatus.CONFLICT, code, message, null);
    }

    public static BusinessError missing() {
        return new BusinessError(HttpStatus.NOT_FOUND, "NOT_FOUND", "记录不存在或无权查看", null);
    }

    public static BusinessError invalid(String message) {
        return new BusinessError(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, null);
    }
}
