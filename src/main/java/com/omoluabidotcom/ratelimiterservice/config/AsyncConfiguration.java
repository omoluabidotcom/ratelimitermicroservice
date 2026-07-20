package com.omoluabidotcom.ratelimiterservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableAsync
public class AsyncConfiguration {

    @Bean(name = "approvedRequestPublisherExecutor")
    public Executor approvedRequestPublisherExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(32);  // More threads for higher throughput
        executor.setMaxPoolSize(256);  // Much higher max pool size
        executor.setQueueCapacity(50_000);  // Larger queue to handle bursts
        executor.setThreadNamePrefix("approved-request-publisher-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.setAwaitTerminationSeconds(1);  // Short wait on shutdown
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());  // Fall back to caller thread
        executor.initialize();
        return executor;
    }
}

