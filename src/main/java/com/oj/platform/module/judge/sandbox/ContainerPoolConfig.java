package com.oj.platform.module.judge.sandbox;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Slf4j
@Configuration
@EnableScheduling
@RequiredArgsConstructor
public class ContainerPoolConfig {

    private final ContainerPool containerPool;

    @Value("${judge.docker.pool.enabled:true}")
    private boolean enabled;

    @PostConstruct
    public void init() {
        if (enabled) {
            containerPool.start();
        }
    }

    @PreDestroy
    public void destroy() {
        containerPool.stop();
    }

    @Scheduled(fixedDelayString = "${judge.docker.pool.health-check-interval:60000}",
               initialDelayString = "${judge.docker.pool.health-check-interval:60000}")
    public void healthCheck() {
        if (!enabled) return;
        containerPool.runHealthCheck();
    }
}
