package com.eventflow.controller;

import com.eventflow.service.BrokerOverview;
import com.eventflow.messaging.DispatchQueue;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SystemController {
    private final BrokerOverview overview;

    public SystemController(BrokerOverview overview) {
        this.overview = overview;
    }

    @GetMapping("/api/system")
    public BrokerOverview.Snapshot overview() {
        return overview.snapshot();
    }

    @Bean
    HealthIndicator dispatchHealth(DispatchQueue queue) {
        return () -> queue.isAccepting() ? Health.up().build() : Health.down().build();
    }
}
