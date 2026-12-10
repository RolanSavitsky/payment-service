package com.inno.paymentservice.producer;

import com.inno.paymentservice.config.KafkaTopicConfig;
import com.inno.paymentservice.entity.Payment;
import com.inno.paymentservice.event.CreatePaymentEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventProducer {

    private final KafkaTemplate<String, CreatePaymentEvent> kafkaTemplate;

    public void sendCreatePayment(Payment payment) {

        CreatePaymentEvent event = new CreatePaymentEvent(
                payment.getId(),
                payment.getOrderId(),
                payment.getUserId(),
                payment.getStatus()
        );

        kafkaTemplate.send(
                        KafkaTopicConfig.CREATE_PAYMENT_TOPIC,
                        String.valueOf(payment.getOrderId()),
                        event)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        log.error("Failed to send payment event, paymentId={}", payment.getId(), exception);
                    }
                });
    }
}
