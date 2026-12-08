package com.example.deepseekqa.service;

import java.util.List;

public record SheetData(String sheetName, List<String> header, List<List<String>> rows) {
}
