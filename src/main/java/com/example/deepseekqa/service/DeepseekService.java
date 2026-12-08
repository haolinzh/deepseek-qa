package com.example.deepseekqa.service;

import com.example.deepseekqa.config.DeepseekProperties;
import com.example.deepseekqa.dto.AnswerResult;
import com.example.deepseekqa.dto.DeepseekRequest;
import com.example.deepseekqa.dto.DeepseekResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.List;

@Service
public class DeepseekService {

    private final DeepseekProperties props;
    private final RestClient restClient;

    public DeepseekService(DeepseekProperties props, RestClient.Builder builder) {
        this.props = props;
        this.restClient = builder
                .baseUrl(props.getBaseUrl())
                .defaultHeader("Authorization", "Bearer " + props.getApiKey())
                .build();
    }

    public AnswerResult ask(String question) {
        return ask(question, null);
    }

    public AnswerResult ask(String question, String imageDataUrl) {
        List<DeepseekRequest.Message> messages = new ArrayList<>();
        if (props.getSystemPrompt() != null && !props.getSystemPrompt().isBlank()) {
            messages.add(new DeepseekRequest.Message("system", props.getSystemPrompt()));
        }
        if (imageDataUrl != null && !imageDataUrl.isBlank()) {
            messages.add(DeepseekRequest.Message.withImage("user", question, imageDataUrl));
        } else {
            messages.add(new DeepseekRequest.Message("user", question));
        }

        String effort = props.getReasoningEffort();
        String effortOrNull = (effort == null || effort.isBlank()) ? null : effort.trim();
        DeepseekRequest request = new DeepseekRequest(props.getModel(), messages, props.getTemperature(), false, effortOrNull);

        int attempt = 0;
        while (true) {
            try {
                DeepseekResponse resp = restClient.post()
                        .uri("/chat/completions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve()
                        .body(DeepseekResponse.class);
                return extract(resp);
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                if ((status == 429 || status >= 500) && attempt < props.getMaxRetries()) {
                    sleep(backoffMillis(attempt));
                    attempt++;
                    continue;
                }
                throw new RuntimeException("DeepSeek 调用失败 (HTTP " + status + "): " + e.getResponseBodyAsString(), e);
            }
        }
    }

    private AnswerResult extract(DeepseekResponse resp) {
        String content = "";
        if (resp.choices() != null && !resp.choices().isEmpty() && resp.choices().get(0).message() != null) {
            content = resp.choices().get(0).message().content();
        }
        int prompt = 0;
        int completion = 0;
        if (resp.usage() != null) {
            prompt = resp.usage().promptTokens();
            completion = resp.usage().completionTokens();
        }
        String model = resp.model() != null ? resp.model() : props.getModel();
        return new AnswerResult(content == null ? "" : content, model, prompt, completion);
    }

    private long backoffMillis(int attempt) {
        long base = 2000L << Math.min(attempt, 3);
        return Math.min(base, 16000L);
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
