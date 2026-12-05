package com.eventflow.config;

import com.eventflow.domain.Message;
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

@Configuration
public class AsyncConfig {
    private static final Logger LOG = LoggerFactory.getLogger(AsyncConfig.class);

    @Bean
    ThreadPoolTaskExecutor emailExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(256);
        executor.setThreadNamePrefix("eventflow-email-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        return executor;
    }

    @Bean
    BiConsumer<String, Message> emailSender(ThreadPoolTaskExecutor emailExecutor,
            ObjectProvider<JavaMailSender> mailSenders,
            @Value("${eventflow.mail.from:eventflow@localhost}") String from) {
        return (email, message) -> {
            try {
                emailExecutor.execute(() -> sendEmail(email, message, mailSenders.getIfAvailable(), from));
            } catch (org.springframework.core.task.TaskRejectedException exception) {
                LOG.warn("Email queue is full or shutting down for message {}", message.getId());
            }
        };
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
        try {
            sender.send(mail);
        } catch (org.springframework.mail.MailException exception) {
            LOG.warn("Email delivery failed for message {}", message.getId(), exception);
        }
    }
}
