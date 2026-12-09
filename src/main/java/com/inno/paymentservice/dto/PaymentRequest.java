package com.inno.paymentservice.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
public class PaymentRequest {

    @NotNull
    @Positive
    private Long orderId;

    @NotNull
    @Positive
    @Digits(integer = 10, fraction = 2)
    private BigDecimal paymentAmount;
}
