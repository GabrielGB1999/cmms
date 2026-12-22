package com.grash.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.task.DelegatingSecurityContextAsyncTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableAsync
public class AsyncConfig implements AsyncConfigurer {

    @Override
    public Executor getAsyncExecutor() {
        return createExecutor("MyExecutor-", 3, 11);
    }

    // Exports and imports can run for minutes: on the default pool they would hold up notifications.
    @Bean
    public Executor backgroundJobExecutor() {
        return createExecutor("BackgroundJob-", 2, 50);
    }

    private Executor createExecutor(String threadNamePrefix, int threads, int queueCapacity) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(threads);
        executor.setMaxPoolSize(threads);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix(threadNamePrefix);
        executor.initialize();
        // Carry the caller's SecurityContext into @Async methods (NotificationService needs the acting user).
        return new DelegatingSecurityContextAsyncTaskExecutor(executor);
    }
}