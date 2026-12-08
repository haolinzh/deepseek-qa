package com.example.deepseekqa.controller;

import com.example.deepseekqa.service.BatchResult;
import com.example.deepseekqa.service.QaService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/qa")
public class QaController {

    private final QaService qaService;

    public QaController(QaService qaService) {
        this.qaService = qaService;
    }

    @GetMapping("/run")
    public BatchResult runText() {
        return qaService.runTextBatch();
    }

    @GetMapping("/run-image")
    public BatchResult runImage() {
        return qaService.runImageBatch();
    }

    @GetMapping("/run-all")
    public BatchResult runAll() {
        return qaService.runAllBatch();
    }
}
