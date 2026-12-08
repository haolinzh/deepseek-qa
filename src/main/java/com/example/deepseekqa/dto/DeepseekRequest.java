package com.example.deepseekqa.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record DeepseekRequest(
        String model,
        List<Message> messages,
        double temperature,
        boolean stream,
        @JsonProperty("reasoning_effort") String reasoningEffort
) {

    public record Message(String role, Object content) {
        public static Message withImage(String role, String text, String imageDataUrl) {
            return new Message(role, List.of(
                    new ContentPart("text", text, null),
                    new ContentPart("image_url", null, new ImageUrl(imageDataUrl))
            ));
        }
    }

    public record ContentPart(
            String type,
            String text,
            @JsonProperty("image_url") ImageUrl imageUrl
    ) {}

    public record ImageUrl(String url) {}
}
