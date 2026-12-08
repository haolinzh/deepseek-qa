package com.example.deepseekqa.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeepseekResponseTest {

    @Test
    void deserializesSnakeCaseFields() throws Exception {
        String json = """
                {
                  "id": "chatcmpl-123",
                  "model": "deepseek-chat",
                  "choices": [
                    {"index": 0, "message": {"role": "assistant", "content": "你好"}, "finish_reason": "stop"}
                  ],
                  "usage": {"prompt_tokens": 10, "completion_tokens": 20, "total_tokens": 30}
                }
                """;

        DeepseekResponse resp = new ObjectMapper().readValue(json, DeepseekResponse.class);

        assertThat(resp.choices()).hasSize(1);
        assertThat(resp.choices().get(0).message().content()).isEqualTo("你好");
        assertThat(resp.choices().get(0).finishReason()).isEqualTo("stop");
        assertThat(resp.usage().promptTokens()).isEqualTo(10);
        assertThat(resp.usage().completionTokens()).isEqualTo(20);
        assertThat(resp.usage().totalTokens()).isEqualTo(30);
    }
}
