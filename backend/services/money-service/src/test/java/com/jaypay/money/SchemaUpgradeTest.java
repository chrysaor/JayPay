package com.jaypay.money;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jaypay.schema.SchemaUpgradeContract;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SchemaUpgradeTest extends SchemaUpgradeContract {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void aWalletThatTheLastReleaseFilledOpensTheLedgerWithItsBalanceInTheBank() throws Exception {
        JsonNode reconciliation = new ObjectMapper().readTree(mockMvc.perform(get("/ledger/reconciliation"))
                .andReturn().getResponse().getContentAsString());

        assertThat(List.of("bank", "wallets", "walletBalances", "difference", "mismatchedWalletCount"))
                .extracting(account -> reconciliation.path(account).asLong(-1))
                .containsExactly(1000L, 1000L, 1000L, 0L, 0L);
    }

    @Override
    protected List<String> enumColumns() {
        return List.of("wallet_change.change_type", "wallet_change.status");
    }

    @Override
    protected List<String> checksThatStay() {
        return List.of("wallet_balance_not_negative", "ledger_line_amount_not_zero");
    }
}
