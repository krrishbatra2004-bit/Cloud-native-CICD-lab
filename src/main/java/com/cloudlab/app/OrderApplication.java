package com.cloudlab.app;

import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stateless order microservice exposing operational status and Kubernetes health probe endpoints.
 */
@SpringBootApplication
@RestController
public class OrderApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderApplication.class, args);
    }

    /**
     * Returns the current service status and version injected via APP_VERSION.
     */
    @GetMapping("/api/v1/status")
    public Map<String, String> getStatus() {
        String version = System.getenv().getOrDefault("APP_VERSION", "1.0.0-local");
        return Map.of(
                "service", "order-service",
                "status", "OPERATIONAL",
                "version", version
        );
    }

    /**
     * Lightweight readiness and liveness probe endpoint.
     */
    @GetMapping("/healthz")
    public Map<String, String> healthz() {
        return Map.of("probe", "READY");
    }
}
