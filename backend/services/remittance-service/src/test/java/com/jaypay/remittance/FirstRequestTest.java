package com.jaypay.remittance;

import com.github.dockerjava.api.DockerClient;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"remittance.sweep.every=1h", "server.address=127.0.0.1"})
@ActiveProfiles("test")
class FirstRequestTest {

    private static final Duration WELL_UNDER_EVERY_KAFKA_TIMEOUT = Duration.ofSeconds(3);

    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0");

    private static final HttpServer MEMBERSHIP_SERVICE_THAT_KNOWS_NOBODY = startMembershipServiceThatKnowsNobody();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void kafkaAndMembershipService(DynamicPropertyRegistry registry) {
        KAFKA.start();
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("service.membership.url", () -> "http://127.0.0.1:" + MEMBERSHIP_SERVICE_THAT_KNOWS_NOBODY.getAddress().getPort());
    }

    @AfterAll
    static void stopMembershipService() {
        MEMBERSHIP_SERVICE_THAT_KNOWS_NOBODY.stop(0);
    }

    @Test
    void answersAFirstRequestThatSendsAFlowStepWithoutWaitingForKafka() throws Exception {
        DockerClient docker = KAFKA.getDockerClient();
        docker.pauseContainerCmd(KAFKA.getContainerId()).exec();
        try {
            Instant start = Instant.now();
            HttpResponse<String> response = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/remittance/request"))
                            .header("Content-Type", "application/json")
                            .timeout(Duration.ofMinutes(2))
                            .POST(HttpRequest.BodyPublishers.ofString("{\"requestId\":\"first-request\",\"fromMembershipId\":\"41\","
                                    + "\"toMembershipId\":\"42\",\"remittanceType\":0,\"amount\":1000}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            Duration took = Duration.between(start, Instant.now());

            assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
            assertThat(response.body()).contains("INVALID_SENDER");
            assertThat(took).isLessThan(WELL_UNDER_EVERY_KAFKA_TIMEOUT);
        } finally {
            docker.unpauseContainerCmd(KAFKA.getContainerId()).exec();
        }
    }

    private static HttpServer startMembershipServiceThatKnowsNobody() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
