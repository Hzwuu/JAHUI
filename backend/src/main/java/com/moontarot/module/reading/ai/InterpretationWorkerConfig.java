package com.moontarot.module.reading.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Phase 5.3 Worker 调度配置。
 *
 * <p>单实例内使用固定大小线程池 + 信号量限制在途任务数;
 * 真正的并发互斥仍由数据库条件 claim 保证。
 */
@Configuration
@EnableScheduling
public class InterpretationWorkerConfig {

    @Bean("interpretationWorkerExecutor")
    public ThreadPoolTaskExecutor interpretationWorkerExecutor(
            @Value("${app.ai.worker.concurrency:2}") int concurrency) {
        int size = Math.max(1, concurrency);
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(size);
        executor.setMaxPoolSize(size);
        executor.setQueueCapacity(size);
        executor.setThreadNamePrefix("interpretation-worker-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
