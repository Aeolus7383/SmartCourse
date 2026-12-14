package cn.smartcourse.exception;

import cn.smartcourse.common.ApiResponse;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiErrors extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(BusinessError.class)
    public ResponseEntity<ApiResponse<?>> business(BusinessError ex) {
        return ResponseEntity.status(ex.status).body(new ApiResponse<>(ex.code, ex.getMessage(), ex.details));
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<?>> integrity(
        org.springframework.dao.DataIntegrityViolationException ex
    ) {
        boolean duplicate = ex instanceof org.springframework.dao.DuplicateKeyException;
        return ResponseEntity.status(409).body(
            new ApiResponse<>(
                duplicate ? "DUPLICATE_CODE" : "RESOURCE_IN_USE",
                duplicate ? "编码、账号或记录重复" : "请检查关联记录、数据范围或历史引用",
                null
            )
        );
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
        Exception ex,
        Object body,
        HttpHeaders headers,
        HttpStatusCode status,
        org.springframework.web.context.request.WebRequest request
    ) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (ex instanceof MethodArgumentNotValidException invalid) {
            invalid
                .getBindingResult()
                .getFieldErrors()
                .forEach(e -> fields.put(e.getField(), e.getDefaultMessage()));
        }
        String code = switch (status.value()) {
            case 401 -> "UNAUTHENTICATED";
            case 404 -> "NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            default -> "VALIDATION_ERROR";
        };
        String message =
            ex instanceof ResponseStatusException reason && reason.getReason() != null
                ? reason.getReason()
                : "请求参数或路径有误";
        return new ResponseEntity<>(
            new ApiResponse<>(code, message, Map.of("fields", fields)),
            headers,
            status
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<?>> unexpected(Exception ex) {
        String id = UUID.randomUUID().toString();
        LOG.error("请求处理失败 traceId={}", id, ex);
        return ResponseEntity.internalServerError().body(
            new ApiResponse<>("INTERNAL_ERROR", "服务暂时不可用", Map.of("traceId", id))
        );
    }
}
