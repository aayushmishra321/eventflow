package com.eventflow.config;

import com.eventflow.domain.Message;
import com.eventflow.service.RetryPolicy;
import java.time.Clock;
import java.time.Duration;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class AsyncConfig {
    private static final Logger LOG = LoggerFactory.getLogger(AsyncConfig.class);

    @Bean
    Clock deliveryClock() {
        return Clock.systemUTC();
    }

    @Bean
    ThreadPoolTaskExecutor emailExecutor() {
        return outboundExecutor("eventflow-email-");
    }

    @Bean
    ThreadPoolTaskExecutor webhookExecutor() {
        return outboundExecutor("eventflow-webhook-");
    }

    private ThreadPoolTaskExecutor outboundExecutor(String prefix) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(256);
        executor.setThreadNamePrefix(prefix);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        return executor;
    }

    @Bean
    BiConsumer<String, Message> emailSender(ObjectProvider<JavaMailSender> mailSenders,
            @Value("${eventflow.mail.from:eventflow@localhost}") String from) {
        return (email, message) -> sendEmail(email, message, mailSenders.getIfAvailable(), from);
    }

    @Bean
    RetryPolicy emailRetryPolicy(@Value("${eventflow.email.max-attempts:5}") int attempts,
            @Value("${eventflow.email.initial-delay:5s}") Duration initialDelay,
            @Value("${eventflow.email.max-delay:5m}") Duration maxDelay) {
        return new RetryPolicy(attempts, initialDelay, maxDelay);
    }

    @Bean
    RetryPolicy realtimeRetryPolicy(@Value("${eventflow.realtime.max-attempts:8}") int attempts,
            @Value("${eventflow.realtime.initial-delay:250ms}") Duration initialDelay,
            @Value("${eventflow.realtime.max-delay:30s}") Duration maxDelay) {
        return new RetryPolicy(attempts, initialDelay, maxDelay);
    }

    @Bean
    RetryPolicy webhookRetryPolicy(@Value("${eventflow.webhook.max-attempts:5}") int attempts,
            @Value("${eventflow.webhook.initial-delay:5s}") Duration initialDelay,
            @Value("${eventflow.webhook.max-delay:5m}") Duration maxDelay) {
        return new RetryPolicy(attempts, initialDelay, maxDelay);
    }

    private void sendEmail(String email, Message message, JavaMailSender sender, String from) {
        if (sender == null) {
            LOG.info("Simulated email for message {} on topic {}", message.getId(), message.getTopicId());
            return;
        }
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo(email);
        mail.setSubject("EventFlow message for topic " + message.getTopicId());
        mail.setText(message.getContent());
        sender.send(mail);
    }
}
