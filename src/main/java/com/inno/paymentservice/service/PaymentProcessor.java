package com.inno.paymentservice.service;

import com.inno.paymentservice.client.RandomNumberClient;
import com.inno.paymentservice.entity.Payment;
import com.inno.paymentservice.entity.PaymentStatus;
import com.inno.paymentservice.producer.PaymentEventProducer;
import com.inno.paymentservice.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PaymentProcessor {

    private final PaymentRepository paymentRepository;
    private final RandomNumberClient randomNumberClient;
    private final PaymentEventProducer paymentEventProducer;

    @Async
    public void process(String paymentId) {
        Payment payment = paymentRepository.findById(paymentId).orElse(null);
        if (payment == null) {
            return;
        }

        PaymentStatus status;
        try {
            int number = randomNumberClient.getRandomNumber();
            status = number % 2 == 0 ? PaymentStatus.SUCCESS : PaymentStatus.FAILED;
        } catch (Exception exception) {
            status = PaymentStatus.FAILED;
        }

        payment.setStatus(status);
        paymentRepository.save(payment);

        paymentEventProducer.sendCreatePayment(payment);
    }
}
