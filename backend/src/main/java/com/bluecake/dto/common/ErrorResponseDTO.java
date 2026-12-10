package com.bluecake.dto.common;

/**
 * Uniform error response payload returned across REST endpoints and security handlers.
 */
public class ErrorResponseDTO {

    private Integer status;
    private String message;

    public ErrorResponseDTO() {
    }

    public ErrorResponseDTO(Integer status, String message) {
        this.status = status;
        this.message = message;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
