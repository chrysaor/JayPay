package com.jaypay.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jaypay.common.kafka.KafkaTestBroker;
import com.jaypay.payment.application.port.in.SettlementUseCase;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class SettlementTest {

    private static final int CONCURRENT_RUNS = 4;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AtomicLong MERCHANTS = new AtomicLong(9_100_000);
    private static final Map<String, String> ACCOUNTS = new ConcurrentHashMap<>();
    private static final Set<String> ACCOUNT_LOOKUP_FAILING = ConcurrentHashMap.newKeySet();
    private static final Set<String> REFUSING_ACCOUNTS = ConcurrentHashMap.newKeySet();
    private static final Set<String> SILENT_ACCOUNTS = ConcurrentHashMap.newKeySet();
    private static final Set<String> FAILING_ACCOUNTS = ConcurrentHashMap.newKeySet();
    private static final Map<String, String> BOUND = new ConcurrentHashMap<>();
    private static final Map<String, String> ANSWERED = new ConcurrentHashMap<>();
    private static final List<String> SENT_TO_THE_BANK = new CopyOnWriteArrayList<>();
    private static final Set<String> LEDGER_LOSES_THE_NEXT = ConcurrentHashMap.newKeySet();
    private static final List<String> RECORDED_IN_THE_LEDGER = new CopyOnWriteArrayList<>();
    private static final HttpServer JAYPAY = startFakeJayPay();

    @Autowired
    private SettlementUseCase settlement;

    @Autowired
    private JdbcTemplate database;

    @DynamicPropertySource
    static void otherServices(DynamicPropertyRegistry registry) {
        String url = "http://127.0.0.1:" + JAYPAY.getAddress().getPort();
        registry.add("service.banking.url", () -> url);
        registry.add("service.money.url", () -> url);
        registry.add("spring.kafka.bootstrap-servers", KafkaTestBroker::bootstrapServers);
    }

    @AfterAll
    static void stopFakeJayPay() {
        JAYPAY.stop(0);
    }

    @Test
    void concurrentAndRepeatedRunsPayEachPaymentOnceAfterTheBankAnswersAgain() throws Exception {
        String first = merchant();
        String second = merchant();
        long one = paid(first, 9700);
        long two = paid(second, 4825);
        long three = paid(first, 194);
        SILENT_ACCOUNTS.addAll(Set.of(account(first), account(second)));

        settlement.settlePaidPayments();
        assertThat(statusOf(one, two, three)).containsOnly("PAID");
        SILENT_ACCOUNTS.removeAll(Set.of(account(first), account(second)));
        runConcurrently();
        settlement.settlePaidPayments();
        settlement.settlePaidPayments();

        assertThat(statusOf(one, two, three)).containsOnly("SETTLED");
        assertThat(sentFor(first, second)).containsExactlyInAnyOrder(
                account(first) + ":9700 SUCCEEDED", account(second) + ":4825 SUCCEEDED", account(first) + ":194 SUCCEEDED");
        assertThat(RECORDED_IN_THE_LEDGER).containsOnlyOnce(String.valueOf(one), String.valueOf(two), String.valueOf(three));
        for (long payment : List.of(one, two, three)) {
            List<JsonNode> steps = flowSteps("settlement-" + payment);
            assertThat(steps.stream().map(step -> step.get("step").asText()).distinct())
                    .as("settlement-" + payment).containsExactly("SETTLEMENT_STARTED", "MERCHANT_PAID_OUT", "PAYMENT_SETTLED");
            assertThat(steps).allSatisfy(step -> {
                assertThat(step.get("flowType").asText()).isEqualTo("SETTLEMENT");
                assertThat(step.get("service").asText()).isEqualTo("payment-service");
                assertThat(step.get("outcome").asText()).isEqualTo("SUCCEEDED");
                assertThat(step.toString()).doesNotContain(account(first), account(second), "jaybank");
            });
        }
        JsonNode settled = flowSteps("settlement-" + two).getLast();
        assertThat(settled.get("membershipId").asText()).isEqualTo(second);
        assertThat(settled.get("amount").asLong()).isEqualTo(4825);
    }

    @Test
    void keepsOnePayoutForEachTransferWithThePaymentItCoversItsAmountItsAccountAndTheBanksAnswer() {
        String merchant = merchant();
        long payment = paid(merchant, 9700);
        SILENT_ACCOUNTS.add(account(merchant));

        settlement.settlePaidPayments();

        assertThat(payoutsOf(payment)).singleElement().satisfies(payout -> {
            assertThat(payout).containsEntry("request_id", "settlement-" + payment)
                    .containsEntry("attempt", 1)
                    .containsEntry("merchant_id", Long.parseLong(merchant))
                    .containsEntry("amount", 9700L)
                    .containsEntry("bank_name", "jaybank")
                    .containsEntry("bank_account_number", account(merchant))
                    .containsEntry("payout_status", "UNCONFIRMED")
                    .containsEntry("answered_at", null);
            assertThat(payout.get("requested_at")).isNotNull();
        });

        SILENT_ACCOUNTS.remove(account(merchant));
        settlement.settlePaidPayments();

        assertThat(payoutsOf(payment)).singleElement().satisfies(payout -> {
            assertThat(payout).containsEntry("payout_status", "PAID");
            assertThat(payout.get("answered_at")).isNotNull();
        });
    }

    @Test
    void aPaymentWhoseAccountLookupFailsWith5xxStaysPaidAndTheNextRunPaysOnce() {
        String merchant = merchant();
        long payment = paid(merchant, 9700);
        ACCOUNT_LOOKUP_FAILING.add(merchant);

        settlement.settlePaidPayments();

        assertThat(statusOf(payment)).containsOnly("PAID");
        assertThat(sentFor(merchant)).isEmpty();

        ACCOUNT_LOOKUP_FAILING.remove(merchant);
        settlement.settlePaidPayments();
        settlement.settlePaidPayments();

        assertThat(statusOf(payment)).containsOnly("SETTLED");
        assertThat(sentFor(merchant)).containsExactly(account(merchant) + ":9700 SUCCEEDED");
    }

    @Test
    void aPayoutBankingServiceFailsWith5xxSendsNothingStaysPaidAndTheNextRunPaysOnce() {
        String merchant = merchant();
        long payment = paid(merchant, 9700);
        FAILING_ACCOUNTS.add(account(merchant));

        settlement.settlePaidPayments();

        assertThat(statusOf(payment)).containsOnly("PAID");
        assertThat(sentFor(merchant)).isEmpty();

        FAILING_ACCOUNTS.remove(account(merchant));
        settlement.settlePaidPayments();
        settlement.settlePaidPayments();

        assertThat(statusOf(payment)).containsOnly("SETTLED");
        assertThat(sentFor(merchant)).containsExactly(account(merchant) + ":9700 SUCCEEDED");
    }

    @Test
    void aPayoutTheLedgerDidNotRecordStaysPaidAndTheNextRunRecordsItWithoutPayingAgain() {
        String merchant = merchant();
        long payment = paid(merchant, 9700);
        LEDGER_LOSES_THE_NEXT.add(String.valueOf(payment));

        settlement.settlePaidPayments();

        assertThat(statusOf(payment)).containsOnly("PAID");
        assertThat(payoutsOf(payment)).singleElement().satisfies(payout -> assertThat(payout).containsEntry("payout_status", "PAID"));

        settlement.settlePaidPayments();
        settlement.settlePaidPayments();

        assertThat(statusOf(payment)).containsOnly("SETTLED");
        assertThat(sentFor(merchant)).containsExactly(account(merchant) + ":9700 SUCCEEDED");
        assertThat(RECORDED_IN_THE_LEDGER).containsOnlyOnce(String.valueOf(payment));
    }

    @Test
    void aRefusedPayoutLandsOnTheNewAccountOnceAndAPayoutAlreadySentIsNeverSentToTheNewAccount() throws Exception {
        String refused = merchant();
        String unrecorded = merchant();
        String silent = merchant();
        long refusedPayment = paid(refused, 9700);
        long unrecordedPayment = paid(unrecorded, 4825);
        long silentPayment = paid(silent, 194);
        REFUSING_ACCOUNTS.add(account(refused));
        LEDGER_LOSES_THE_NEXT.add(String.valueOf(unrecordedPayment));
        SILENT_ACCOUNTS.add(account(silent));

        settlement.settlePaidPayments();
        assertThat(statusOf(refusedPayment, unrecordedPayment, silentPayment)).containsOnly("PAID");
        assertThat(sentFor(refused, unrecorded, silent)).containsExactlyInAnyOrder(
                account(refused) + ":9700 FAILED", account(unrecorded) + ":4825 SUCCEEDED", account(silent) + ":194 SUCCEEDED");

        for (String merchant : List.of(refused, unrecorded, silent)) {
            ACCOUNTS.put(merchant, "200-" + merchant);
        }
        settlement.settlePaidPayments();
        SILENT_ACCOUNTS.remove("100-" + silent);
        runConcurrently();
        settlement.settlePaidPayments();
        settlement.settlePaidPayments();

        assertThat(statusOf(refusedPayment, unrecordedPayment, silentPayment)).containsOnly("SETTLED");
        assertThat(sentFor(refused, unrecorded, silent)).containsExactlyInAnyOrder(
                "100-" + refused + ":9700 FAILED", "200-" + refused + ":9700 SUCCEEDED",
                "100-" + unrecorded + ":4825 SUCCEEDED", "100-" + silent + ":194 SUCCEEDED");
        assertThat(payoutsOf(refusedPayment)).extracting(payout -> payout.get("request_id") + " " + payout.get("attempt") + " "
                        + payout.get("bank_account_number") + " " + payout.get("payout_status"))
                .containsExactly("settlement-" + refusedPayment + " 1 100-" + refused + " REFUSED",
                        "settlement-" + refusedPayment + "-2 2 200-" + refused + " PAID");
    }

    private void runConcurrently() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_RUNS)) {
            List<Future<?>> runs = new CopyOnWriteArrayList<>();
            for (int i = 0; i < CONCURRENT_RUNS; i++) {
                runs.add(pool.submit(settlement::settlePaidPayments));
            }
            for (Future<?> run : runs) {
                run.get();
            }
        }
    }

    private long paid(String merchant, long payout) {
        return database.queryForObject("""
                INSERT INTO payment (request_id, request_membership_id, franchise_id, request_price, fee_rate_basis_points, fee, payout,
                                     payment_status, requested_at, approved_at)
                VALUES (?, 7, ?, ?, 300, 300, ?, 'PAID', now(), now())
                RETURNING payment_id""", Long.class, "settlement-test-" + merchant + "-" + payout, Long.parseLong(merchant), payout + 300, payout);
    }

    private List<String> statusOf(Long... payments) {
        return List.of(payments).stream()
                .map(payment -> database.queryForObject("SELECT payment_status FROM payment WHERE payment_id = ?", String.class, payment))
                .toList();
    }

    private List<Map<String, Object>> payoutsOf(long payment) {
        return database.queryForList("""
                SELECT payout.*, payout_payment.attempt FROM payout JOIN payout_payment ON payout_payment.payout_id = payout.payout_id
                WHERE payout_payment.payment_id = ? ORDER BY payout_payment.attempt""", payment);
    }

    private static String merchant() {
        String merchant = String.valueOf(MERCHANTS.incrementAndGet());
        ACCOUNTS.put(merchant, "100-" + merchant);
        return merchant;
    }

    private static String account(String merchant) {
        return ACCOUNTS.get(merchant);
    }

    private static List<String> sentFor(String... merchants) {
        return SENT_TO_THE_BANK.stream()
                .filter(sent -> List.of(merchants).stream().anyMatch(merchant -> sent.matches("\\d+-" + merchant + ":.*")))
                .toList();
    }

    private static List<JsonNode> flowSteps(String settlementId) {
        return KafkaTestBroker.awaitValues("jaypay.flow.events", settlementId,
                        values -> values.stream().anyMatch(value -> value.contains("\"PAYMENT_SETTLED\"")), Duration.ofSeconds(30))
                .stream().map(SettlementTest::readJson).toList();
    }

    private static JsonNode readJson(String value) {
        try {
            return JSON.readTree(value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static HttpServer startFakeJayPay() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(Executors.newFixedThreadPool(CONCURRENT_RUNS * 2));
            server.createContext("/banking/account/", exchange -> {
                String member = exchange.getRequestURI().getPath().substring("/banking/account/".length());
                if (ACCOUNT_LOOKUP_FAILING.contains(member)) {
                    respond(exchange, 500, "{\"status\":500}");
                    return;
                }
                respond(exchange, 200, "{\"membershipId\":\"" + member + "\",\"bankName\":\"jaybank\",\"bankAccountNumber\":\""
                        + ACCOUNTS.getOrDefault(member, "100-" + member) + "\",\"linkedStatusIsValid\":true}");
            });
            server.createContext("/banking/firmbanking/request", SettlementTest::firmBanking);
            server.createContext("/ledger/payouts", exchange -> {
                JsonNode payout = JSON.readTree(exchange.getRequestBody().readAllBytes());
                String paymentId = payout.get("paymentId").asText();
                if (LEDGER_LOSES_THE_NEXT.remove(paymentId)) {
                    respond(exchange, 503, "{}");
                    return;
                }
                synchronized (RECORDED_IN_THE_LEDGER) {
                    if (!RECORDED_IN_THE_LEDGER.contains(paymentId)) {
                        RECORDED_IN_THE_LEDGER.add(paymentId);
                    }
                }
                respond(exchange, 200, payout.toString());
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static synchronized void firmBanking(HttpExchange exchange) throws IOException {
        JsonNode request = JSON.readTree(exchange.getRequestBody().readAllBytes());
        String requestId = request.get("requestId").asText();
        String account = request.get("toBankAccountNumber").asText();
        if (FAILING_ACCOUNTS.contains(account)) {
            respond(exchange, 500, "{\"status\":500}");
            return;
        }
        String transfer = account + ":" + request.get("moneyAmount").asLong();
        if (!BOUND.computeIfAbsent(requestId, id -> transfer).equals(transfer)) {
            respond(exchange, 409, "{\"error\":\"REQUEST_ID_REUSED\",\"message\":\"reused\"}");
            return;
        }
        if (!ANSWERED.containsKey(requestId)) {
            String status = REFUSING_ACCOUNTS.contains(account) ? "FAILED" : "SUCCEEDED";
            ANSWERED.put(requestId, status);
            SENT_TO_THE_BANK.add(transfer + " " + status);
        }
        if (SILENT_ACCOUNTS.contains(account)) {
            respond(exchange, 503, "{\"error\":\"TRANSFER_NOT_CONFIRMED\",\"message\":\"no answer\"}");
            return;
        }
        respond(exchange, 200, "{\"requestId\":\"" + requestId + "\",\"transferStatus\":\"" + ANSWERED.get(requestId) + "\"}");
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
