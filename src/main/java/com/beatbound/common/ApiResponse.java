package com.beatbound.common;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Response envelope matching the Node app: { success, count?, data?, error? }. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(boolean success, Integer count, T data, String error) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, null, data, null);
    }

    public static <T> ApiResponse<List<T>> list(List<T> data) {
        return new ApiResponse<>(true, data.size(), data, null);
    }

    public static ApiResponse<Void> error(String message) {
        return new ApiResponse<>(false, null, null, message);
    }
}
