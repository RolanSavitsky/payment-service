package com.inno.paymentservice.controller;

import com.inno.paymentservice.dto.PaymentRequest;
import com.inno.paymentservice.dto.PaymentResponse;
import com.inno.paymentservice.dto.PaymentSummaryResponse;
import com.inno.paymentservice.entity.PaymentStatus;
import com.inno.paymentservice.security.AccessChecker;
import com.inno.paymentservice.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final AccessChecker accessChecker;

    @PostMapping
    public ResponseEntity<PaymentResponse> create(@Valid @RequestBody PaymentRequest request) {
        PaymentResponse response = paymentService.create(request, accessChecker.currentUserId());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @PostAuthorize("hasRole('ADMIN') or @accessChecker.isSelf(returnObject.body.userId)")
    @GetMapping("/{id}")
    public ResponseEntity<PaymentResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(paymentService.getById(id));
    }

    @GetMapping
    public ResponseEntity<List<PaymentResponse>> search(@RequestParam(required = false) Long userId,
                                                        @RequestParam(required = false) Long orderId,
                                                        @RequestParam(required = false) PaymentStatus status) {

        Long effectiveUserId = accessChecker.resolveUserFilter(userId);
        return ResponseEntity.ok(paymentService.search(effectiveUserId, orderId, status));
    }

    @PreAuthorize("hasRole('ADMIN') or @accessChecker.isSelf(#userId)")
    @GetMapping("/users/{userId}/summary")
    public ResponseEntity<PaymentSummaryResponse> userSummary(
            @PathVariable Long userId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        BigDecimal total = paymentService.sumForUser(userId, from.atStartOfDay(), to.plusDays(1).atStartOfDay());
        return ResponseEntity.ok(new PaymentSummaryResponse(from, to, total));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/summary")
    public ResponseEntity<PaymentSummaryResponse> totalSummary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        BigDecimal total = paymentService.sumForAll(from.atStartOfDay(), to.plusDays(1).atStartOfDay());
        return ResponseEntity.ok(new PaymentSummaryResponse(from, to, total));
    }
}
