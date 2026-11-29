package com.jaypay.payment;

import com.jaypay.payment.application.port.in.ResumeUnconfirmedPaymentsUseCase;
import com.jaypay.schema.SchemaUpgradeContract;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SchemaUpgradeTest extends SchemaUpgradeContract {

    @Autowired
    private JdbcTemplate database;

    @Autowired
    private ResumeUnconfirmedPaymentsUseCase sweep;

    @Test
    void aPaymentStoredByTheLastReleaseHasNoSweepsAndTheSweepRuns() {
        sweep.resumeUnconfirmedPayments();

        assertThat(database.queryForObject("select sweep_attempts from payment where request_id = 'upgrade-1'", Integer.class)).isZero();
    }

    @Test
    @Order(1)
    void aMerchantThatTheLastReleasePaidKeepsTheFeeRateOfItsLastPaymentAndStaysSwitchedOn() {
        assertThat(database.queryForMap("select fee_rate_basis_points, merchant_status from merchant where merchant_id = 1"))
                .containsEntry("fee_rate_basis_points", 100)
                .containsEntry("merchant_status", "ACTIVE");
    }

    @Override
    protected List<String> enumColumns() {
        return List.of("payment.payment_status", "merchant.merchant_status");
    }

    @Override
    protected List<String> checksThatStay() {
        return List.of("payment_price_positive", "payment_fee_rate_in_range", "payment_fee_and_payout_make_the_price",
                "merchant_fee_rate_in_range", "payout_amount_not_negative", "payout_stop_lifted_by_someone_with_a_reason");
    }
}
