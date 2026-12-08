package com.example.deepseekqa.service;

public record RowResult(
        int index,
        String answer,
        String status,
        String error,
        String model,
        long elapsedMs,
        int promptTokens,
        int completionTokens
) {
}
