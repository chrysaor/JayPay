package com.jaypay.payment.application.service;

import com.jaypay.common.logging.LogRecorder;
import com.jaypay.payment.application.port.out.BankingPort;
import com.jaypay.payment.application.port.out.MoneyPort;
import com.jaypay.payment.application.port.out.PaymentPort;
import com.jaypay.payment.application.port.out.PayoutAttemptPort;
import com.jaypay.payment.application.port.out.SettlementFlowPort;
import com.jaypay.payment.domain.BankAccount;
import com.jaypay.payment.domain.Charge;
import com.jaypay.payment.domain.FeeRate;
import com.jaypay.payment.domain.NewPayment;
import com.jaypay.payment.domain.Payment;
import com.jaypay.payment.domain.PaymentStatus;
import com.jaypay.payment.domain.PayoutAttempt;
import com.jaypay.payment.domain.PayoutStatus;
import com.jaypay.payment.domain.RequestId;
import org.junit.jupiter.api.Test;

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

import static org.assertj.core.api.Assertions.assertThat;

class SettlementServiceTest {

    private static final BankAccount FIRST_MERCHANT_ACCOUNT = new BankAccount("jaybank", "100-1");
    private static final BankAccount SECOND_MERCHANT_ACCOUNT = new BankAccount("otherbank", "200-2");
    private static final BankAccount NEW_ACCOUNT = new BankAccount("jaybank", "300-1");

    private final RecordingBanking banking = new RecordingBanking(Map.of(
            "11", FIRST_MERCHANT_ACCOUNT,
            "12", SECOND_MERCHANT_ACCOUNT));
    private final RecordingFlow flow = new RecordingFlow();
    private final StoredPayouts payouts = new StoredPayouts();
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

        banking.answerAgain();
        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactlyInAnyOrder(new Transfer(FIRST_MERCHANT_ACCOUNT, 9700), new Transfer(SECOND_MERCHANT_ACCOUNT, 4825));
        assertThat(banking.askedIds).containsExactly("settlement-1", "settlement-2", "settlement-1");
        assertThat(payments.settled).containsExactly(2L, 1L);
    }

    @Test
    void aPayoutTheLedgerDidNotRecordStaysPaidAndTheNextRunRecordsItWithoutPayingAgain() {
        PaidPayments payments = new PaidPayments(paid(1, "11", 9700));
        ledger.loseTheNextRecord();
        SettlementService settlement = settlement(payments);

        settlement.settlePaidPayments();
        assertThat(payments.paid()).extracting(Payment::paymentId).containsExactly(1L);

        settlement.settlePaidPayments();

        assertThat(banking.transfers).containsExactly(new Transfer(FIRST_MERCHANT_ACCOUNT, 9700));
        assertThat(ledger.recorded).containsExactly(1L);
        assertThat(payments.settled).containsExactly(1L);
        assertThat(flow.reports).containsExactly("started 1", "paid out 1 PAID", "started 1", "paid out 1 PAID", "settled 1");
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
        assertThat(ledger.recorded).containsExactly(2L);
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
        ledger.loseTheNextRecord();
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

    private SettlementService settlement(PaidPayments payments) {
        return new SettlementService(payments, ledger, banking, payouts, flow);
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

    private static final class Ledger implements MoneyPort {
        private final Set<Long> recorded = new LinkedHashSet<>();
        private boolean loseTheNextRecord;

        void loseTheNextRecord() {
            loseTheNextRecord = true;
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
