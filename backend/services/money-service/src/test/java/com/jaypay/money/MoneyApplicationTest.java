package com.jaypay.money;

import com.jaypay.management.ManagementPortContract;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalManagementPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MoneyApplicationTest extends ManagementPortContract {

    private static final List<String> LEDGER_SERIES = List.of(
            "# TYPE jaypay_ledger_difference gauge",
            "# TYPE jaypay_ledger_unbalanced_entries gauge",
            "# TYPE jaypay_ledger_mismatched_wallets gauge",
            "# TYPE jaypay_ledger_reconciled_timestamp_seconds gauge",
            "jaypay_ledger_clearing_oldest_item_age_seconds{account=\"DIRECT_TOP_UP_CLEARING\"",
            "jaypay_ledger_clearing_oldest_item_age_seconds{account=\"BANK_TRANSFER_CLEARING\"");

    @LocalManagementPort
    private int managementPort;

    @Test
    void reconcilesTheLedgerOnItsOwnAndServesTheGaugesThatTheAlertsRead() throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
        String metrics = scrape();
        while (!LEDGER_SERIES.stream().allMatch(metrics::contains) && Instant.now().isBefore(deadline)) {
            Thread.sleep(200);
            metrics = scrape();
        }

        assertThat(metrics).contains(LEDGER_SERIES);
    }

    private String scrape() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + managementPort + "/actuator/prometheus")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()).body();
        }
    }
}
