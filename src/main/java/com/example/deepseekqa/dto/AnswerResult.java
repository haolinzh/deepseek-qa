package com.example.deepseekqa.dto;

public record AnswerResult(String content, String model, int promptTokens, int completionTokens) {
}
