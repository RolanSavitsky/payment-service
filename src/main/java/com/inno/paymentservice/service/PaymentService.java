package com.inno.paymentservice.service;

import com.inno.paymentservice.dto.PaymentRequest;
import com.inno.paymentservice.dto.PaymentResponse;
import com.inno.paymentservice.entity.Payment;
import com.inno.paymentservice.entity.PaymentStatus;
import com.inno.paymentservice.exception.InvalidDateRangeException;
import com.inno.paymentservice.exception.PaymentNotFoundException;
import com.inno.paymentservice.mapper.PaymentMapper;
import com.inno.paymentservice.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Example;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentMapper paymentMapper;
    private final PaymentProcessor paymentProcessor;

    public PaymentResponse create(PaymentRequest request, Long userId) {
        Payment payment = paymentMapper.toEntity(request);
        payment.setUserId(userId);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setTimestamp(LocalDateTime.now());

        Payment saved = paymentRepository.save(payment);
        paymentProcessor.process(saved.getId());

        return paymentMapper.toResponse(saved);
    }

    public PaymentResponse getById(String id) {
        return paymentRepository.findById(id)
                .map(paymentMapper::toResponse)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found: " + id));
    }

    public List<PaymentResponse> search(Long userId, Long orderId, PaymentStatus status) {
        Payment probe = new Payment();
        probe.setUserId(userId);
        probe.setOrderId(orderId);
        probe.setStatus(status);

        return paymentRepository.findAll(Example.of(probe))
                .stream()
                .map(paymentMapper::toResponse)
                .toList();
    }

    public BigDecimal sumForUser(Long userId, LocalDateTime from, LocalDateTime to) {
        validateRange(from, to);
        return orZero(paymentRepository.sumAmountByUserIdAndPeriod(userId, from, to));
    }

    public BigDecimal sumForAll(LocalDateTime from, LocalDateTime to) {
        validateRange(from, to);
        return orZero(paymentRepository.sumAmountByPeriod(from, to));
    }

    private BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private void validateRange(LocalDateTime from, LocalDateTime to) {
        if (!from.isBefore(to)) {
            throw new InvalidDateRangeException("'from' must not be after 'to'");
        }
    }
}