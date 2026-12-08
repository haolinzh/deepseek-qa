package com.example.deepseekqa.service;

import com.example.deepseekqa.config.QaProperties;
import com.example.deepseekqa.dto.AnswerResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QaServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void runsBatchAndWritesAnswersToExcel() throws Exception {
        ExcelService excel = new ExcelService();
        DeepseekService deepseek = mock(DeepseekService.class);
        QaProperties props = new QaProperties();
        props.setOutputDir(tempDir.resolve("out").toString());
        props.getText().setQuestionColumn("问题");
        props.setMaxConcurrency(1);
        props.setDelayMs(0);

        Path input = tempDir.resolve("questions.xlsx");
        props.getText().setInputFile(input.toString());
        excel.write(input, List.of("问题", "分类"), List.of(
                List.of("今天天气如何", "闲聊"),
                List.of("", "空问题")
        ));
        when(deepseek.ask(anyString())).thenReturn(new AnswerResult("晴天", "deepseek-chat", 10, 20));

        QaService qa = new QaService(excel, deepseek, props);
        BatchResult result = qa.runTextBatch();

        assertThat(result.total()).isEqualTo(2);
        assertThat(result.succeeded()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);

        ExcelData out = excel.read(Path.of(result.outputFile()), null);
        assertThat(out.header()).contains("答案", "状态", "错误", "模型");
        int answerIdx = out.header().indexOf("答案");
        int statusIdx = out.header().indexOf("状态");

        assertThat(out.rows().get(0).get(answerIdx)).isEqualTo("晴天");
        assertThat(out.rows().get(0).get(statusIdx)).isEqualTo("OK");
        assertThat(out.rows().get(1).get(statusIdx)).isEqualTo("SKIP");

        verify(deepseek).ask("今天天气如何");
    }

    @Test
    void runsImageBatchOverDirectory() throws Exception {
        ExcelService excel = new ExcelService();
        DeepseekService deepseek = mock(DeepseekService.class);
        QaProperties props = new QaProperties();
        props.setOutputDir(tempDir.resolve("out").toString());
        props.getImage().setDir(tempDir.resolve("imgs").toString());
        props.getImage().setPrompt("请描述图片");
        props.setMaxConcurrency(1);
        props.setDelayMs(0);

        Path imgDir = tempDir.resolve("imgs");
        Files.createDirectories(imgDir);
        Files.writeString(imgDir.resolve("a.png"), "not-a-real-png");
        Files.writeString(imgDir.resolve("b.jpg"), "not-a-real-jpg");
        Files.writeString(imgDir.resolve("ignore.txt"), "x");

        when(deepseek.ask(eq("请描述图片"), anyString()))
                .thenReturn(new AnswerResult("图A", "deepseek-flash", 5, 7));

        QaService qa = new QaService(excel, deepseek, props);
        BatchResult result = qa.runImageBatch();

        assertThat(result.total()).isEqualTo(2);
        assertThat(result.succeeded()).isEqualTo(2);
        verify(deepseek, times(2)).ask(eq("请描述图片"), anyString());
    }
}
