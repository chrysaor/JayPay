package com.jaypay.payment.application.service;

import com.jaypay.common.logging.LogRecorder;
import com.jaypay.payment.application.port.out.BankingPort;
import com.jaypay.payment.application.port.out.MoneyPort;
import com.jaypay.payment.application.port.out.PaymentPort;
import com.jaypay.payment.application.port.out.PayoutAttemptPort;
import com.jaypay.payment.application.port.out.PayoutStopPort;
import com.jaypay.payment.application.port.out.SettlementFlowPort;
import com.jaypay.payment.domain.BankAccount;
import com.jaypay.payment.domain.Charge;
import com.jaypay.payment.domain.FeeRate;
import com.jaypay.payment.domain.NewPayment;
import com.jaypay.payment.domain.Payment;
import com.jaypay.payment.domain.PaymentRejectedException;
import com.jaypay.payment.domain.PaymentRejectedException.Reason;
import com.jaypay.payment.domain.PaymentStatus;
import com.jaypay.payment.domain.PayoutAttempt;
import com.jaypay.payment.domain.PayoutStatus;
import com.jaypay.payment.domain.PayoutStop;
import com.jaypay.payment.domain.Reconciliation;
import com.jaypay.payment.domain.RequestId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class SettlementServiceTest {

    private static final BankAccount FIRST_MERCHANT_ACCOUNT = new BankAccount("jaybank", "100-1");
    private static final BankAccount SECOND_MERCHANT_ACCOUNT = new BankAccount("otherbank", "200-2");
    private static final BankAccount NEW_ACCOUNT = new BankAccount("jaybank", "300-1");

    private final RecordingBanking banking = new RecordingBanking(Map.of(
            "11", FIRST_MERCHANT_ACCOUNT,
            "12", SECOND_MERCHANT_ACCOUNT));
    private final RecordingFlow flow = new RecordingFlow();
    private static final Optional<Reconciliation> BALANCED = Optional.of(new Reconciliation(0, 0, 0));

    private final StoredPayouts payouts = new StoredPayouts();
    private final StoredStops stops = new StoredStops();
    private final Ledger ledger = new Ledger();

    @Test
    void reportsTheStartThePayoutAndTheSettlementOfEachPayment() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));

        settlement(payments).settlePaidPayments();

        assertThat(flow.reports).containsExactly("started 1", "paid out 1 PAID", "settled 1");
    }

    @Test
    void reportsAPaymentWaitingForItsMerchantsAccountAndARefusedPayoutWithoutSettlingThem() {
        PaidPayments payments = new PaidPayments(paid(1, "99", 9700), paid(2, "11", 4825));
        banking.refuse(FIRST_MERCHANT_ACCOUNT);

        settlement(payments).settlePaidPayments();

        assertThat(flow.reports).containsExactly("waiting for an account 1", "started 2", "paid out 2 REFUSED");
    }

    @Test
    void logsAPayoutNobodyIsToldAboutAsErrorAndAPayoutWithoutAnAnswerAsWarn() {
        PaidPayments payments = new PaidPayments(paid(1, "99", 9700), paid(2, "11", 4825), paid(3, "12", 194));
        banking.refuse(FIRST_MERCHANT_ACCOUNT);
        banking.silence(SECOND_MERCHANT_ACCOUNT);

        try (LogRecorder logs = LogRecorder.of(SettlementService.class)) {
            settlement(payments).settlePaidPayments();

            assertThat(logs.lines()).containsExactly(
                    "ERROR Merchant 99 has no bank account, so payment 1 stays paid",
                    "ERROR The bank refused the payout of payment 2 to merchant 11, so it stays paid until the merchant registers another account",
                    "WARN The bank did not confirm the payout of payment 3, so the next run asks again");
        }
    }

    @Test
    void reportsAPayoutWithoutAnAnswerOnlyOnceTheBankAnswers() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        banking.silence(FIRST_MERCHANT_ACCOUNT);
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();
        banking.answerAgain();
        settlement.settlePaidPayments();

        assertThat(flow.reports).containsExactly("started 1", "paid out 1 UNCONFIRMED", "started 1", "paid out 1 PAID", "settled 1");
    }

    @Test
    void doesNotReportASettlementThatAnotherRunFinished() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        payments.settledElsewhere(1);

        settlement(payments).settlePaidPayments();

        assertThat(flow.reports).containsExactly("started 1", "paid out 1 PAID");
    }

    @Test
    void paysEachPaidPaymentItsPayoutOnceRecordsItInTheLedgerAndSettlesIt() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700), paid(2, "12", 4825), paid(3, "11", 194));

        settlement(payments).settlePaidPayments();

        assertThat(banking.transfers).containsExactly(
                new Transfer(FIRST_MERCHANT_ACCOUNT, 9700),
                new Transfer(SECOND_MERCHANT_ACCOUNT, 4825),
                new Transfer(FIRST_MERCHANT_ACCOUNT, 194));
        assertThat(ledger.recorded).containsExactly(1L, 2L, 3L);
        assertThat(ledger.confirmed).containsExactly(1L, 2L, 3L);
        assertThat(payments.settled).containsExactly(1L, 2L, 3L);
    }

    @Test
    void keepsOnePayoutForEachTransferWithTheBanksAnswer() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700), paid(2, "12", 4825), paid(3, "99", 194));
        banking.silence(SECOND_MERCHANT_ACCOUNT);

        settlement(payments).settlePaidPayments();

        assertThat(payouts.statuses).containsExactly(Map.entry("settlement-1", PayoutStatus.PAID), Map.entry("settlement-2", PayoutStatus.UNCONFIRMED));
    }

    @Test
    void aSecondRunPaysNothingAgain() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700), paid(2, "12", 4825));
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();
        settlement.settlePaidPayments();

        assertThat(banking.transfers).hasSize(2);
    }

    @Test
    void paysAPaymentThatAnotherRunAlreadyPaidUnderTheSameIdOnlyOnce() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700), paid(2, "12", 4825));
        banking.alreadyPaid("settlement-1", FIRST_MERCHANT_ACCOUNT, 9700);

        settlement(payments).settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(FIRST_MERCHANT_ACCOUNT, 9700), new Transfer(SECOND_MERCHANT_ACCOUNT, 4825));
        assertThat(payments.settled).containsExactly(1L, 2L);
    }

    @Test
    void leavesAPaymentUnsettledWhileItsMerchantHasNoAccount() {
        PaidPayments payments = new PaidPayments(paid(1, "99", 9700), paid(2, "12", 4825));

        settlement(payments).settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(SECOND_MERCHANT_ACCOUNT, 4825));
        assertThat(payments.paid()).extracting(Payment::paymentId).containsExactly(1L);
    }

    @Test
    void aPayoutWithoutAnAnswerStaysPaidAndTheNextRunFinishesItOnce() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700), paid(2, "12", 4825));
        banking.silence(FIRST_MERCHANT_ACCOUNT);
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();
        assertThat(payments.paid()).extracting(Payment::paymentId).containsExactly(1L);
        assertThat(payments.settled).containsExactly(2L);
        assertThat(ledger.recorded).containsExactly(1L, 2L);
        assertThat(ledger.confirmed).containsExactly(2L);

        banking.answerAgain();
        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactlyInAnyOrder(new Transfer(FIRST_MERCHANT_ACCOUNT, 9700), new Transfer(SECOND_MERCHANT_ACCOUNT, 4825));
        assertThat(banking.askedIds).containsExactly("settlement-1", "settlement-2", "settlement-1");
        assertThat(payments.settled).containsExactly(2L, 1L);
        assertThat(ledger.confirmed).containsExactly(2L, 1L);
    }

    @Test
    void aPayoutTheLedgerDidNotConfirmStaysPaidAndTheNextRunConfirmsItWithoutPayingAgain() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        ledger.loseTheNextConfirmation();
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();
        assertThat(payments.paid()).extracting(Payment::paymentId).containsExactly(1L);
        assertThat(ledger.confirmed).isEmpty();

        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(FIRST_MERCHANT_ACCOUNT, 9700));
        assertThat(ledger.recorded).containsExactly(1L);
        assertThat(ledger.confirmed).containsExactly(1L);
        assertThat(payments.settled).containsExactly(1L);
        assertThat(flow.reports).containsExactly("started 1", "paid out 1 PAID", "started 1", "paid out 1 PAID", "settled 1");
    }

    @Test
    void aPayoutTheLedgerDidNotRecordIsNotSentAndTheNextRunSendsItOnce() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        ledger.loseTheNextRecord();
        SettlementService settlement = settlement(payments);

        try (LogRecorder logs = LogRecorder.of(SettlementService.class)) {
            settlement.settlePaidPayments();

            assertThat(logs.lines()).containsExactly(
                    "WARN The ledger did not record the payout of payment 1 as sent, so nothing is sent and the next run asks again");
        }
        assertThat(banking.askedIds).isEmpty();
        assertThat(flow.reports).isEmpty();

        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(FIRST_MERCHANT_ACCOUNT, 9700));
        assertThat(ledger.confirmed).containsExactly(1L);
        assertThat(payments.settled).containsExactly(1L);
    }

    @Test
    void aRefusedPayoutIsNeitherSettledNorPaidAgain() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700), paid(2, "12", 4825));
        banking.refuse(FIRST_MERCHANT_ACCOUNT);
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();
        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(SECOND_MERCHANT_ACCOUNT, 4825));
        assertThat(payments.paid()).extracting(Payment::paymentId).containsExactly(1L);
        assertThat(payments.settled).containsExactly(2L);
        assertThat(ledger.recorded).containsExactly(1L, 2L);
        assertThat(ledger.confirmed).containsExactly(2L);
    }

    @Test
    void aRefusedPayoutLandsOnceOnTheAccountTheMerchantRegistersNext() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        banking.refuse(FIRST_MERCHANT_ACCOUNT);
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();
        banking.register("11", NEW_ACCOUNT);
        settlement.settlePaidPayments();
        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(NEW_ACCOUNT, 9700));
        assertThat(payments.settled).containsExactly(1L);
        assertThat(flow.reports).containsExactly(
                "started 1", "paid out 1 REFUSED", "started 1", "paid out 1 PAID", "settled 1");
        assertThat(payouts.statuses).containsExactly(Map.entry("settlement-1", PayoutStatus.REFUSED), Map.entry("settlement-1-2", PayoutStatus.PAID));
    }

    @Test
    void aPayoutRefusedOnTheSecondAccountLandsOnTheThird() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        banking.refuse(FIRST_MERCHANT_ACCOUNT);
        banking.refuse(NEW_ACCOUNT);
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();
        banking.register("11", NEW_ACCOUNT);
        settlement.settlePaidPayments();
        banking.register("11", SECOND_MERCHANT_ACCOUNT);
        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(SECOND_MERCHANT_ACCOUNT, 9700));
        assertThat(payments.settled).containsExactly(1L);
    }

    @Test
    void aPayoutThatLandedIsNotSentToTheAccountTheMerchantRegistersNext() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        ledger.loseTheNextConfirmation();
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();
        banking.register("11", NEW_ACCOUNT);
        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(FIRST_MERCHANT_ACCOUNT, 9700));
        assertThat(payments.settled).containsExactly(1L);
    }

    @Test
    void aPayoutWithoutAnAnswerIsNotSentToTheAccountTheMerchantRegistersNext() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        banking.silence(FIRST_MERCHANT_ACCOUNT);
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();
        banking.register("11", NEW_ACCOUNT);
        settlement.settlePaidPayments();
        banking.answerAgain();
        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(FIRST_MERCHANT_ACCOUNT, 9700));
        assertThat(payments.settled).containsExactly(1L);
    }

    @Test
    void doesNothingWhenNoPaymentWaitsForSettlement() {
        PaidPayments payments = new PaidPayments();

        settlement(payments).settlePaidPayments();

        assertThat(banking.transfers).isEmpty();
        assertThat(payments.settled).isEmpty();
    }

    static Stream<Arguments> ledgersThatStopThePayouts() {
        return Stream.of(
                arguments(Optional.of(new Reconciliation(-500, 0, 0)),
                        "the ledger does not reconcile: difference -500, unbalancedEntries 0, mismatchedWalletCount 0"),
                arguments(Optional.of(new Reconciliation(0, 1, 0)),
                        "the ledger does not reconcile: difference 0, unbalancedEntries 1, mismatchedWalletCount 0"),
                arguments(Optional.of(new Reconciliation(0, 0, 2)),
                        "the ledger does not reconcile: difference 0, unbalancedEntries 0, mismatchedWalletCount 2"));
    }

    @ParameterizedTest
    @MethodSource("ledgersThatStopThePayouts")
    void aLedgerThatDoesNotReconcilePaysNothingAndStopsThePayouts(Optional<Reconciliation> reconciliation, String reason) {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700), paid(2, "12", 4825));
        ledger.reconciliation = reconciliation;
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();

        assertThat(banking.askedIds).isEmpty();
        assertThat(payouts.statuses).isEmpty();
        assertThat(payments.settled).isEmpty();
        assertThat(flow.reports).isEmpty();
        assertThat(settlement.latestPayoutStop()).hasValueSatisfying(stop -> {
            assertThat(stop.active()).isTrue();
            assertThat(stop.reason()).isEqualTo(reason);
        });
    }

    @Test
    void aRunThatCannotReadTheLedgerPaysNothingAndStopsNothing() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        ledger.reconciliation = Optional.empty();
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();

        assertThat(banking.askedIds).isEmpty();
        assertThat(payments.settled).isEmpty();
        assertThat(flow.reports).isEmpty();
        assertThat(settlement.latestPayoutStop()).isEmpty();
    }

    @Test
    void aRunAfterMoneyServiceAnswersAgainPaysOutWithoutALift() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        SettlementService settlement = settlement(payments);
        ledger.reconciliation = Optional.empty();
        settlement.settlePaidPayments();
        ledger.reconciliation = BALANCED;

        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(FIRST_MERCHANT_ACCOUNT, 9700));
        assertThat(payments.settled).containsExactly(1L);
        assertThat(settlement.latestPayoutStop()).isEmpty();
    }

    @Test
    void logsARunThatCannotReadTheLedgerAsAWarning() {
        ledger.reconciliation = Optional.empty();

        try (LogRecorder logs = LogRecorder.of(SettlementService.class)) {
            settlement(new PaidPayments(paid(1, "11", 9700))).settlePaidPayments();

            assertThat(logs.lines()).containsExactly("WARN Settlement pays nothing out in this run, because "
                    + "money-service did not answer the reconciliation of the ledger");
        }
    }

    @Test
    void aRunWithNothingToPayLeavesTheLedgerUnreadAndStopsNothing() {
        ledger.reconciliation = Optional.empty();
        SettlementService settlement = settlement(new PaidPayments());

        settlement.settlePaidPayments();

        assertThat(ledger.reads).isZero();
        assertThat(settlement.latestPayoutStop()).isEmpty();
    }

    @Test
    void logsTheStopAsAnErrorWithItsReason() {
        ledger.reconciliation = Optional.of(new Reconciliation(0, 0, 1));

        try (LogRecorder logs = LogRecorder.of(SettlementService.class)) {
            settlement(new PaidPayments(paid(1, "11", 9700))).settlePaidPayments();

            assertThat(logs.lines()).containsExactly("ERROR Settlement pays nothing out until an admin lifts the payout stop, because "
                    + "the ledger does not reconcile: difference 0, unbalancedEntries 0, mismatchedWalletCount 1");
        }
    }

    @Test
    void aStopHoldsThePayoutsWhileTheLedgerReconcilesUntilAnOperatorLiftsItWithAReason() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        SettlementService settlement = settlement(payments);
        ledger.reconciliation = Optional.of(new Reconciliation(0, 0, 1));
        settlement.settlePaidPayments();
        ledger.reconciliation = BALANCED;

        settlement.settlePaidPayments();
        settlement.settlePaidPayments();

        assertThat(banking.askedIds).isEmpty();
        assertThat(settlement.latestPayoutStop()).hasValueSatisfying(stop -> assertThat(stop.active()).isTrue());

        PayoutStop lifted = settlement.liftPayoutStop("jay", "wallet 7 was corrected to the ledger");
        settlement.settlePaidPayments();

        assertThat(lifted.lift()).satisfies(lift -> {
            assertThat(lift.liftedBy()).isEqualTo("jay");
            assertThat(lift.reason()).isEqualTo("wallet 7 was corrected to the ledger");
        });
        assertThat(banking.transfers).containsExactly(new Transfer(FIRST_MERCHANT_ACCOUNT, 9700));
        assertThat(payments.settled).containsExactly(1L);
    }

    @Test
    void aLedgerThatIsOffAgainAfterALiftStopsThePayoutsAgain() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        SettlementService settlement = settlement(payments);
        ledger.reconciliation = Optional.of(new Reconciliation(0, 1, 0));
        settlement.settlePaidPayments();
        settlement.liftPayoutStop("jay", "checked the entry");

        settlement.settlePaidPayments();

        assertThat(banking.askedIds).isEmpty();
        assertThat(settlement.latestPayoutStop()).hasValueSatisfying(stop -> assertThat(stop.active()).isTrue());
    }

    @Test
    void liftingWhenSettlementPaysOutIsRefused() {
        SettlementService settlement = settlement(new PaidPayments());

        assertThatThrownBy(() -> settlement.liftPayoutStop("jay", "nothing to lift"))
                .isInstanceOfSatisfying(PaymentRejectedException.class, refused -> assertThat(refused.reason()).isEqualTo(Reason.PAYOUTS_NOT_STOPPED));
    }

    private SettlementService settlement(PaidPayments payments) {
        return new SettlementService(payments, ledger, banking, payouts, flow, stops);
    }

    private static Payment paid(long paymentId, String merchant, long payout) {
        return new Payment(paymentId, new RequestId("r-" + paymentId), "7", merchant, payout + 300, new FeeRate(300),
                new Charge(300, payout), PaymentStatus.PAID, Instant.EPOCH, Instant.EPOCH);
    }

    private record Transfer(BankAccount to, long amount) {
    }

    private static final class RecordingBanking implements BankingPort {
        private final Map<String, BankAccount> accounts;
        private final Set<BankAccount> silent = new HashSet<>();
        private final Set<BankAccount> refused = new HashSet<>();
        private final Map<String, PayoutStatus> answered = new HashMap<>();
        private final Map<String, Transfer> bound = new HashMap<>();
        private final List<Transfer> transfers = new ArrayList<>();
        private final List<String> askedIds = new ArrayList<>();

        RecordingBanking(Map<String, BankAccount> accounts) {
            this.accounts = new HashMap<>(accounts);
        }

        void register(String membershipId, BankAccount account) {
            accounts.put(membershipId, account);
        }

        void silence(BankAccount account) {
            silent.add(account);
        }

        void refuse(BankAccount account) {
            refused.add(account);
        }

        void answerAgain() {
            silent.clear();
        }

        void alreadyPaid(String requestId, BankAccount to, long amount) {
            bound.put(requestId, new Transfer(to, amount));
            answered.put(requestId, PayoutStatus.PAID);
            transfers.add(new Transfer(to, amount));
        }

        @Override
        public Optional<BankAccount> getRegisteredBankAccount(String membershipId) {
            return Optional.ofNullable(accounts.get(membershipId));
        }

        @Override
        public PayoutStatus pay(String requestId, BankAccount to, long amount) {
            askedIds.add(requestId);
            Transfer transfer = new Transfer(to, amount);
            if (!bound.computeIfAbsent(requestId, id -> transfer).equals(transfer)) {
                return PayoutStatus.UNCONFIRMED;
            }
            PayoutStatus outcome = answered.computeIfAbsent(requestId, id -> {
                if (refused.contains(to)) {
                    return PayoutStatus.REFUSED;
                }
                transfers.add(transfer);
                return PayoutStatus.PAID;
            });
            return silent.contains(to) ? PayoutStatus.UNCONFIRMED : outcome;
        }
    }

    private static final class StoredPayouts implements PayoutAttemptPort {
        private final Map<Long, PayoutAttempt> current = new HashMap<>();
        private final Map<String, PayoutStatus> statuses = new LinkedHashMap<>();

        @Override
        public PayoutAttempt current(Payment payment, BankAccount account) {
            return current.computeIfAbsent(payment.paymentId(), id -> claimed(new PayoutAttempt(id, 1, account)));
        }

        @Override
        public PayoutAttempt next(PayoutAttempt refused, Payment payment, BankAccount account) {
            return current.compute(payment.paymentId(), (id, attempt) -> attempt.attempt() == refused.attempt()
                    ? claimed(new PayoutAttempt(id, refused.attempt() + 1, account))
                    : attempt);
        }

        @Override
        public void answered(PayoutAttempt attempt, PayoutStatus answer) {
            statuses.replace(attempt.requestId(), PayoutStatus.UNCONFIRMED, answer);
        }

        private PayoutAttempt claimed(PayoutAttempt attempt) {
            statuses.put(attempt.requestId(), PayoutStatus.UNCONFIRMED);
            return attempt;
        }
    }

    private static final class RecordingFlow implements SettlementFlowPort {
        private final List<String> reports = new ArrayList<>();

        @Override
        public void waitingForAccount(Payment payment) {
            reports.add("waiting for an account " + payment.paymentId());
        }

        @Override
        public void started(Payment payment) {
            reports.add("started " + payment.paymentId());
        }

        @Override
        public void paidOut(Payment payment, PayoutStatus payout) {
            reports.add("paid out " + payment.paymentId() + " " + payout);
        }

        @Override
        public void settled(Payment payment) {
            reports.add("settled " + payment.paymentId());
        }
    }

    private static final class StoredStops implements PayoutStopPort {
        private final List<PayoutStop> stops = new ArrayList<>();

        @Override
        public Optional<PayoutStop> latest() {
            return stops.isEmpty() ? Optional.empty() : Optional.of(stops.getLast());
        }

        @Override
        public void stop(String reason) {
            if (latest().filter(PayoutStop::active).isEmpty()) {
                stops.add(new PayoutStop(reason, Instant.now(), null));
            }
        }

        @Override
        public Optional<PayoutStop> lift(String liftedBy, String reason) {
            return latest().filter(PayoutStop::active).map(stop -> {
                PayoutStop lifted = new PayoutStop(stop.reason(), stop.stoppedAt(), new PayoutStop.Lift(liftedBy, reason, Instant.now()));
                stops.set(stops.size() - 1, lifted);
                return lifted;
            });
        }
    }

    private static final class Ledger implements MoneyPort {
        private final Set<Long> recorded = new LinkedHashSet<>();
        private final Set<Long> confirmed = new LinkedHashSet<>();
        private Optional<Reconciliation> reconciliation = BALANCED;
        private boolean loseTheNextRecord;
        private boolean loseTheNextConfirmation;
        private int reads;

        @Override
        public Optional<Reconciliation> reconcile() {
            reads++;
            return reconciliation;
        }

        void loseTheNextRecord() {
            loseTheNextRecord = true;
        }

        void loseTheNextConfirmation() {
            loseTheNextConfirmation = true;
        }

        @Override
        public Debit decreaseMoney(Payment payment) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean recordPayout(Payment payment) {
            if (loseTheNextRecord) {
                loseTheNextRecord = false;
                return false;
            }
            recorded.add(payment.paymentId());
            return true;
        }

        @Override
        public boolean confirmPayout(Payment payment) {
            if (loseTheNextConfirmation || !recorded.contains(payment.paymentId())) {
                loseTheNextConfirmation = false;
                return false;
            }
            confirmed.add(payment.paymentId());
            return true;
        }
    }

    private static final class PaidPayments implements PaymentPort {
        private final Map<Long, Payment> paid = new LinkedHashMap<>();
        private final Map<Long, Payment> staleInTheList = new LinkedHashMap<>();
        private final List<Long> settled = new ArrayList<>();

        PaidPayments(Payment... payments) {
            for (Payment payment : payments) {
                paid.put(payment.paymentId(), payment);
            }
        }

        void settledElsewhere(long paymentId) {
            staleInTheList.put(paymentId, paid.remove(paymentId));
        }

        List<Payment> paid() {
            return List.copyOf(paid.values());
        }

        @Override
        public List<Payment> findPayable() {
            List<Payment> listed = new ArrayList<>(staleInTheList.values());
            listed.addAll(paid.values());
            return listed;
        }

        @Override
        public boolean settle(long paymentId) {
            if (paid.remove(paymentId) == null) {
                return false;
            }
            settled.add(paymentId);
            return true;
        }

        @Override
        public Optional<Payment> findByRequestId(RequestId requestId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Payment claim(NewPayment payment) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Payment conclude(long paymentId, PaymentStatus outcome) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<Payment> find(long paymentId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Payment> findPaidBy(String membershipId, int limit) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<SweptPayment> sweep(Duration retryAfter, int attempts) {
            throw new UnsupportedOperationException();
        }
    }
}
