package com.beatbound.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Response envelope matching the Node app: { success, count?, data?, error? }.
 * Paged lists add { page, size, hasNext }; count is the number of items on this page.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(boolean success, Integer count, T data, String error,
        Integer page, Integer size, Boolean hasNext) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, null, data, null, null, null, null);
    }

    public static ApiResponse<List<SongDto>> page(SongPage page) {
        return new ApiResponse<>(true, page.items().size(), page.items(), null,
                page.page(), page.size(), page.hasNext());
    }

    public static ApiResponse<Void> error(String message) {
        return new ApiResponse<>(false, null, null, message, null, null, null);
    }
}
