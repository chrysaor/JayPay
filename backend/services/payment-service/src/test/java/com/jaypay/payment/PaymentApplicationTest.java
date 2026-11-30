package com.jaypay.payment;

import com.jaypay.management.ManagementPortContract;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalManagementPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentApplicationTest extends ManagementPortContract {

    @LocalManagementPort
    private int managementPort;

    @Test
    void servesThePayoutStopAsTheGaugeThatTheAlertReads() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + managementPort + "/actuator/prometheus")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());

            assertThat(response.body()).contains("# TYPE jaypay_settlement_payouts_stopped gauge");
        }
    }
}
