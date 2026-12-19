package com.paisasync.api;

import java.util.UUID;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class JsonRestoreTestcontainersTest extends AbstractJsonRestoreIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0");

    @DynamicPropertySource
    static void testProps(DynamicPropertyRegistry registry) {
        String ephemeral = UUID.randomUUID() + "-" + UUID.randomUUID();
        registry.add("paisasync.import.preview-token-secret", () -> ephemeral);
    }
}
