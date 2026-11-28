package com.jaypay.money.adapter.in.web;

import com.jaypay.common.customer.SignedInCustomer;
import com.jaypay.common.kafka.KafkaTestBroker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TopUpHistoryTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate database;

    @DynamicPropertySource
    static void noOtherServices(DynamicPropertyRegistry registry) {
        registry.add("service.membership.url", () -> "http://127.0.0.1:1");
        registry.add("service.banking.url", () -> "http://127.0.0.1:1");
        registry.add("spring.kafka.bootstrap-servers", KafkaTestBroker::bootstrapServers);
    }

    @Test
    void aMemberReadsTheirTopUpsNewestFirstAndNoOtherChange() throws Exception {
        long member = newMember();
        String added = change(member, "top-up-" + UUID.randomUUID(), "INCREASE", "SUCCEEDED", null, 6);
        change(member, "payment-" + UUID.randomUUID() + "-decrease", "DECREASE", "SUCCEEDED", null, 5);
        change(member, "remittance-" + UUID.randomUUID() + "-increase", "INCREASE", "SUCCEEDED", null, 4);
        change(member, "remittance-" + UUID.randomUUID() + "-refund", "INCREASE", "SUCCEEDED", "decrease-" + UUID.randomUUID(), 3);
        String failed = change(member, "top-up-" + UUID.randomUUID(), "INCREASE", "FAILED", null, 2);
        change(newMember(), "top-up-" + UUID.randomUUID(), "INCREASE", "SUCCEEDED", null, 1);

        mockMvc.perform(get("/money/top-ups/" + member).header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, String.valueOf(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].requestId").value(contains(failed, added)))
                .andExpect(jsonPath("$[0].status").value("FAILED"))
                .andExpect(jsonPath("$[1].amount").value(1000))
                .andExpect(jsonPath("$[1].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$[1].requestedAt").value(NOW.minusSeconds(6).toString()));
    }

    @Test
    void listsTheNewestFiftyTopUps() throws Exception {
        long member = newMember();
        String oldest = change(member, "top-up-" + UUID.randomUUID(), "INCREASE", "SUCCEEDED", null, 51);
        for (int secondsAgo = 50; secondsAgo > 1; secondsAgo--) {
            change(member, "top-up-" + UUID.randomUUID(), "INCREASE", "SUCCEEDED", null, secondsAgo);
        }
        String newest = change(member, "top-up-" + UUID.randomUUID(), "INCREASE", "SUCCEEDED", null, 1);

        mockMvc.perform(get("/money/top-ups/" + member).header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, String.valueOf(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(50)))
                .andExpect(jsonPath("$[0].requestId").value(newest))
                .andExpect(jsonPath("$[*].requestId").value(not(hasItem(oldest))));
    }

    @Test
    void aMemberDoesNotReadTheTopUpsOfAnotherMember() throws Exception {
        long member = newMember();
        change(member, "top-up-" + UUID.randomUUID(), "INCREASE", "SUCCEEDED", null, 1);

        mockMvc.perform(get("/money/top-ups/" + member).header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, String.valueOf(newMember())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));
    }

    private static long newMember() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L);
    }

    private String change(long member, String requestId, String type, String status, String refundedRequestId, int secondsAgo) {
        database.update("""
                        INSERT INTO wallet_change (request_id, membership_id, change_type, amount, status, requested_at, refunded_request_id)
                        VALUES (?, ?, ?, 1000, ?, ?, ?)""",
                requestId, member, type, status, Timestamp.from(NOW.minusSeconds(secondsAgo)), refundedRequestId);
        return requestId;
    }
}
