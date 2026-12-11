package com.inno.paymentservice.service;

import com.inno.paymentservice.dto.PaymentRequest;
import com.inno.paymentservice.dto.PaymentResponse;
import com.inno.paymentservice.entity.Payment;
import com.inno.paymentservice.entity.PaymentStatus;
import com.inno.paymentservice.exception.InvalidDateRangeException;
import com.inno.paymentservice.exception.PaymentNotFoundException;
import com.inno.paymentservice.mapper.PaymentMapper;
import com.inno.paymentservice.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Example;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentMapper paymentMapper;

    @Mock
    private PaymentProcessor paymentProcessor;

    @Captor
    private ArgumentCaptor<Example<Payment>> exampleArgumentCaptor;

    @InjectMocks
    private PaymentService paymentService;

    private final LocalDateTime from = LocalDateTime.of(2026, 1, 1, 0, 0);
    private final LocalDateTime to = LocalDateTime.of(2026, 12, 31, 23, 59);

    @Test
    void create_whenValidRequest_savesPendingPaymentAndStartsProcessing() {
        Long userId = 10L;

        PaymentRequest request = new PaymentRequest();

        Payment payment = new Payment();

        Payment saved = new Payment();
        saved.setId("pay-1");

        PaymentResponse expectedResponse = new PaymentResponse();

        when(paymentMapper.toEntity(request)).thenReturn(payment);
        when(paymentRepository.save(payment)).thenReturn(saved);
        when(paymentMapper.toResponse(saved)).thenReturn(expectedResponse);

        LocalDateTime before = LocalDateTime.now();
        PaymentResponse result = paymentService.create(request, userId);
        LocalDateTime after = LocalDateTime.now();

        assertNotNull(result);
        assertSame(expectedResponse, result);

        assertEquals(userId, payment.getUserId());
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertNotNull(payment.getTimestamp());
        assertFalse(payment.getTimestamp().isBefore(before));
        assertFalse(payment.getTimestamp().isAfter(after));

        InOrder inOrder = inOrder(paymentRepository, paymentProcessor);
        inOrder.verify(paymentRepository).save(payment);
        inOrder.verify(paymentProcessor).process("pay-1");

        verify(paymentMapper, times(1)).toEntity(request);
        verify(paymentMapper, times(1)).toResponse(saved);
    }

    @Test
    void getById_whenPaymentExists_returnsResponse() {
        String id = "pay-1";

        Payment payment = new Payment();
        payment.setId(id);

        PaymentResponse expectedResponse = new PaymentResponse();

        when(paymentRepository.findById(id)).thenReturn(Optional.of(payment));
        when(paymentMapper.toResponse(payment)).thenReturn(expectedResponse);

        PaymentResponse result = paymentService.getById(id);

        assertSame(expectedResponse, result);

        verify(paymentRepository, times(1)).findById(id);
        verify(paymentMapper, times(1)).toResponse(payment);
    }

    @Test
    void getById_whenPaymentNotFound_throwsPaymentNotFoundException() {
        String id = "missing";

        when(paymentRepository.findById(id)).thenReturn(Optional.empty());

        PaymentNotFoundException exception = assertThrows(
                PaymentNotFoundException.class,
                () -> paymentService.getById(id));

        assertEquals("Payment not found: missing", exception.getMessage());

        verify(paymentRepository, times(1)).findById(id);
        verifyNoInteractions(paymentMapper);
    }

    @Test
    void search_whenFilterProvided_buildsProbeAndReturnsMappedResponses() {
        Long userId = 10L;
        Long orderId = 100L;
        PaymentStatus status = PaymentStatus.SUCCESS;

        Payment payment1 = new Payment();
        payment1.setId("pay-1");

        Payment payment2 = new Payment();
        payment2.setId("pay-2");

        PaymentResponse response1 = new PaymentResponse();
        PaymentResponse response2 = new PaymentResponse();

        when(paymentRepository.findAll(any(Example.class)))
                .thenReturn(List.of(payment1, payment2));

        when(paymentMapper.toResponse(payment1)).thenReturn(response1);
        when(paymentMapper.toResponse(payment2)).thenReturn(response2);

        List<PaymentResponse> result = paymentService.search(userId, orderId, status);

        assertEquals(2, result.size());
        assertSame(response1, result.get(0));
        assertSame(response2, result.get(1));

        verify(paymentRepository, times(1)).findAll(exampleArgumentCaptor.capture());
        Payment probe = exampleArgumentCaptor.getValue().getProbe();
        assertEquals(userId, probe.getUserId());
        assertEquals(orderId, probe.getOrderId());
        assertEquals(status, probe.getStatus());

        verify(paymentMapper, times(1)).toResponse(payment1);
        verify(paymentMapper, times(1)).toResponse(payment2);
    }

    @Test
    void search_whenNothingFound_returnsEmptyList() {
        when(paymentRepository.findAll(any(Example.class))).thenReturn(List.of());

        List<PaymentResponse> result = paymentService.search(10L, null, null);

        assertNotNull(result);
        assertTrue(result.isEmpty());

        verify(paymentRepository, times(1)).findAll(exampleArgumentCaptor.capture());
        Payment probe = exampleArgumentCaptor.getValue().getProbe();
        assertEquals(10L, probe.getUserId());
        assertNull(probe.getOrderId());
        assertNull(probe.getStatus());

        verifyNoInteractions(paymentMapper);
    }

    @Test
    void sumForUser_whenValidRange_returnsSumFromRepository() {
        Long userId = 10L;

        when(paymentRepository.sumAmountByUserIdAndPeriod(userId, from, to))
                .thenReturn(new BigDecimal("1500.50"));

        BigDecimal result = paymentService.sumForUser(userId, from, to);

        assertEquals(new BigDecimal("1500.50"), result);

        verify(paymentRepository, times(1)).sumAmountByUserIdAndPeriod(userId, from, to);
    }

    @Test
    void sumForUser_whenRepositoryReturnsNull_returnsZero() {
        Long userId = 10L;

        when(paymentRepository.sumAmountByUserIdAndPeriod(userId, from, to)).thenReturn(null);

        BigDecimal result = paymentService.sumForUser(userId, from, to);

        assertEquals(BigDecimal.ZERO, result);

        verify(paymentRepository, times(1)).sumAmountByUserIdAndPeriod(userId, from, to);
    }

    @Test
    void sumForUser_whenFromAfterTo_throwsInvalidDateRangeException() {
        assertThrows(InvalidDateRangeException.class,
                () -> paymentService.sumForUser(10L, to, from));

        verifyNoInteractions(paymentRepository);
    }

    @Test
    void sumForAll_whenValidRange_returnsSumFromRepository() {
        when(paymentRepository.sumAmountByPeriod(from, to)).thenReturn(new BigDecimal("9999.99"));

        BigDecimal result = paymentService.sumForAll(from, to);

        assertEquals(new BigDecimal("9999.99"), result);

        verify(paymentRepository, times(1)).sumAmountByPeriod(from, to);
    }

    @Test
    void sumForAll_whenRepositoryReturnsNull_returnsZero() {
        when(paymentRepository.sumAmountByPeriod(from, to)).thenReturn(null);

        BigDecimal result = paymentService.sumForAll(from, to);

        assertEquals(BigDecimal.ZERO, result);

        verify(paymentRepository, times(1)).sumAmountByPeriod(from, to);
    }

    @Test
    void sumForAll_whenFromAfterTo_throwsInvalidDateRangeException() {
        assertThrows(InvalidDateRangeException.class,
                () -> paymentService.sumForAll(to, from));

        verifyNoInteractions(paymentRepository);
    }
}