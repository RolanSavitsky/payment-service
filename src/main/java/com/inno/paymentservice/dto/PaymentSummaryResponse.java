package com.inno.paymentservice.dto;


import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PaymentSummaryResponse {

    private LocalDate from;
    private LocalDate to;
    private BigDecimal totalAmount;
}
