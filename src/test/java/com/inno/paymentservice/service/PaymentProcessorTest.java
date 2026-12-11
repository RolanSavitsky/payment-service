package com.inno.paymentservice.service;

import com.inno.paymentservice.client.RandomNumberClient;
import com.inno.paymentservice.entity.Payment;
import com.inno.paymentservice.entity.PaymentStatus;
import com.inno.paymentservice.producer.PaymentEventProducer;
import com.inno.paymentservice.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class PaymentProcessorTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private RandomNumberClient randomNumberClient;

    @Mock
    private PaymentEventProducer paymentEventProducer;

    @InjectMocks
    private PaymentProcessor paymentProcessor;

    @Test
    void process_whenPaymentNotFound_doesNothing() {
        when(paymentRepository.findById("missing")).thenReturn(Optional.empty());

        paymentProcessor.process("missing");

        verify(paymentRepository, times(1)).findById("missing");
        verifyNoMoreInteractions(paymentRepository);
        verifyNoInteractions(randomNumberClient, paymentEventProducer);
    }

    @Test
    void process_whenNumberIsEven_setsSuccessSavesAndSendsEvent() {
        Payment payment = pendingPayment("pay-1");

        when(paymentRepository.findById("pay-1")).thenReturn(Optional.of(payment));
        when(randomNumberClient.getRandomNumber()).thenReturn(2);

        paymentProcessor.process("pay-1");

        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());

        verify(paymentRepository, times(1)).save(payment);
        verify(paymentEventProducer, times(1)).sendCreatePayment(payment);
    }

    @Test
    void process_whenNumberIsOdd_setsFailedSavesAndSendsEvent() {
        Payment payment = pendingPayment("pay-1");

        when(paymentRepository.findById("pay-1")).thenReturn(Optional.of(payment));
        when(randomNumberClient.getRandomNumber()).thenReturn(1);

        paymentProcessor.process("pay-1");

        assertEquals(PaymentStatus.FAILED, payment.getStatus());

        verify(paymentRepository, times(1)).save(payment);
        verify(paymentEventProducer, times(1)).sendCreatePayment(payment);
    }

    @Test
    void process_whenRandomNumberClientFails_setsFailedSavesAndSendsEvent() {
        Payment payment = pendingPayment("pay-1");

        when(paymentRepository.findById("pay-1")).thenReturn(Optional.of(payment));
        when(randomNumberClient.getRandomNumber()).thenThrow(new RuntimeException("random.org unavailable"));

        paymentProcessor.process("pay-1");

        assertEquals(PaymentStatus.FAILED, payment.getStatus());

        verify(paymentRepository, times(1)).save(payment);
        verify(paymentEventProducer, times(1)).sendCreatePayment(payment);
    }

    private Payment pendingPayment(String id) {
        Payment payment = new Payment();
        payment.setId(id);
        payment.setStatus(PaymentStatus.PENDING);
        return payment;
    }
}
