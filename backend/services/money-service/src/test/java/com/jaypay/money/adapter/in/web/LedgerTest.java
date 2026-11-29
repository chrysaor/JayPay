package com.jaypay.money.adapter.in.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jaypay.common.kafka.KafkaTestBroker;
import com.jaypay.money.application.port.in.ChangeMoneyCommand;
import com.jaypay.money.application.port.in.ChangeMoneyUseCase;
import com.jaypay.money.domain.MoneyAmount;
import com.jaypay.money.domain.RequestId;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class LedgerTest {

    private static final int CONCURRENT_REQUESTS = 16;
    private static final AtomicLong MEMBERS = new AtomicLong(60000);
    private static final AtomicLong PAYMENTS = new AtomicLong(60000);
    private static final List<String> ACCOUNTS = List.of("bank", "wallets", "merchantPayables", "feeRevenue", "walletBalances", "difference");
    private static final HttpServer MEMBERSHIP = startMembershipService();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Duration PATIENCE = Duration.ofSeconds(30);

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate database;

    @Autowired
    private ChangeMoneyUseCase changeMoneyUseCase;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void membershipService(DynamicPropertyRegistry registry) {
        registry.add("service.membership.url", () -> "http://127.0.0.1:" + MEMBERSHIP.getAddress().getPort());
        registry.add("spring.kafka.bootstrap-servers", KafkaTestBroker::bootstrapServers);
    }

    @AfterAll
    static void stopMembershipService() {
        MEMBERSHIP.stop(0);
    }

    @Test
    void aTopUpMovesMoneyFromTheBankIntoTheWallet() throws Exception {
        JsonNode before = reconciliation();

        change("/money/increase", UUID.randomUUID().toString(), member(), 10000);

        assertThat(changeSince(before)).isEqualTo(Map.of("bank", 10000L, "wallets", 10000L, "merchantPayables", 0L,
                "feeRevenue", 0L, "walletBalances", 10000L, "difference", 0L));
    }

    @Test
    void aPaymentMovesMoneyFromTheWalletToThePayablesOfTheMerchantAndTheFeeRevenue() throws Exception {
        String payer = memberWithBalance(10000);
        JsonNode before = reconciliation();

        JsonNode paid = pay(UUID.randomUUID().toString(), payer, member(), 3000, "90");

        assertThat(paid.get("moneyChangingResultStatus").asInt()).isEqualTo(1);
        assertThat(changeSince(before)).isEqualTo(Map.of("bank", 0L, "wallets", -3000L, "merchantPayables", 2910L,
                "feeRevenue", 90L, "walletBalances", -3000L, "difference", 0L));
    }

    @Test
    void aPayoutMovesMoneyFromThePayablesOfTheMerchantOutOfTheBankOnce() throws Exception {
        String merchant = member();
        String debit = UUID.randomUUID().toString();
        pay(debit, memberWithBalance(10000), merchant, 3000, "90");
        String paymentId = String.valueOf(PAYMENTS.incrementAndGet());
        JsonNode before = reconciliation();

        JsonNode recorded = payout(paymentId, debit, merchant, 2910);
        assertThat(payout(paymentId, debit, merchant, 2910)).isEqualTo(recorded);

        assertThat(recorded.get("paymentId").asText()).isEqualTo(paymentId);
        assertThat(changeSince(before)).isEqualTo(Map.of("bank", -2910L, "wallets", 0L, "merchantPayables", -2910L,
                "feeRevenue", 0L, "walletBalances", 0L, "difference", 0L));
        assertThat(payablesOf(merchant)).isZero();
    }

    @Test
    void aPayoutOfAPaymentTakenBeforeTheLedgerFirstOpensItsPayablesFromTheBankOnce() throws Exception {
        String merchant = member();
        String paymentId = String.valueOf(PAYMENTS.incrementAndGet());
        JsonNode before = reconciliation();

        JsonNode recorded = payout(paymentId, "payment-" + paymentId + "-decrease", merchant, 2910);
        long linesOfTheFirstPayout = payablesLinesOf(merchant);
        assertThat(payout(paymentId, "payment-" + paymentId + "-decrease", merchant, 2910)).isEqualTo(recorded);

        assertThat(changeSince(before)).allSatisfy((account, change) -> assertThat(change).as(account).isZero());
        assertThat(payablesOf(merchant)).isZero();
        assertThat(payablesLinesOf(merchant)).isEqualTo(linesOfTheFirstPayout).isEqualTo(2);
    }

    @Test
    void aPayoutOfAPaymentWhoseDebitNamedNoMerchantOpensItsPayablesFromTheBank() throws Exception {
        String merchant = member();
        String debit = UUID.randomUUID().toString();
        change("/money/decrease", debit, memberWithBalance(5000), 3000);
        JsonNode before = reconciliation();

        payout(String.valueOf(PAYMENTS.incrementAndGet()), debit, merchant, 2910);

        assertThat(changeSince(before)).allSatisfy((account, change) -> assertThat(change).as(account).isZero());
        assertThat(payablesOf(merchant)).isZero();
    }

    @Test
    void refusesAPayoutThatReusesAPaymentForAnotherMerchantOrAmount() throws Exception {
        String merchant = member();
        String paymentId = String.valueOf(PAYMENTS.incrementAndGet());
        String debit = "payment-" + paymentId + "-decrease";
        payout(paymentId, debit, merchant, 2910);
        JsonNode before = reconciliation();

        for (String body : List.of(payoutBody(paymentId, debit, merchant, "2911"), payoutBody(paymentId, debit, member(), "2910"))) {
            HttpResponse<String> refused = post("/ledger/payouts", body);

            assertThat(refused.statusCode()).isEqualTo(409);
            assertThat(JSON.readTree(refused.body()).get("error").asText()).isEqualTo("PAYOUT_RECORDED_OTHERWISE");
        }
        assertThat(changeSince(before)).allSatisfy((account, change) -> assertThat(change).as(account).isZero());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"paymentId\":\"x1\",\"debitRequestId\":\"d-1\",\"merchantId\":\"5\",\"amount\":10",
            "\"paymentId\":\"1\",\"merchantId\":\"5\",\"amount\":10", "\"paymentId\":\"1\",\"debitRequestId\":\"d:1\",\"merchantId\":\"5\",\"amount\":10",
            "\"paymentId\":\"1\",\"debitRequestId\":\"d-1\",\"merchantId\":\"m\",\"amount\":10",
            "\"paymentId\":\"1\",\"debitRequestId\":\"d-1\",\"merchantId\":\"5\",\"amount\":0"})
    void refusesAPayoutWithoutAPaymentItsDebitAMerchantAndAnAmount(String fields) throws Exception {
        HttpResponse<String> refused = post("/ledger/payouts", "{" + fields + "}");

        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(JSON.readTree(refused.body()).get("error").asText())
                .isIn("INVALID_PAYMENT_ID", "INVALID_REQUEST_ID", "INVALID_MEMBERSHIP_ID", "INVALID_AMOUNT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "3001", "1.5", "\"ten\""})
    void refusesAPaymentWhoseFeeIsNotAWholeNumberUpToThePriceAndChangesNothing(String fee) throws Exception {
        String payer = memberWithBalance(5000);
        JsonNode before = reconciliation();

        HttpResponse<String> refused = post("/money/decrease", paymentBody(UUID.randomUUID().toString(), payer, member(), 3000, fee));

        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(JSON.readTree(refused.body()).get("error").asText()).isIn("INVALID_FEE", "INVALID_REQUEST");
        assertThat(changeSince(before)).allSatisfy((account, change) -> assertThat(change).as(account).isZero());
    }

    @Test
    void aDecreaseWithoutAMerchantSendsTheMoneyOutOfTheBankAndAnIncreaseBringsItBack() throws Exception {
        String sender = memberWithBalance(5000);
        JsonNode before = reconciliation();

        change("/money/decrease", UUID.randomUUID().toString(), sender, 2000);
        change("/money/increase", UUID.randomUUID().toString(), member(), 2000);

        assertThat(changeSince(before)).allSatisfy((account, change) -> assertThat(change).as(account).isZero());
    }

    @Test
    void aRefundTakesBackExactlyWhatItsDecreaseRecorded() throws Exception {
        String payer = memberWithBalance(5000);
        String decrease = UUID.randomUUID().toString();
        pay(decrease, payer, member(), 3000, "90");
        JsonNode before = reconciliation();

        refund(UUID.randomUUID().toString(), decrease);

        assertThat(changeSince(before)).isEqualTo(Map.of("bank", 0L, "wallets", 3000L, "merchantPayables", -2910L,
                "feeRevenue", -90L, "walletBalances", 3000L, "difference", 0L));
    }

    @Test
    void aRefusedChangeRecordsNothing() throws Exception {
        String payer = memberWithBalance(1000);
        JsonNode before = reconciliation();

        JsonNode refused = pay(UUID.randomUUID().toString(), payer, member(), 3000, "90");

        assertThat(refused.get("moneyChangingResultStatus").asInt()).isEqualTo(2);
        assertThat(changeSince(before)).allSatisfy((account, change) -> assertThat(change).as(account).isZero());
    }

    @RepeatedTest(5)
    void concurrentCopiesOfOnePaymentRecordItOnce() throws Exception {
        String payer = memberWithBalance(10000);
        String merchant = member();
        String requestId = UUID.randomUUID().toString();
        JsonNode before = reconciliation();

        concurrently(() -> pay(requestId, payer, merchant, 3000, "90"));

        assertThat(changeSince(before)).isEqualTo(Map.of("bank", 0L, "wallets", -3000L, "merchantPayables", 2910L,
                "feeRevenue", 90L, "walletBalances", -3000L, "difference", 0L));
    }

    @RepeatedTest(5)
    void concurrentCopiesOfOnePayoutRecordItOnce() throws Exception {
        String merchant = member();
        String debit = UUID.randomUUID().toString();
        pay(debit, memberWithBalance(10000), merchant, 3000, "90");
        String paymentId = String.valueOf(PAYMENTS.incrementAndGet());
        JsonNode before = reconciliation();

        concurrently(() -> payout(paymentId, debit, merchant, 2910));

        assertThat(changeSince(before)).isEqualTo(Map.of("bank", -2910L, "wallets", 0L, "merchantPayables", -2910L,
                "feeRevenue", 0L, "walletBalances", 0L, "difference", 0L));
        assertThat(payablesOf(merchant)).isZero();
    }

    @RepeatedTest(5)
    void concurrentCopiesOfOnePayoutOfAPaymentTakenBeforeTheLedgerOpenItsPayablesOnce() throws Exception {
        String merchant = member();
        String paymentId = String.valueOf(PAYMENTS.incrementAndGet());
        JsonNode before = reconciliation();

        concurrently(() -> payout(paymentId, "payment-" + paymentId + "-decrease", merchant, 2910));

        assertThat(changeSince(before)).allSatisfy((account, change) -> assertThat(change).as(account).isZero());
        assertThat(payablesOf(merchant)).isZero();
        assertThat(payablesLinesOf(merchant)).isEqualTo(2);
    }

    @Test
    void aSagaTopUpThatTheBankConfirmedMovesMoneyFromTheBankIntoTheWalletOnce() throws Exception {
        String member = member();
        String requestId = "recharge-" + UUID.randomUUID();
        database.update("INSERT INTO wallet_change (request_id, membership_id, change_type, amount, status, requested_at) "
                + "VALUES (?, ?, 'INCREASE', 700, 'PENDING', now())", requestId, Long.parseLong(member));
        JsonNode before = reconciliation();

        assertThat(changeMoneyUseCase.finishRecharging(new RequestId(requestId))).isTrue();
        assertThat(changeMoneyUseCase.finishRecharging(new RequestId(requestId))).isTrue();

        assertThat(changeSince(before)).isEqualTo(Map.of("bank", 700L, "wallets", 700L, "merchantPayables", 0L,
                "feeRevenue", 0L, "walletBalances", 700L, "difference", 0L));
    }

    @Test
    void aWalletChangedPastTheLedgerShowsAsADifferenceAndAMismatchedWallet() throws Exception {
        String member = memberWithBalance(4000);
        JsonNode before = reconciliation();

        database.update("UPDATE wallet SET balance = balance + 500 WHERE membership_id = ?", Long.parseLong(member));
        try {
            JsonNode after = reconciliation();

            assertThat(changeSince(before)).isEqualTo(Map.of("bank", 0L, "wallets", 0L, "merchantPayables", 0L,
                    "feeRevenue", 0L, "walletBalances", 500L, "difference", -500L));
            assertThat(after.get("mismatchedWalletCount").asLong()).isEqualTo(before.get("mismatchedWalletCount").asLong() + 1);
            assertThat(mismatchOf(after, member)).isEqualTo(Map.of("walletBalance", 4500L, "ledgerBalance", 4000L));
        } finally {
            database.update("UPDATE wallet SET balance = balance - 500 WHERE membership_id = ?", Long.parseLong(member));
        }
        assertThat(mismatchOf(reconciliation(), member)).isEmpty();
    }

    @RepeatedTest(5)
    void aTopUpThatCommitsWhileTheReconciliationIsReadShowsNoDifference() throws Exception {
        String member = member();
        JsonNode before = reconciliation();

        CompletableFuture<JsonNode> reading = new TransactionTemplate(transactionManager).execute(topUp -> {
            database.execute("LOCK TABLE wallet IN ACCESS EXCLUSIVE MODE");
            CompletableFuture<JsonNode> read = CompletableFuture.supplyAsync(this::reconciliationOrFail);
            waitUntilAReadOfTheWalletsWaits();
            changeMoneyUseCase.increaseMoney(new ChangeMoneyCommand(new RequestId(UUID.randomUUID().toString()), member, new MoneyAmount(10000)));
            return read;
        });
        JsonNode during = reading.get(PATIENCE.toSeconds(), TimeUnit.SECONDS);

        assertThat(during.get("difference").asLong()).isEqualTo(before.get("difference").asLong());
        assertThat(during.get("mismatchedWalletCount").asLong()).isEqualTo(before.get("mismatchedWalletCount").asLong());
        assertThat(changeSince(before)).isEqualTo(Map.of("bank", 10000L, "wallets", 10000L, "merchantPayables", 0L,
                "feeRevenue", 0L, "walletBalances", 10000L, "difference", 0L));
    }

    @Test
    void everyEntryIsBalanced() throws Exception {
        pay(UUID.randomUUID().toString(), memberWithBalance(5000), member(), 3000, "90");

        assertThat(reconciliation().get("unbalancedEntries").asLong()).isZero();
    }

    private static Map<String, Long> mismatchOf(JsonNode reconciliation, String member) {
        for (JsonNode wallet : reconciliation.get("mismatchedWallets")) {
            if (wallet.get("membershipId").asText().equals(member)) {
                return Map.of("walletBalance", wallet.get("walletBalance").asLong(), "ledgerBalance", wallet.get("ledgerBalance").asLong());
            }
        }
        return Map.of();
    }

    private Map<String, Long> changeSince(JsonNode before) throws Exception {
        JsonNode after = reconciliation();
        Map<String, Long> change = new HashMap<>();
        for (String account : ACCOUNTS) {
            change.put(account, after.get(account).asLong() - before.get(account).asLong());
        }
        return change;
    }

    private void waitUntilAReadOfTheWalletsWaits() {
        long until = System.nanoTime() + PATIENCE.toNanos();
        while (database.queryForObject("SELECT count(*) FROM pg_locks WHERE relation = 'wallet'::regclass AND NOT granted", Long.class) == 0) {
            assertThat(System.nanoTime()).as("a read of the wallets waits for the lock").isLessThan(until);
            LockSupport.parkNanos(Duration.ofMillis(10).toNanos());
        }
    }

    private JsonNode reconciliationOrFail() {
        try {
            return reconciliation();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode reconciliation() throws Exception {
        HttpResponse<String> response = HTTP.send(HttpRequest.newBuilder(uri("/ledger/reconciliation")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private String member() {
        return String.valueOf(MEMBERS.incrementAndGet());
    }

    private String memberWithBalance(long balance) throws Exception {
        String member = member();
        change("/money/increase", UUID.randomUUID().toString(), member, balance);
        return member;
    }

    private JsonNode pay(String requestId, String payer, String merchant, long price, String fee) throws Exception {
        HttpResponse<String> response = post("/money/decrease", paymentBody(requestId, payer, merchant, price, fee));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static String paymentBody(String requestId, String payer, String merchant, long price, String fee) {
        return "{\"requestId\":\"" + requestId + "\",\"targetMembershipId\":\"" + payer + "\",\"amount\":" + price
                + ",\"merchantId\":\"" + merchant + "\",\"fee\":" + fee + "}";
    }

    private JsonNode payout(String paymentId, String debitRequestId, String merchant, long amount) throws Exception {
        HttpResponse<String> response = post("/ledger/payouts", payoutBody(paymentId, debitRequestId, merchant, String.valueOf(amount)));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static String payoutBody(String paymentId, String debitRequestId, String merchant, String amount) {
        return "{\"paymentId\":\"" + paymentId + "\",\"debitRequestId\":\"" + debitRequestId + "\",\"merchantId\":\"" + merchant
                + "\",\"amount\":" + amount + "}";
    }

    private long payablesOf(String merchant) {
        return database.queryForObject("SELECT coalesce(-sum(amount), 0) FROM ledger_line WHERE account_type = 'MERCHANT_PAYABLES' AND account_owner = ?",
                Long.class, merchant);
    }

    private long payablesLinesOf(String merchant) {
        return database.queryForObject("SELECT count(*) FROM ledger_line WHERE account_type = 'MERCHANT_PAYABLES' AND account_owner = ?",
                Long.class, merchant);
    }

    private void refund(String requestId, String refundedRequestId) throws Exception {
        HttpResponse<String> response = post("/money/refund", "{\"requestId\":\"" + requestId + "\",\"refundedRequestId\":\"" + refundedRequestId + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private void change(String path, String requestId, String member, long amount) throws Exception {
        HttpResponse<String> response = post(path, "{\"requestId\":\"" + requestId + "\",\"targetMembershipId\":\"" + member
                + "\",\"amount\":" + amount + "}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(JSON.readTree(response.body()).get("moneyChangingResultStatus").asInt()).isEqualTo(1);
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private interface Call {
        JsonNode call() throws Exception;
    }

    private static void concurrently(Call request) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_REQUESTS)) {
            List<Future<JsonNode>> pending = new ArrayList<>();
            for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
                pending.add(pool.submit(() -> {
                    start.await();
                    return request.call();
                }));
            }
            start.countDown();
            for (Future<JsonNode> result : pending) {
                result.get();
            }
        }
    }

    private static HttpServer startMembershipService() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(Executors.newFixedThreadPool(CONCURRENT_REQUESTS));
            server.createContext("/memberships/", exchange -> {
                String membershipId = exchange.getRequestURI().getPath().substring("/memberships/".length());
                byte[] body = ("{\"membershipId\":\"" + membershipId + "\",\"name\":\"Member\",\"email\":\"member@example.com\","
                        + "\"address\":\"Seocho\",\"valid\":true,\"corp\":false,\"refreshToken\":\"\"}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
