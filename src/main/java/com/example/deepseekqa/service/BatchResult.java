package com.example.deepseekqa.service;

public record BatchResult(String outputFile, int total, int succeeded, int failed) {
}
