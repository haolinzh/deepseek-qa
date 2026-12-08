package com.example.deepseekqa.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DeepseekRequestTest {

    private final ObjectMapper mapper = new ObjectMapper()
            .setSerializationInclusion(JsonInclude.Include.NON_NULL);

    @Test
    void serializesTextContentAsPlainString() throws Exception {
        DeepseekRequest req = new DeepseekRequest(
                "deepseek-flash",
                List.of(new DeepseekRequest.Message("user", "你好")),
                0.7, false, null);

        String json = mapper.writeValueAsString(req);

        assertThat(json).contains("\"content\":\"你好\"");
    }

    @Test
    void serializesImageContentAsMultimodalArray() throws Exception {
        DeepseekRequest.Message msg = DeepseekRequest.Message.withImage(
                "user", "这张图是什么？", "data:image/png;base64,AAAA");
        DeepseekRequest req = new DeepseekRequest(
                "deepseek-flash", List.of(msg), 0.7, false, null);

        String json = mapper.writeValueAsString(req);

        assertThat(json).contains("\"type\":\"text\"");
        assertThat(json).contains("\"text\":\"这张图是什么？\"");
        assertThat(json).contains("\"type\":\"image_url\"");
        assertThat(json).contains("\"image_url\":{\"url\":\"data:image/png;base64,AAAA\"}");
    }
}
