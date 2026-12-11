package com.inno.paymentservice.integration;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.inno.paymentservice.config.KafkaTopicConfig;
import com.inno.paymentservice.dto.PaymentRequest;
import com.inno.paymentservice.dto.PaymentResponse;
import com.inno.paymentservice.entity.Payment;
import com.inno.paymentservice.entity.PaymentStatus;
import com.inno.paymentservice.event.CreatePaymentEvent;
import com.inno.paymentservice.repository.PaymentRepository;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


public class PaymentIntegrationTest extends AbstractIntegrationTest {

    private static final String RANDOM_PATH = "/integers/";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentRepository paymentRepository;

    @Test
    void create_whenRandomIsEven_returnsAcceptedThenSetsSuccessAndPublishesEvent() throws Exception {
        stubRandom(200, "2");

        PaymentResponse response = createPayment(10L, 100L, "250.50");

        assertThat(response.getId()).isNotBlank();
        assertThat(response.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(response.getUserId()).isEqualTo(10L);
        assertThat(response.getOrderId()).isEqualTo(100L);

        awaitStatus(response.getId(), PaymentStatus.SUCCESS);

        Payment fromDb = paymentRepository.findById(response.getId()).orElseThrow();
        assertThat(fromDb.getUserId()).isEqualTo(10L);
        assertThat(fromDb.getOrderId()).isEqualTo(100L);
        assertThat(fromDb.getPaymentAmount()).isEqualByComparingTo("250.50");
        assertThat(fromDb.getTimestamp()).isNotNull();

        CreatePaymentEvent event = awaitEvent(response.getId());
        assertThat(event.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(event.getOrderId()).isEqualTo(100L);
        assertThat(event.getUserId()).isEqualTo(10L);

        WIREMOCK_SERVER.verify(1, getRequestedFor(urlPathEqualTo(RANDOM_PATH)));
    }

    @Test
    void create_whenRandomIsOdd_setsFailedAndPublishesEvent() throws Exception {
        stubRandom(200, "7");

        PaymentResponse response = createPayment(10L, 101L, "100.10");

        awaitStatus(response.getId(), PaymentStatus.FAILED);

        CreatePaymentEvent event = awaitEvent(response.getId());
        assertThat(event.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(event.getOrderId()).isEqualTo(101L);
    }

    @Test
    void create_whenRandomApiFails_setsFailedAndPublishedEvent() throws Exception {
        stubRandom(500, "");

        PaymentResponse response = createPayment(10L, 102L, "100.00");

        awaitStatus(response.getId(), PaymentStatus.FAILED);

        CreatePaymentEvent event = awaitEvent(response.getId());
        assertThat(event.getStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void create_whenRandomApiReturnsGarbage_setsFailed() throws Exception {
        stubRandom(200, "not-a-number");

        PaymentResponse response = createPayment(10L, 103L, "100.00");

        awaitStatus(response.getId(), PaymentStatus.FAILED);
    }

    @Test
    void create_whenAmountIsNegative_returnsBadRequestAndDoesNotSave() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .with(userJwt(10L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(paymentRequest(100L, "-5.00"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(paymentRepository.count()).isZero();
        WIREMOCK_SERVER.verify(0, getRequestedFor(urlPathEqualTo(RANDOM_PATH)));
    }

    @Test
    void create_whenNotAuthenticated_returnsUnauthorizedAndDoesNotSave() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(paymentRequest(100L, "100.00"))))
                .andExpect(status().isUnauthorized());

        assertThat(paymentRepository.count()).isZero();
    }

    @Test
    void getById_whenOwnPayment_returnsPayment() throws Exception {
        Payment payment = savePayment(10L, 100L, PaymentStatus.SUCCESS, "250.50", LocalDateTime.now());

        mockMvc.perform(get("/api/payments/" + payment.getId())
                        .with(userJwt(10L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(payment.getId()))
                .andExpect(jsonPath("$.userId").value(10))
                .andExpect(jsonPath("$.orderId").value(100))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.paymentAmount").value(250.5));
    }

    @Test
    void getById_whenPaymentBelongsToAnotherUser_returnsForbidden() throws Exception {
        Payment payment = savePayment(20L, 100L, PaymentStatus.SUCCESS, "100.00", LocalDateTime.now());

        mockMvc.perform(get("/api/payments/" + payment.getId())
                        .with(userJwt(10L)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getById_whenAdmin_returnsAnyPayment() throws Exception {
        Payment payment = savePayment(20L, 100L, PaymentStatus.SUCCESS, "100.00", LocalDateTime.now());

        mockMvc.perform(get("/api/payments/" + payment.getId())
                        .with(adminJwt(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(20));
    }

    @Test
    void getById_whenNotFound_returnsNotFound() throws Exception {
        mockMvc.perform(get("/api/payments/unknown-id")
                        .with(userJwt(10L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Payment not found: unknown-id"));
    }

    @Test
    void search_asUser_returnsOnlyOwnPayments() throws Exception {
        savePayment(10L, 100L, PaymentStatus.SUCCESS, "10.00", LocalDateTime.now());
        savePayment(10L, 101L, PaymentStatus.FAILED, "20.00", LocalDateTime.now());
        savePayment(20L, 102L, PaymentStatus.SUCCESS, "30.00", LocalDateTime.now());

        mockMvc.perform(get("/api/payments").with(userJwt(10L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void search_asUserWithForeignUserIdParam_ignoresParamAndReturnsOwn() throws Exception {
        savePayment(10L, 100L, PaymentStatus.SUCCESS, "10.00", LocalDateTime.now());
        savePayment(20L, 101L, PaymentStatus.SUCCESS, "20.00", LocalDateTime.now());

        mockMvc.perform(get("/api/payments")
                        .with(userJwt(10L))
                        .param("userId", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(10));
    }

    @Test
    void search_asAdminWithoutFilters_returnsAllPayments() throws Exception {
        savePayment(10L, 100L, PaymentStatus.SUCCESS, "10.00", LocalDateTime.now());
        savePayment(20L, 101L, PaymentStatus.FAILED, "20.00", LocalDateTime.now());

        mockMvc.perform(get("/api/payments").with(adminJwt(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void search_asAdminWithFilters_returnsMatchingPayments() throws Exception {
        savePayment(10L, 100L, PaymentStatus.SUCCESS, "10.00", LocalDateTime.now());
        savePayment(10L, 101L, PaymentStatus.FAILED, "20.00", LocalDateTime.now());
        savePayment(20L, 100L, PaymentStatus.SUCCESS, "30.00", LocalDateTime.now());

        mockMvc.perform(get("/api/payments")
                        .with(adminJwt(1L))
                        .param("userId", "10")
                        .param("status", "FAILED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].orderId").value(101))
                .andExpect(jsonPath("$[0].status").value("FAILED"));

        mockMvc.perform(get("/api/payments")
                        .with(adminJwt(1L))
                        .param("orderId", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].userId", containsInAnyOrder(10, 20)));
    }

    @Test
    void userSummary_whenOwn_sumsOnlySuccessInsideRange() throws Exception {
        seedPaymentsForSummary();

        mockMvc.perform(get("/api/payments/users/10/summary")
                        .with(userJwt(10L))
                        .param("from", "2026-12-05")
                        .param("to", "2026-12-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(350.5));
    }

    @Test
    void userSummary_whenNoPaymentsInRange_returnsZero() throws Exception {
        seedPaymentsForSummary();

        mockMvc.perform(get("/api/payments/users/10/summary")
                        .with(userJwt(10L))
                        .param("from", "2026-01-01")
                        .param("to", "2026-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(0));
    }

    @Test
    void userSummary_whenAnotherUser_returnsForbidden() throws Exception {
        mockMvc.perform(get("/api/payments/users/20/summary")
                        .with(userJwt(10L))
                        .param("from", "2026-12-05")
                        .param("to", "2026-12-10"))
                .andExpect(status().isForbidden());
    }

    @Test
    void userSummary_whenAdmin_returnsSummaryOfAnyUser() throws Exception {
        seedPaymentsForSummary();

        mockMvc.perform(get("/api/payments/users/20/summary")
                        .with(adminJwt(1L))
                        .param("from", "2026-12-05")
                        .param("to", "2026-12-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(1000));
    }

    @Test
    void userSummary_whenFromAfterTo_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/payments/users/10/summary")
                        .with(userJwt(10L))
                        .param("from", "2026-12-11")
                        .param("to", "2026-12-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("'from' must not be after 'to'"));
    }

    @Test
    void totalSummary_asAdmin_sumsSuccessPaymentsOfAllUsers() throws Exception {
        seedPaymentsForSummary();

        mockMvc.perform(get("/api/payments/summary")
                        .with(adminJwt(1L))
                        .param("from", "2026-12-05")
                        .param("to", "2026-12-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(1350.5));
    }

    @Test
    void totalSummary_asUser_returnsForbidden() throws Exception {
        mockMvc.perform(get("/api/payments/summary")
                        .with(userJwt(10L))
                        .param("from", "2026-12-05")
                        .param("to", "2026-12-10"))
                .andExpect(status().isForbidden());
    }

    private void seedPaymentsForSummary() {
        savePayment(10L, 1L, PaymentStatus.SUCCESS, "100.50", LocalDateTime.of(2026, 12, 5, 12, 0));
        savePayment(10L, 2L, PaymentStatus.SUCCESS, "250.00", LocalDateTime.of(2026, 12, 10, 23, 30));
        savePayment(10L, 3L, PaymentStatus.FAILED, "999.00", LocalDateTime.of(2026, 12, 6, 12, 0));
        savePayment(10L, 4L, PaymentStatus.PENDING, "888.00", LocalDateTime.of(2026, 12, 7, 12, 0));
        savePayment(10L, 5L, PaymentStatus.SUCCESS, "500.00", LocalDateTime.of(2026, 12, 11, 0, 0));
        savePayment(10L, 6L, PaymentStatus.SUCCESS, "300.00", LocalDateTime.of(2026, 12, 4, 23, 59));
        savePayment(20L, 7L, PaymentStatus.SUCCESS, "1000.00", LocalDateTime.of(2026, 12, 6, 12, 0));
    }

    private Payment savePayment(Long userId, Long orderId, PaymentStatus status,
                                String amount, LocalDateTime timestamp) {
        Payment payment = new Payment();
        payment.setUserId(userId);
        payment.setOrderId(orderId);
        payment.setStatus(status);
        payment.setPaymentAmount(new BigDecimal(amount));
        payment.setTimestamp(timestamp);
        return paymentRepository.save(payment);
    }

    private PaymentResponse createPayment(Long userId, Long orderId, String amount) throws Exception {
        String body = mockMvc.perform(post("/api/payments")
                        .with(userJwt(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(paymentRequest(orderId, amount))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").exists())
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readValue(body, PaymentResponse.class);
    }

    private PaymentRequest paymentRequest(Long orderId, String amount) {
        PaymentRequest request = new PaymentRequest();
        request.setOrderId(orderId);
        request.setPaymentAmount(new BigDecimal(amount));
        return request;
    }

    private void stubRandom(int httpStatus, String body) {
        WIREMOCK_SERVER.stubFor(WireMock.get(urlPathEqualTo(RANDOM_PATH))
                .willReturn(aResponse()
                        .withStatus(httpStatus)
                        .withHeader("Content-Type", "text/plain")
                        .withBody(body)));
    }

    private void awaitStatus(String paymentId, PaymentStatus expected) {
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(paymentRepository.findById(paymentId))
                        .get()
                        .extracting(Payment::getStatus)
                        .isEqualTo(expected));
    }

    private CreatePaymentEvent awaitEvent(String paymentId) {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA_CONTAINER.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(KafkaTopicConfig.CREATE_PAYMENT_TOPIC));

            long deadline = System.currentTimeMillis() + 15_000;
            while (System.currentTimeMillis() < deadline) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    CreatePaymentEvent event = objectMapper.readValue(record.value(), CreatePaymentEvent.class);
                    if (paymentId.equals(event.getPaymentId())) {
                        return event;
                    }
                }
            }
        }
        throw new AssertionError("No Kafka event received for paymentId=" + paymentId);
    }
}
