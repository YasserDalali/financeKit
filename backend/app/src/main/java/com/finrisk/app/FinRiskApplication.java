package com.finrisk.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.finrisk")
public class FinRiskApplication {
    public static void main(String[] args) {
        SpringApplication.run(FinRiskApplication.class, args);
    }
}
