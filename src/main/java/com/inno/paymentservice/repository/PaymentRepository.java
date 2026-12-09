package com.inno.paymentservice.repository;

import com.inno.paymentservice.entity.Payment;
import org.springframework.data.mongodb.repository.Aggregation;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface PaymentRepository extends MongoRepository<Payment, String> {

    @Aggregation(pipeline = {
            "{ $match: { user_id: ?0, status: 'SUCCESS', timestamp: { $gte: ?1, $lt: ?2 } } }",
            "{ $group: { _id: null, total: { $sum: '$payment_amount' } } }"
    })
    BigDecimal sumAmountByUserIdAndPeriod(Long userId, LocalDateTime from, LocalDateTime to);

    @Aggregation(pipeline = {
            "{ $match: { status: 'SUCCESS', timestamp: { $gte: ?0, $lt: ?1 } } }",
            "{ $group: { _id: null, total: { $sum: '$payment_amount' } } }"
    })
    BigDecimal sumAmountByPeriod(LocalDateTime from, LocalDateTime to);
}
