package com.moontarot.common.ai;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AI 域配置:只创建一个 JDK HttpClient;不引入 Spring AI 或额外 HTTP 客户端。
 */
@Configuration
@EnableConfigurationProperties(DeepSeekProperties.class)
public class AiConfig {
    @Bean
    org.springframework.context.ApplicationListener<org.springframework.boot.context.event.ApplicationReadyEvent>
            aiRuntimeStatus(DeepSeekProperties properties, org.springframework.core.env.Environment environment) {
        return event -> org.slf4j.LoggerFactory.getLogger(AiConfig.class).info(
                "AI runtime keyPresent={} modelPresent={} worker={} reconciler={} callLimit={} acceptanceSession={}",
                properties.getApiKey() != null && !properties.getApiKey().isBlank(),
                properties.getModel() != null && !properties.getModel().isBlank(),
                environment.getProperty("app.ai.worker.enabled", "false"),
                environment.getProperty("app.ai.reconciler.enabled", "false"),
                environment.getProperty("app.ai.worker.call-limit", "-1"),
                environment.getProperty("app.ai.acceptance.session-id", "-1"));
    }

    @Bean("aiHttpClient")
    HttpClient aiHttpClient(DeepSeekProperties properties) {
        int seconds = Math.max(1, properties.getConnectTimeoutSeconds());
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(seconds))
                .build();
    }
}
