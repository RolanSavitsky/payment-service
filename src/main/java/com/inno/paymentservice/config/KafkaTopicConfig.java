package com.inno.paymentservice.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    public static final String CREATE_PAYMENT_TOPIC = "create_payment";

    @Bean
    public NewTopic createPaymentTopic() {
        return TopicBuilder.name(CREATE_PAYMENT_TOPIC)
                .partitions(1)
                .replicas(1)
                .build();
    }
}
