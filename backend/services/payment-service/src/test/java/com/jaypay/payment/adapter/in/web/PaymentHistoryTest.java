package com.jaypay.payment.adapter.in.web;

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

@SpringBootTest(properties = "payment.sweep.every=1h")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentHistoryTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate database;

    @DynamicPropertySource
    static void noOtherServices(DynamicPropertyRegistry registry) {
        registry.add("service.membership.url", () -> "http://127.0.0.1:1");
        registry.add("service.money.url", () -> "http://127.0.0.1:1");
        registry.add("spring.kafka.bootstrap-servers", KafkaTestBroker::bootstrapServers);
    }

    @Test
    void aMemberReadsTheirPaymentsNewestFirst() throws Exception {
        long member = newMember();
        long merchant = newMember();
        long paid = payment(member, merchant, "PAID", 3);
        long failed = payment(member, merchant, "FAILED", 2);
        long settled = payment(member, merchant, "SETTLED", 1);
        payment(merchant, member, "PAID", 0);

        mockMvc.perform(get("/payment/history/" + member).header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, String.valueOf(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].paymentId").value(contains((int) settled, (int) failed, (int) paid)))
                .andExpect(jsonPath("$[2].requestMembershipId").value(String.valueOf(member)))
                .andExpect(jsonPath("$[2].franchiseId").value(String.valueOf(merchant)))
                .andExpect(jsonPath("$[2].requestPrice").value(1000))
                .andExpect(jsonPath("$[2].paymentStatus").value("PAID"))
                .andExpect(jsonPath("$[2].requestedAt").value(NOW.minusSeconds(3).toString()));
    }

    @Test
    void listsTheNewestFiftyPayments() throws Exception {
        long member = newMember();
        long merchant = newMember();
        long oldest = payment(member, merchant, "PAID", 51);
        for (int secondsAgo = 50; secondsAgo > 1; secondsAgo--) {
            payment(member, merchant, "PAID", secondsAgo);
        }
        long newest = payment(member, merchant, "PAID", 1);

        mockMvc.perform(get("/payment/history/" + member).header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, String.valueOf(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(50)))
                .andExpect(jsonPath("$[0].paymentId").value((int) newest))
                .andExpect(jsonPath("$[*].paymentId").value(not(hasItem((int) oldest))));
    }

    @Test
    void aMemberDoesNotReadThePaymentsOfAnotherMember() throws Exception {
        long member = newMember();
        payment(member, newMember(), "PAID", 1);

        mockMvc.perform(get("/payment/history/" + member).header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, String.valueOf(newMember())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));
    }

    private static long newMember() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L);
    }

    private long payment(long payer, long merchant, String status, int secondsAgo) {
        Timestamp requestedAt = Timestamp.from(NOW.minusSeconds(secondsAgo));
        return database.queryForObject("""
                        INSERT INTO payment (request_id, request_membership_id, franchise_id, request_price, fee_rate_basis_points, fee, payout,
                                             payment_status, requested_at, approved_at)
                        VALUES (?, ?, ?, 1000, 300, 30, 970, ?, ?, CASE WHEN ? = 'FAILED' THEN NULL ELSE ?::timestamptz END)
                        RETURNING payment_id""",
                Long.class, "history-" + UUID.randomUUID(), payer, merchant, status, requestedAt, status, requestedAt);
    }
}
