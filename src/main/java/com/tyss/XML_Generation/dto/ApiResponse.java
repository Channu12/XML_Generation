package com.tyss.XML_Generation.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {
    private int responseCode;
    private T responseObject;
    private int errorCode;
    private String message;
    private String status;

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(200, data, 0, "", "SUCCESS");
    }

    public static <T> ApiResponse<T> error(int errorCode, String message) {
        return new ApiResponse<>(500, null, errorCode, message, "ERROR");
    }

    // getters & setters
}
