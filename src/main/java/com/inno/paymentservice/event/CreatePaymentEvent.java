package com.inno.paymentservice.event;

import com.inno.paymentservice.entity.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreatePaymentEvent {

    private String paymentId;
    private Long orderId;
    private Long userId;
    private PaymentStatus status;
}
