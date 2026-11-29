package com.jaypay.money.adapter.in.axon;

import com.jaypay.common.event.CheckMembershipCommand;
import com.jaypay.common.event.CheckedMembershipEvent;
import com.jaypay.common.event.WalletRechargedEvent;
import com.jaypay.money.domain.MoneyChangingRequest.MoneyChangingStatus;
import org.axonframework.deadline.DeadlineManager;
import org.axonframework.eventhandling.gateway.EventGateway;
import org.axonframework.serialization.Serializer;
import org.axonframework.serialization.SimpleSerializedObject;
import org.axonframework.serialization.SimpleSerializedType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "money.recharge.deadline=3s",
        "money.recharge.rollback.retry-after=2s",
        "money.recharge.rollback.attempts=2",
        "money.recharge.sweep.every=1s"})
class RechargeSagaTest extends RechargeSagaFixture {

    @Autowired
    private DeadlineManager deadlines;

    @Autowired
    private JdbcTemplate database;

    @Autowired
    private RechargeSweeper sweeper;

    @Autowired
    private EventGateway eventGateway;

    @Autowired
    @Qualifier("eventSerializer")
    private Serializer eventSerializer;

    @Autowired
    @Qualifier("messageSerializer")
    private Serializer messageSerializer;

    @Test
    void readsAnEventAndACommandWithAFieldThisReleaseDoesNotKnow() {
        Object event = eventSerializer.deserialize(new SimpleSerializedObject<>(
                "{\"checkMembershipId\":\"m\",\"rechargingRequestId\":\"r\",\"membershipId\":\"1\",\"valid\":true,\"addedLater\":7}",
                String.class, new SimpleSerializedType(CheckedMembershipEvent.class.getName(), null)));
        Object command = messageSerializer.deserialize(new SimpleSerializedObject<>(
                "{\"checkMembershipId\":\"m\",\"rechargingRequestId\":\"r\",\"membershipId\":\"1\",\"addedLater\":7}",
                String.class, new SimpleSerializedType(CheckMembershipCommand.class.getName(), null)));

        assertThat(event).isEqualTo(new CheckedMembershipEvent("m", "r", "1", true));
        assertThat(command).isEqualTo(new CheckMembershipCommand("m", "r", "1"));
    }

    @Test
    void aRechargeWhoseChargeTheBankConfirmsAfterTheDeadlineIsRolledBackWithoutTellingThatTheWalletWasIncreased() throws Exception {
        String member = memberWithWallet();
        banking.hold(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);
        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(eventually(() -> Optional.of(banking.rollbacks(requestId)).filter(count -> count > 0))).isEqualTo(1);
        banking.confirmHeld(requestId);
        String laterRequestId = UUID.randomUUID().toString();
        recharge(laterRequestId, memberWithWallet(), 300);
        eventually(() -> Optional.of(membership.checks(laterRequestId)).filter(count -> count > 0));
        String markerRequestId = UUID.randomUUID().toString();
        eventGateway.publish(new WalletRechargedEvent(markerRequestId, member, 1));
        eventually(() -> Optional.of(walletRecharges.of(markerRequestId)).filter(seen -> !seen.isEmpty()));

        assertThat(walletRecharges.of(requestId)).isEmpty();
        assertThat(balanceOf(member)).isZero();
    }

    @Test
    void aRechargeOfAMemberThatMembershipDoesNotConfirmFailsBeforeTheBank() throws Exception {
        String member = memberWithWallet();
        membership.refuse(member);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(balanceOf(member)).isZero();
        assertThat(membership.checks(requestId)).isEqualTo(1);
        assertThat(banking.checks(requestId)).isZero();
        assertThat(banking.charges(requestId)).isZero();
    }

    @Test
    void aRechargeMembershipNeverAnswersFailsAtTheDeadlineBeforeTheBank() throws Exception {
        String member = memberWithWallet();
        membership.silence(member);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(balanceOf(member)).isZero();
        assertThat(banking.checks(requestId)).isZero();
        assertThat(banking.charges(requestId)).isZero();
    }

    @Test
    void aRechargeWhoseMembershipCheckCannotBeDeliveredFailsAtTheDeadlineBeforeTheBank() throws Exception {
        String member = memberWithWallet();
        membership.disconnect(member);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(balanceOf(member)).isZero();
        assertThat(banking.checks(requestId)).isZero();
        assertThat(banking.charges(requestId)).isZero();
    }

    @Test
    void aRechargeFromAnAccountThatFailsTheCheckStopsBeforeTheBankAndFails() throws Exception {
        String member = memberWithWallet();
        banking.failCheckOf(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(balanceOf(member)).isZero();
        assertThat(banking.charges(requestId)).isZero();
    }

    @Test
    void aRechargeTheBankNeverConfirmsFailsAtTheDeadlineAndIsRolledBack() throws Exception {
        String member = memberWithWallet();
        banking.silence(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(eventually(() -> Optional.of(banking.rollbacks(requestId)).filter(count -> count > 0))).isEqualTo(1);
        assertThat(balanceOf(member)).isZero();
    }

    @Test
    void aRechargeThatMissesItsDeadlineReportsTheDeadline() throws Exception {
        String member = memberWithWallet();
        banking.silence(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(flowSteps(requestId, 2)).extracting(RechargeSagaFixture::stepOutcomeAndReason)
                .containsExactly("RECHARGE_REQUESTED SUCCEEDED null", "RECHARGE_FAILED FAILED The recharge did not finish before its deadline");
    }

    @Test
    void aRechargeOfAMemberWithoutARegisteredAccountFailsAtOnce() throws Exception {
        String member = memberWithWallet();
        WITHOUT_ACCOUNT.add(member);
        String requestId = UUID.randomUUID().toString();

        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.FAILED.code());

        assertThat(statusOf(requestId)).contains(MoneyChangingStatus.FAILED);
        assertThat(banking.checks(requestId)).isZero();
    }

    @Test
    void aRechargeOfAMemberWithoutARegisteredAccountReportsThatItsRequestFailed() throws Exception {
        String member = memberWithWallet();
        WITHOUT_ACCOUNT.add(member);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(flowSteps(requestId, 1)).extracting(RechargeSagaFixture::stepOutcomeAndReason)
                .containsExactly("RECHARGE_REQUESTED FAILED The member has no registered bank account");
    }

    @Test
    void openingAWalletTwiceKeepsItsFirstAggregate() throws Exception {
        String member = memberWithWallet();
        String first = wallets.findByMembershipId(Long.parseLong(member)).orElseThrow().getAggregateIdentifier();

        mockMvc.perform(post("/money/create-member-money").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"membershipId\":\"" + member + "\"}"))
                .andExpect(status().isOk());

        assertThat(wallets.findByMembershipId(Long.parseLong(member)).orElseThrow().getAggregateIdentifier()).isEqualTo(first);
    }

    @Test
    void aRepeatOfARechargeTheMemberCheckRefusedStaysFailedAfterTheMemberIsConfirmedAgain() throws Exception {
        String member = memberWithWallet();
        membership.refuse(member);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);
        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        membership.confirmAgain(member);

        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.FAILED.code());
        assertThat(membership.checks(requestId)).isEqualTo(1);
        assertThat(banking.charges(requestId)).isZero();
        assertThat(balanceOf(member)).isZero();
    }

    @Test
    void aRechargeWhoseAccountCheckIsNeverAnsweredFailsAtTheDeadlineWithoutACharge() throws Exception {
        String member = memberWithWallet();
        banking.silenceCheckOf(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(banking.checks(requestId)).isEqualTo(1);
        assertThat(banking.charges(requestId)).isZero();
        assertThat(balanceOf(member)).isZero();
        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.FAILED.code());
    }

    @Test
    void aRechargeWhoseAccountCheckCannotBeDeliveredFailsAtTheDeadlineWithoutACharge() throws Exception {
        String member = memberWithWallet();
        banking.disconnectCheckOf(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(banking.charges(requestId)).isZero();
        assertThat(balanceOf(member)).isZero();
    }

    @Test
    void aRepeatOfARechargeTheAccountCheckRefusedStaysFailedAfterTheAccountPasses() throws Exception {
        String member = memberWithWallet();
        banking.failCheckOf(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);
        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        banking.passCheckOf(account(member));

        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.FAILED.code());
        assertThat(banking.checks(requestId)).isEqualTo(1);
        assertThat(banking.charges(requestId)).isZero();
        assertThat(balanceOf(member)).isZero();
    }

    @Test
    void aRechargeWhoseChargeCannotBeDeliveredFailsAtTheDeadlineWithoutCreditingTheWallet() throws Exception {
        String member = memberWithWallet();
        banking.disconnectChargeOf(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(banking.charges(requestId)).isZero();
        assertThat(balanceOf(member)).isZero();
        assertThat(walletRecharges.of(requestId)).isEmpty();
    }

    @Test
    void aRepeatWhileTheChargeIsUnansweredChargesNothingAgainAndTheDeadlineRollsTheChargeBackOnce() throws Exception {
        String member = memberWithWallet();
        banking.hold(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);
        eventually(() -> Optional.of(banking.charges(requestId)).filter(count -> count > 0));

        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.PENDING.code());
        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(eventually(() -> Optional.of(banking.rollbacks(requestId)).filter(count -> count > 0))).isEqualTo(1);
        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.FAILED.code());
        assertThat(banking.charges(requestId)).isEqualTo(1);
        assertThat(banking.rollbacks(requestId)).isEqualTo(1);
        assertThat(balanceOf(member)).isZero();
    }

    @Test
    void aRechargeWhoseRollbackAnswerIsLostIsRolledBackAgainAndIsNotChargedAgain() throws Exception {
        String member = memberWithWallet();
        banking.silence(account(member));
        banking.silenceRollbacksOf(account(member), 1);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);
        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        assertThat(eventually(() -> Optional.of(banking.rollbacks(requestId)).filter(count -> count > 1))).isEqualTo(2);
        banking.answerAgain(account(member));

        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.FAILED.code());
        assertThat(banking.charges(requestId)).isEqualTo(1);
        assertThat(balanceOf(member)).isZero();
        assertThat(walletRecharges.of(requestId)).isEmpty();
    }

    @Test
    void aRollbackBankingServiceRefusesIsSentAgainUntilBankingServiceTakesIt() throws Exception {
        String member = memberWithWallet();
        banking.silence(account(member));
        banking.failRollbacksOf(account(member), 1);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> Optional.of(banking.rollbacks(requestId)).filter(count -> count > 0))).isEqualTo(1);
        assertThat(banking.failedRollbacks(requestId)).isEqualTo(1);
        assertThat(statusOf(requestId)).contains(MoneyChangingStatus.FAILED);
        assertThat(balanceOf(member)).isZero();
    }

    @Test
    void aRollbackThatIsNeverConfirmedStopsAfterItsAttemptsAndLeavesTheRechargeRollbackUnconfirmed() throws Exception {
        String member = memberWithWallet();
        banking.silence(account(member));
        banking.failRollbacksOf(account(member), Integer.MAX_VALUE);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status == MoneyChangingStatus.ROLLBACK_UNCONFIRMED))).isNotNull();
        assertThat(banking.failedRollbacks(requestId)).isEqualTo(2);
        assertThat(recharge(requestId, member, 700).get("moneyChangingResultStatus").asInt()).isEqualTo(MoneyChangingStatus.ROLLBACK_UNCONFIRMED.code());
        assertThat(banking.charges(requestId)).isEqualTo(1);
        assertThat(balanceOf(member)).isZero();
    }

    @Test
    void aRollbackWhoseRefundTheBankHasNotConfirmedIsSentAgainUntilTheRefundIsConfirmed() throws Exception {
        String member = memberWithWallet();
        banking.silence(account(member));
        banking.leaveRefundsUnconfirmed(account(member), 1);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> Optional.of(banking.rollbacks(requestId)).filter(count -> count > 1))).isEqualTo(2);
        eventually(() -> Optional.of(sagaEnded(requestId)).filter(ended -> ended));
        assertThat(statusOf(requestId)).contains(MoneyChangingStatus.FAILED);
        assertThat(banking.charges(requestId)).isEqualTo(1);
        assertThat(balanceOf(member)).isZero();
    }

    @Test
    void aRollbackWhoseRefundIsNeverConfirmedStopsAfterItsAttemptsAndLeavesTheRechargeRollbackUnconfirmed() throws Exception {
        String member = memberWithWallet();
        banking.silence(account(member));
        banking.leaveRefundsUnconfirmed(account(member), Integer.MAX_VALUE);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status == MoneyChangingStatus.ROLLBACK_UNCONFIRMED))).isNotNull();
        assertThat(banking.rollbacks(requestId)).isEqualTo(2);
        eventually(() -> Optional.of(sagaEnded(requestId)).filter(ended -> ended));
    }

    @Test
    void aRollbackWhoseRefundTheBankRefusesLeavesTheRechargeRollbackUnconfirmedWithoutSendingItAgain() throws Exception {
        String member = memberWithWallet();
        banking.silence(account(member));
        banking.refuseRefundsOf(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status == MoneyChangingStatus.ROLLBACK_UNCONFIRMED))).isNotNull();
        eventually(() -> Optional.of(sagaEnded(requestId)).filter(ended -> ended));
        assertThat(banking.rollbacks(requestId)).isEqualTo(1);
    }

    @Test
    void aRechargeWaitingForTheBankWhoseDeadlineIsLostStillFailsAndIsRolledBackOnce() throws Exception {
        String member = memberWithWallet();
        banking.hold(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);
        eventually(() -> Optional.of(banking.charges(requestId)).filter(count -> count > 0));
        deadlines.cancelAll("recharge-deadline");

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING))).isEqualTo(MoneyChangingStatus.FAILED);
        eventually(() -> Optional.of(sagaEnded(requestId)).filter(ended -> ended));
        assertThat(banking.rollbacks(requestId)).isEqualTo(1);
        assertThat(balanceOf(member)).isZero();
    }

    @Test
    void aRechargeWhoseDeadlineIsLostIsRolledBackOnceWhileSeveralInstancesSweepAtOnce() throws Exception {
        String member = memberWithWallet();
        banking.hold(account(member));
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);
        eventually(() -> Optional.of(banking.charges(requestId)).filter(count -> count > 0));
        deadlines.cancelAll("recharge-deadline");
        List<Thread> instances = List.of(
                Thread.ofVirtual().start(() -> sweepUntilSettled(requestId)),
                Thread.ofVirtual().start(() -> sweepUntilSettled(requestId)));
        for (Thread instance : instances) {
            instance.join(PATIENCE);
        }

        assertThat(statusOf(requestId)).contains(MoneyChangingStatus.FAILED);
        eventually(() -> Optional.of(sagaEnded(requestId)).filter(ended -> ended));
        assertThat(banking.rollbacks(requestId)).isEqualTo(1);
    }

    @Test
    void aRollbackWhoseRetryIsLostIsStillSentUpToItsAttemptsAndLeavesTheRechargeRollbackUnconfirmed() throws Exception {
        String member = memberWithWallet();
        banking.silence(account(member));
        banking.silenceRollbacksOf(account(member), Integer.MAX_VALUE);
        String requestId = UUID.randomUUID().toString();

        recharge(requestId, member, 700);
        eventually(() -> statusOf(requestId).filter(status -> status == MoneyChangingStatus.FAILED));
        deadlines.cancelAll("rollback-deadline");

        assertThat(eventually(() -> statusOf(requestId).filter(status -> status == MoneyChangingStatus.ROLLBACK_UNCONFIRMED))).isNotNull();
        assertThat(banking.rollbacks(requestId)).isEqualTo(2);
        assertThat(sagaEnded(requestId)).isTrue();
        assertThat(balanceOf(member)).isZero();
    }

    private void sweepUntilSettled(String requestId) {
        long until = System.nanoTime() + PATIENCE.toNanos();
        while (System.nanoTime() < until && statusOf(requestId).filter(status -> status != MoneyChangingStatus.PENDING).isEmpty()) {
            sweeper.sweep();
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private boolean sagaEnded(String requestId) {
        return database.queryForObject(
                "select count(*) from association_value_entry where association_key = 'rechargingRequestId' and association_value = ?",
                Integer.class, requestId) == 0;
    }
}
