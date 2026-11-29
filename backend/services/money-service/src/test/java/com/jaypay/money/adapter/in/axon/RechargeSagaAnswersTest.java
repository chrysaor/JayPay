package com.jaypay.money.adapter.in.axon;

import com.fasterxml.jackson.databind.JsonNode;
import com.jaypay.common.event.WalletRechargedEvent;
import com.jaypay.money.adapter.out.persistence.MemberMoneyJpaEntity;
import com.jaypay.money.domain.MoneyChangingRequest.MoneyChangingStatus;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RechargeSagaAnswersTest extends RechargeSagaFixture {

    @Test
    void aRechargeTheBankConfirmsCreditsTheWalletOnce() throws Exception {
        String member = memberWithWallet();
        String requestId = UUID.randomUUID().toString();

        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.PENDING.code());

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.SUCCEEDED);
        assertThat(balanceOf(member)).isEqualTo(700);
        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.SUCCEEDED.code());
        assertThat(banking.charges(requestId)).isEqualTo(1);
        assertThat(membership.checks(requestId)).isEqualTo(1);
    }

    @Test
    void aRechargeTheBankConfirmsTellsOtherServicesOnceThatTheWalletWasIncreased() throws Exception {
        String member = memberWithWallet();
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> Optional.of(walletRecharges.of(requestId)).filter(seen -> !seen.isEmpty())))
                .containsExactly(new WalletRechargedEvent(requestId, member, 700));
    }

    @Test
    void aRechargeTheBankConfirmsReportsItsRequestAndItsWalletIncreaseToTheFlowTopic() throws Exception {
        String member = memberWithWallet();
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        List<JsonNode> steps = flowSteps(requestId, 2);
        assertThat(steps).extracting(step -> step.get("step").asText() + " " + step.get("outcome").asText())
                .containsExactly("RECHARGE_REQUESTED SUCCEEDED", "WALLET_INCREASED SUCCEEDED");
        assertThat(steps).allSatisfy(step -> {
            assertThat(step.get("flowType").asText()).isEqualTo("RECHARGE");
            assertThat(step.get("service").asText()).isEqualTo("money-service");
            assertThat(step.get("membershipId").asText()).isEqualTo(member);
            assertThat(step.get("amount").asLong()).isEqualTo(700);
        });
    }

    @Test
    void aRechargeTheBankRefusesFailsAndLeavesTheBalance() throws Exception {
        String member = memberWithWallet();
        banking.refuse(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(balanceOf(member)).isZero();
        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.FAILED.code());
        assertThat(banking.charges(requestId)).isEqualTo(1);
        assertThat(banking.rollbacks(requestId)).isZero();
    }

    @Test
    void aRechargeTheBankRefusesReportsWhyItFailed() throws Exception {
        String member = memberWithWallet();
        banking.refuse(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(flowSteps(requestId, 2)).extracting(RechargeSagaFixture::stepOutcomeAndReason)
                .containsExactly("RECHARGE_REQUESTED SUCCEEDED null", "RECHARGE_FAILED FAILED The bank refused the charge");
    }

    @Test
    void aRechargeOfAMemberMembershipDoesNotConfirmReportsWhyItFailed() throws Exception {
        String member = memberWithWallet();
        membership.refuse(member);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(flowSteps(requestId, 2)).extracting(RechargeSagaFixture::stepOutcomeAndReason)
                .containsExactly("RECHARGE_REQUESTED SUCCEEDED null", "RECHARGE_FAILED FAILED membership-service did not confirm the member");
    }

    @Test
    void aRechargeOfAMemberWithoutAWalletOpensAWalletWithItsAggregate() throws Exception {
        String member = String.valueOf(MEMBERS.incrementAndGet());
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.SUCCEEDED);
        MemberMoneyJpaEntity wallet = wallets.findByMembershipId(Long.parseLong(member)).orElseThrow();
        assertThat(wallet.getAggregateIdentifier()).isNotBlank();
        assertThat(wallet.getBalance()).isEqualTo(700);
    }

    @Test
    void aRepeatOfACreditedRechargeAfterTheMemberAndTheAccountChangeAnswersTheFirstResultWithoutChargingAgain() throws Exception {
        String member = memberWithWallet();
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);
        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.SUCCEEDED);
        membership.refuse(member);
        banking.refuse(account(member));
        WITHOUT_ACCOUNT.add(member);

        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.SUCCEEDED.code());
        assertThat(membership.checks(requestId)).isEqualTo(1);
        assertThat(banking.charges(requestId)).isEqualTo(1);
        assertThat(balanceOf(member)).isEqualTo(700);
    }

    @Test
    void aRechargeWhoseAccountLookupAnswerIsLostStoresNothingAndTheRepeatCreditsOnce() throws Exception {
        String member = memberWithWallet();
        ACCOUNT_LOOKUP_DROPPED.add(member);
        String requestId = UUID.randomUUID().toString();

        assertThat(unconfirmedRecharge(requestId, member, 700).get("error").asText()).isEqualTo("REGISTERED_ACCOUNT_NOT_CONFIRMED");
        assertThat(statusOf(requestId)).isEmpty();
        assertThat(banking.checks(requestId)).isZero();

        ACCOUNT_LOOKUP_DROPPED.remove(member);
        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.SUCCEEDED);
        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.SUCCEEDED.code());
        assertThat(banking.charges(requestId)).isEqualTo(1);
        assertThat(balanceOf(member)).isEqualTo(700);
    }

    @Test
    void aRechargeWhoseAccountLookupFailsWith5xxStoresNothingAndTheRepeatCreditsOnce() throws Exception {
        String member = memberWithWallet();
        ACCOUNT_LOOKUP_FAILING.add(member);
        String requestId = UUID.randomUUID().toString();

        assertThat(unconfirmedRecharge(requestId, member, 700).get("error").asText()).isEqualTo("REGISTERED_ACCOUNT_NOT_CONFIRMED");
        assertThat(unconfirmedRecharge(requestId, member, 700).get("error").asText()).isEqualTo("REGISTERED_ACCOUNT_NOT_CONFIRMED");
        assertThat(statusOf(requestId)).isEmpty();
        assertThat(banking.checks(requestId)).isZero();
        assertThat(balanceOf(member)).isZero();

        ACCOUNT_LOOKUP_FAILING.remove(member);
        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.SUCCEEDED);
        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.SUCCEEDED.code());
        assertThat(banking.charges(requestId)).isEqualTo(1);
        assertThat(balanceOf(member)).isEqualTo(700);
    }
}
