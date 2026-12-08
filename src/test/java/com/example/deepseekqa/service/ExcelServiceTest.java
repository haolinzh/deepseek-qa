package com.example.deepseekqa.service;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExcelServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void roundTripPreservesHeaderAndRows() throws Exception {
        ExcelService svc = new ExcelService();
        Path file = tempDir.resolve("test.xlsx");

        svc.write(file, List.of("问题", "分类"), List.of(
                List.of("今天天气如何", "闲聊"),
                List.of("1+1等于几", "数学")
        ));

        ExcelData data = svc.read(file, null);
        assertThat(data.header()).containsExactly("问题", "分类");
        assertThat(data.rows()).hasSize(2);
        assertThat(data.rows().get(0)).containsExactly("今天天气如何", "闲聊");
        assertThat(data.rows().get(1)).containsExactly("1+1等于几", "数学");
    }

    @Test
    void padsRowsShorterThanHeader() throws Exception {
        ExcelService svc = new ExcelService();
        Path file = tempDir.resolve("padded.xlsx");

        svc.write(file, List.of("问题", "分类", "备注"), List.of(
                List.of("只有问题")
        ));

        ExcelData data = svc.read(file, null);
        assertThat(data.header()).containsExactly("问题", "分类", "备注");
        assertThat(data.rows().get(0)).containsExactly("只有问题", "", "");
    }

    @Test
    void readsSpecificSheetByName() throws Exception {
        ExcelService svc = new ExcelService();
        Path file = tempDir.resolve("multi.xlsx");

        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet s1 = wb.createSheet("问题集A");
            s1.createRow(0).createCell(0).setCellValue("A列");
            s1.createRow(1).createCell(0).setCellValue("A1");

            Sheet s2 = wb.createSheet("问题集B");
            Row h2 = s2.createRow(0);
            h2.createCell(0).setCellValue("问题");
            h2.createCell(1).setCellValue("分类");
            Row r2 = s2.createRow(1);
            r2.createCell(0).setCellValue("B的问题");
            r2.createCell(1).setCellValue("B分类");

            try (OutputStream os = Files.newOutputStream(file)) {
                wb.write(os);
            }
        }

        ExcelData data = svc.read(file, "问题集B");
        assertThat(data.header()).containsExactly("问题", "分类");
        assertThat(data.rows()).hasSize(1);
        assertThat(data.rows().get(0)).containsExactly("B的问题", "B分类");
    }

    @Test
    void throwsWhenSheetNotFound() throws Exception {
        ExcelService svc = new ExcelService();
        Path file = tempDir.resolve("single.xlsx");
        svc.write(file, List.of("问题"), List.of(List.of("x")));

        assertThatThrownBy(() -> svc.read(file, "不存在"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("找不到 sheet「不存在」");
    }
}
