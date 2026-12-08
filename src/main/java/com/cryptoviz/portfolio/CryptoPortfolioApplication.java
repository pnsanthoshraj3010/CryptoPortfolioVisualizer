package com.cryptoviz.portfolio;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
public class CryptoPortfolioApplication {

    public static void main(String[] args) {
        SpringApplication.run(CryptoPortfolioApplication.class, args);
    }
}
