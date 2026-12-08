package com.cryptoviz.portfolio.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class RestClientConfig {

    @Bean
    public RestClient coinGeckoRestClient(
            @Value("${app.coingecko.base-url:https://api.coingecko.com/api/v3}") String baseUrl,
            @Value("${app.coingecko.api-key:}") String apiKey,
            @Value("${app.coingecko.connect-timeout-ms:5000}") int connectTimeoutMs,
            @Value("${app.coingecko.read-timeout-ms:8000}") int readTimeoutMs) {

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory);

        if (apiKey != null && !apiKey.isBlank()) {
            builder.defaultHeader("x-cg-demo-api-key", apiKey.trim());
        }
        return builder.build();
    }
}
