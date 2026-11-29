package com.jaypay.remittance;

import com.github.dockerjava.api.DockerClient;
import com.jaypay.common.customer.SignedInCustomer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "remittance.sweep.every=1h")
@ActiveProfiles("test")
class FirstRequestTest {

    private static final Duration WELL_UNDER_EVERY_KAFKA_TIMEOUT = Duration.ofSeconds(3);

    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0");

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void kafka(DynamicPropertyRegistry registry) {
        KAFKA.start();
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @Test
    void answersTheFirstRequestAfterAStartWithoutWaitingForKafka() throws Exception {
        DockerClient docker = KAFKA.getDockerClient();
        docker.pauseContainerCmd(KAFKA.getContainerId()).exec();
        try {
            Instant start = Instant.now();
            HttpResponse<String> response = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/remittance/42"))
                            .header(SignedInCustomer.SITE_HEADER, "true")
                            .header(SignedInCustomer.MEMBER_HEADER, "42")
                            .timeout(Duration.ofMinutes(2))
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            Duration took = Duration.between(start, Instant.now());

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(took).isLessThan(WELL_UNDER_EVERY_KAFKA_TIMEOUT);
        } finally {
            docker.unpauseContainerCmd(KAFKA.getContainerId()).exec();
        }
    }
}
