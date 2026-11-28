package com.jaypay.remittance.adapter.in.web;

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
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "remittance.sweep.every=1h")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RemittanceHistoryTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate database;

    @DynamicPropertySource
    static void noOtherServices(DynamicPropertyRegistry registry) {
        registry.add("service.membership.url", () -> "http://127.0.0.1:1");
        registry.add("service.money.url", () -> "http://127.0.0.1:1");
        registry.add("service.banking.url", () -> "http://127.0.0.1:1");
        registry.add("spring.kafka.bootstrap-servers", KafkaTestBroker::bootstrapServers);
    }

    @Test
    void aMemberReadsWhatTheySentAndWhatReachedThemNewestFirst() throws Exception {
        long member = newMember();
        long other = newMember();
        String sentToMember = toMember(member, other, "COMPLETED", 5);
        String received = toMember(other, member, "COMPLETED", 4);
        String sentToBank = toBank(member, "FAILED", 3);
        toMember(other, member, "REFUNDED", 2);
        toMember(other, member, "FAILED", 1);

        mockMvc.perform(get("/remittance/" + member).header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, String.valueOf(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].remittanceId").value(contains(sentToBank, received, sentToMember)))
                .andExpect(jsonPath("$[1].fromMembershipId").value(String.valueOf(other)))
                .andExpect(jsonPath("$[1].toMembershipId").value(String.valueOf(member)))
                .andExpect(jsonPath("$[1].amount").value(1000))
                .andExpect(jsonPath("$[1].remittanceStatus").value("COMPLETED"))
                .andExpect(jsonPath("$[1].requestedAt").value(NOW.minusSeconds(4).toString()))
                .andExpect(jsonPath("$[0].toBankName").value("Jay Bank"));
    }

    @Test
    void listsTheNewestFiftyRemittances() throws Exception {
        long member = newMember();
        long other = newMember();
        String oldest = toMember(member, other, "COMPLETED", 51);
        for (int secondsAgo = 50; secondsAgo > 1; secondsAgo--) {
            toMember(member, other, "COMPLETED", secondsAgo);
        }
        String newest = toMember(member, other, "COMPLETED", 1);

        mockMvc.perform(get("/remittance/" + member).header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, String.valueOf(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(50)))
                .andExpect(jsonPath("$[0].remittanceId").value(newest))
                .andExpect(jsonPath("$[*].remittanceId").value(not(hasItem(oldest))));
    }

    @Test
    void aMemberDoesNotReadTheRemittancesOfAnotherMember() throws Exception {
        long member = newMember();
        toMember(member, newMember(), "COMPLETED", 1);

        mockMvc.perform(get("/remittance/" + member).header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, String.valueOf(newMember())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));
    }

    private static long newMember() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L);
    }

    private String toMember(long from, long to, String status, int secondsAgo) {
        return insert(from, "MEMBER", to, null, null, status, secondsAgo);
    }

    private String toBank(long from, String status, int secondsAgo) {
        return insert(from, "BANK_ACCOUNT", null, "Jay Bank", "1002", status, secondsAgo);
    }

    private String insert(long from, String type, Long to, String bankName, String bankAccountNumber, String status, int secondsAgo) {
        UUID remittanceId = UUID.randomUUID();
        Timestamp requestedAt = Timestamp.from(NOW.minusSeconds(secondsAgo));
        database.update("""
                        INSERT INTO remittance (remittance_id, request_id, from_membership_id, remittance_type, to_membership_id, to_bank_name,
                                                to_bank_account_number, amount, remittance_status, requested_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, 1000, ?, ?, ?)""",
                remittanceId, "history-" + remittanceId, from, type, to, bankName, bankAccountNumber, status, requestedAt, requestedAt);
        return remittanceId.toString();
    }
}
