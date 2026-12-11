package com.inno.paymentservice.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

@AutoConfigureMockMvc
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractIntegrationTest {

    protected static final MongoDBContainer MONGO_CONTAINER =
            new MongoDBContainer(DockerImageName.parse("mongo:7"));

    protected static final KafkaContainer KAFKA_CONTAINER =
            new KafkaContainer(DockerImageName.parse("apache/kafka:3.8.0"));

    protected static final WireMockServer WIREMOCK_SERVER =
            new WireMockServer(WireMockConfiguration.options().dynamicPort());

    static {
        MONGO_CONTAINER.start();
        KAFKA_CONTAINER.start();
        WIREMOCK_SERVER.start();
    }

    @Autowired
    protected MongoTemplate mongoTemplate;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.mongodb.uri", () -> MONGO_CONTAINER.getReplicaSetUrl("test_db"));
        registry.add("spring.kafka.bootstrap-servers", KAFKA_CONTAINER::getBootstrapServers);

        registry.add("random-api.url", () -> WIREMOCK_SERVER.baseUrl()
                + "/integers/?num=1&min=1&max=100&col=1&base=10&format=plain&rnd=new");

        registry.add("auth.jwks-uri", () -> WIREMOCK_SERVER.baseUrl() + "/.well-known/jwks.json");
    }

    @BeforeEach
    void resetWireMock() {
        WIREMOCK_SERVER.resetAll();
        mongoTemplate.getCollectionNames()
                .forEach(name -> mongoTemplate.getCollection(name).deleteMany(new Document()));
    }

    protected static RequestPostProcessor userJwt(long userId) {
        return jwt()
                .jwt(jwt -> jwt.claim("userId", userId))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    protected static RequestPostProcessor adminJwt(long userId) {
        return jwt()
                .jwt(jwt -> jwt.claim("userId", userId))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}
