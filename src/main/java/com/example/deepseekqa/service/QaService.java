package com.example.deepseekqa.service;

import com.example.deepseekqa.config.QaProperties;
import com.example.deepseekqa.dto.AnswerResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

@Service
public class QaService {

    private static final Logger log = LoggerFactory.getLogger(QaService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");
    private static final List<String> OUT_COLS = List.of(
            "答案", "状态", "错误", "模型", "耗时(ms)", "prompt_tokens", "completion_tokens");

    private final ExcelService excelService;
    private final DeepseekService deepseekService;
    private final QaProperties props;

    public QaService(ExcelService excelService, DeepseekService deepseekService, QaProperties props) {
        this.excelService = excelService;
        this.deepseekService = deepseekService;
        this.props = props;
    }

    public BatchResult runTextBatch() {
        SheetResult r = processTextBatch();
        Path out = writeOut("result", List.of(new SheetData("文本", r.header(), r.rows())));
        return new BatchResult(out.toString(), r.total(), r.succeeded(), r.failed());
    }

    public BatchResult runAllBatch() {
        SheetResult text = processTextBatch();
        SheetResult image = processImageBatch();
        Path out = writeOut("all", List.of(
                new SheetData("文本", text.header(), text.rows()),
                new SheetData("图片", image.header(), image.rows())));
        int total = text.total() + image.total();
        int succeeded = text.succeeded() + image.succeeded();
        int failed = text.failed() + image.failed();
        return new BatchResult(out.toString(), total, succeeded, failed);
    }

    private SheetResult processTextBatch() {
        QaProperties.Text t = props.getText();
        Path in = Paths.get(t.getInputFile());
        String sheetName = t.getSheetName();
        String questionColumn = t.getQuestionColumn();
        log.info("读取输入文件: {}，sheet: {}，问题列: {}",
                in.toAbsolutePath(), sheetName.isBlank() ? "(第一个)" : sheetName, questionColumn);

        ExcelData data;
        try {
            data = excelService.read(in, sheetName);
        } catch (Exception e) {
            throw new RuntimeException("读取 Excel 失败: " + in.toAbsolutePath() + " - " + e.getMessage(), e);
        }
        if (data.rows().isEmpty()) {
            throw new RuntimeException("Excel 中没有数据行: " + in.toAbsolutePath());
        }
        int qIdx = resolveColumn(data.header(), questionColumn, "问题列");

        List<RowResult> results = process(data, qIdx);

        List<String> outHeader = new ArrayList<>(data.header());
        outHeader.addAll(OUT_COLS);
        List<List<String>> outRows = new ArrayList<>();
        int succeeded = 0;
        int failed = 0;
        for (int i = 0; i < data.rows().size(); i++) {
            RowResult r = results.get(i);
            List<String> out = new ArrayList<>(data.rows().get(i));
            out.add(r.answer());
            out.add(r.status());
            out.add(r.error());
            out.add(r.model());
            out.add(String.valueOf(r.elapsedMs()));
            out.add(String.valueOf(r.promptTokens()));
            out.add(String.valueOf(r.completionTokens()));
            outRows.add(out);
            if ("OK".equals(r.status())) {
                succeeded++;
            } else {
                failed++;
            }
        }
        return new SheetResult(outHeader, outRows, data.rows().size(), succeeded, failed);
    }

    public BatchResult runImageBatch() {
        SheetResult r = processImageBatch();
        Path out = writeOut("images", List.of(new SheetData("图片", r.header(), r.rows())));
        return new BatchResult(out.toString(), r.total(), r.succeeded(), r.failed());
    }

    private SheetResult processImageBatch() {
        String dirStr = props.getImage().getDir();
        if (dirStr == null || dirStr.isBlank()) {
            throw new RuntimeException("未配置图片目录 qa.image.dir");
        }
        String prompt = props.getImage().getPrompt();
        if (prompt == null || prompt.isBlank()) {
            throw new RuntimeException("未配置提示词 qa.image.prompt");
        }
        Path dir = Paths.get(dirStr);
        List<Path> images;
        try (Stream<Path> s = Files.list(dir)) {
            images = s.filter(Files::isRegularFile)
                    .filter(this::isImage)
                    .sorted()
                    .toList();
        } catch (Exception e) {
            throw new RuntimeException("读取图片目录失败: " + dir.toAbsolutePath() + " - " + e.getMessage(), e);
        }
        if (images.isEmpty()) {
            throw new RuntimeException("图片目录中没有图片: " + dir.toAbsolutePath());
        }
        log.info("图片目录 {}：共 {} 张图片，提示词: {}", dir.toAbsolutePath(), images.size(), prompt);

        List<ImageResult> results = processImages(images, prompt);

        List<String> outHeader = List.of("文件名", "图片路径", "答案", "状态", "错误", "模型",
                "耗时(ms)", "prompt_tokens", "completion_tokens");
        List<List<String>> outRows = new ArrayList<>();
        int succeeded = 0;
        int failed = 0;
        for (ImageResult r : results) {
            outRows.add(List.of(r.fileName(), r.imagePath(), r.answer(), r.status(), r.error(), r.model(),
                    String.valueOf(r.elapsedMs()), String.valueOf(r.promptTokens()),
                    String.valueOf(r.completionTokens())));
            if ("OK".equals(r.status())) {
                succeeded++;
            } else {
                failed++;
            }
        }
        return new SheetResult(outHeader, outRows, images.size(), succeeded, failed);
    }

    private int resolveColumn(List<String> header, String target, String label) {
        for (int i = 0; i < header.size(); i++) {
            if (header.get(i).equalsIgnoreCase(target.trim())) {
                return i;
            }
        }
        throw new RuntimeException("找不到" + label + "「" + target + "」，可用表头: " + header);
    }

    private List<RowResult> process(ExcelData data, int qIdx) {
        List<List<String>> rows = data.rows();
        int maxConcurrency = props.getMaxConcurrency();
        long delayMs = props.getDelayMs();
        if (maxConcurrency <= 1) {
            List<RowResult> results = new ArrayList<>(rows.size());
            for (int i = 0; i < rows.size(); i++) {
                if (i > 0 && delayMs > 0) {
                    sleep(delayMs);
                }
                RowResult r = processOne(i, rows.get(i), qIdx);
                log.info("第 {}/{} 条：状态={}，耗时={}ms", i + 1, rows.size(), r.status(), r.elapsedMs());
                results.add(r);
            }
            return results;
        }

        ExecutorService pool = Executors.newFixedThreadPool(maxConcurrency);
        try {
            List<Future<RowResult>> futures = new ArrayList<>(rows.size());
            for (int i = 0; i < rows.size(); i++) {
                final int idx = i;
                futures.add(pool.submit(() -> processOne(idx, rows.get(idx), qIdx)));
                if (delayMs > 0) {
                    sleep(delayMs);
                }
            }
            List<RowResult> results = new ArrayList<>(rows.size());
            for (int i = 0; i < futures.size(); i++) {
                RowResult r = futures.get(i).get();
                log.info("第 {}/{} 条：状态={}，耗时={}ms", i + 1, rows.size(), r.status(), r.elapsedMs());
                results.add(r);
            }
            return results;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("批处理被中断", e);
        } catch (ExecutionException e) {
            throw new RuntimeException("批处理执行失败: " + e.getCause().getMessage(), e.getCause());
        } finally {
            pool.shutdownNow();
        }
    }

    private RowResult processOne(int idx, List<String> row, int qIdx) {
        String question = row.size() > qIdx ? row.get(qIdx) : "";
        if (question == null || question.isBlank()) {
            return new RowResult(idx, "", "SKIP", "问题列为空", "", 0, 0, 0);
        }
        long start = System.currentTimeMillis();
        try {
            AnswerResult a = deepseekService.ask(question);
            return new RowResult(idx, a.content(), "OK", "", a.model(),
                    System.currentTimeMillis() - start, a.promptTokens(), a.completionTokens());
        } catch (Exception e) {
            return new RowResult(idx, "", "ERROR", e.getMessage(), "",
                    System.currentTimeMillis() - start, 0, 0);
        }
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String toDataUrl(String path) throws Exception {
        Path p = Paths.get(path);
        byte[] bytes = Files.readAllBytes(p);
        String mime = Files.probeContentType(p);
        if (mime == null || mime.isBlank()) {
            mime = mimeFromExtension(p);
        }
        return "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes);
    }

    private String mimeFromExtension(Path p) {
        String name = p.getFileName().toString().toLowerCase();
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (name.endsWith(".gif")) {
            return "image/gif";
        }
        if (name.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/png";
    }

    private List<ImageResult> processImages(List<Path> images, String prompt) {
        int maxConcurrency = props.getMaxConcurrency();
        long delayMs = props.getDelayMs();
        if (maxConcurrency <= 1) {
            List<ImageResult> results = new ArrayList<>(images.size());
            for (int i = 0; i < images.size(); i++) {
                if (i > 0 && delayMs > 0) {
                    sleep(delayMs);
                }
                ImageResult r = processImage(images.get(i), prompt);
                log.info("第 {}/{} 张：{} 状态={}，耗时={}ms",
                        i + 1, images.size(), r.fileName(), r.status(), r.elapsedMs());
                results.add(r);
            }
            return results;
        }
        ExecutorService pool = Executors.newFixedThreadPool(maxConcurrency);
        try {
            List<Future<ImageResult>> futures = new ArrayList<>(images.size());
            for (int i = 0; i < images.size(); i++) {
                final Path img = images.get(i);
                futures.add(pool.submit(() -> processImage(img, prompt)));
                if (delayMs > 0) {
                    sleep(delayMs);
                }
            }
            List<ImageResult> results = new ArrayList<>(images.size());
            for (int i = 0; i < futures.size(); i++) {
                ImageResult r = futures.get(i).get();
                log.info("第 {}/{} 张：{} 状态={}，耗时={}ms",
                        i + 1, images.size(), r.fileName(), r.status(), r.elapsedMs());
                results.add(r);
            }
            return results;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("批处理被中断", e);
        } catch (ExecutionException e) {
            throw new RuntimeException("批处理执行失败: " + e.getCause().getMessage(), e.getCause());
        } finally {
            pool.shutdownNow();
        }
    }

    private ImageResult processImage(Path img, String prompt) {
        long start = System.currentTimeMillis();
        try {
            String dataUrl = toDataUrl(img.toString());
            AnswerResult a = deepseekService.ask(prompt, dataUrl);
            return new ImageResult(img.getFileName().toString(), img.toString(), a.content(), "OK", "",
                    a.model(), System.currentTimeMillis() - start, a.promptTokens(), a.completionTokens());
        } catch (Exception e) {
            return new ImageResult(img.getFileName().toString(), img.toString(), "", "ERROR", e.getMessage(),
                    "", System.currentTimeMillis() - start, 0, 0);
        }
    }

    private boolean isImage(Path p) {
        String name = p.getFileName().toString().toLowerCase();
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg")
                || name.endsWith(".gif") || name.endsWith(".webp");
    }

    private record ImageResult(String fileName, String imagePath, String answer, String status,
                               String error, String model, long elapsedMs,
                               int promptTokens, int completionTokens) {
    }

    private record SheetResult(List<String> header, List<List<String>> rows,
                               int total, int succeeded, int failed) {
    }

    private Path writeOut(String prefix, List<SheetData> sheets) {
        Path outDir = Paths.get(props.getOutputDir());
        try {
            Files.createDirectories(outDir);
        } catch (Exception e) {
            throw new RuntimeException("创建输出目录失败: " + outDir + " - " + e.getMessage(), e);
        }
        Path out = outDir.resolve(prefix + "_" + LocalDateTime.now().format(TS) + ".xlsx");
        try {
            excelService.writeSheets(out, sheets);
        } catch (Exception e) {
            throw new RuntimeException("写 Excel 失败: " + out + " - " + e.getMessage(), e);
        }
        return out;
    }
}
