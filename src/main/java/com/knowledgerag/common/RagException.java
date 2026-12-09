package com.knowledgerag.common;

import org.springframework.http.HttpStatus;

/**
 * 业务错误。API 层按 {@link #status()} 转成 HTTP 响应，消息给调用方看，不带密钥。
 */
public class RagException extends RuntimeException {

    private final HttpStatus status;

    public RagException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    public static RagException badRequest(String message) {
        return new RagException(HttpStatus.BAD_REQUEST, message);
    }

    public static RagException notFound(String message) {
        return new RagException(HttpStatus.NOT_FOUND, message);
    }

    public static RagException upstream(String message) {
        return new RagException(HttpStatus.BAD_GATEWAY, message);
    }
}
