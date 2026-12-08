package com.example.deepseekqa;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DeepseekQaApplication {

    public static void main(String[] args) {
        SpringApplication.run(DeepseekQaApplication.class, args);
    }
}
