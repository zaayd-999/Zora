package com.zora.zora.common.api;

public record ApiResponse<T>(
        T data,
        ApiResponseInfo extras
) {}
