package com.solar.backend.config;

import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class RestTemplateConfig {

    @Bean
    @org.springframework.context.annotation.Primary
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder
                .connectTimeout(Duration.ofSeconds(5))
                // YOLO on CPU inside Docker can need well over 5 s (first request loads/warms the model)
                .readTimeout(Duration.ofSeconds(60))
                .build();
    }

    @Bean
    public RestTemplate trackingRestTemplate(RestTemplateBuilder builder) {
        return builder
                .connectTimeout(Duration.ofSeconds(5))
                .readTimeout(Duration.ofMinutes(30))
                .build();
    }

    @Bean
    public RestTemplate externalRestTemplate(RestTemplateBuilder builder) {
        return builder
                .connectTimeout(Duration.ofSeconds(8))
                .readTimeout(Duration.ofSeconds(40))
                .build();
    }
}
