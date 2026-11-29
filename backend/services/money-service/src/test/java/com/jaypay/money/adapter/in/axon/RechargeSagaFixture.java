package com.jaypay.money.adapter.in.axon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jaypay.common.event.CheckMembershipCommand;
import com.jaypay.common.event.CheckRegisteredBankAccountCommand;
import com.jaypay.common.event.CheckedMembershipEvent;
import com.jaypay.common.event.CheckedRegisteredBankAccountEvent;
import com.jaypay.common.event.RequestFirmBankingCommand;
import com.jaypay.common.event.RequestFirmBankingFinishedEvent;
import com.jaypay.common.event.RollbackFirmBankingFinishedEvent;
import com.jaypay.common.event.RollbackFirmBankingRefusedEvent;
import com.jaypay.common.event.RollbackFirmBankingRequestCommand;
import com.jaypay.common.event.RollbackFirmBankingUnconfirmedEvent;
import com.jaypay.common.event.WalletRechargedEvent;
import com.jaypay.common.kafka.KafkaTestBroker;
import com.jaypay.money.adapter.out.persistence.MemberMoneyJpaEntity;
import com.jaypay.money.adapter.out.persistence.MoneyChangingRequestJpaEntity;
import com.jaypay.money.adapter.out.persistence.SpringDataMemberMoneyRepository;
import com.jaypay.money.adapter.out.persistence.SpringDataMoneyChangingRequestRepository;
import com.jaypay.money.domain.MoneyChangingRequest.MoneyChangingStatus;
import com.sun.net.httpserver.HttpServer;
import org.axonframework.commandhandling.CommandHandler;
import org.axonframework.eventhandling.EventHandler;
import org.axonframework.eventhandling.gateway.EventGateway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(RechargeSagaFixture.OtherServicesOverAxon.class)
abstract class RechargeSagaFixture {

    static final ObjectMapper JSON = new ObjectMapper();
    static final Duration PATIENCE = Duration.ofSeconds(20);
    static final AtomicInteger MEMBERS = new AtomicInteger(500);
    static final Set<String> WITHOUT_ACCOUNT = ConcurrentHashMap.newKeySet();
    static final Set<String> ACCOUNT_LOOKUP_DROPPED = ConcurrentHashMap.newKeySet();
    static final Set<String> ACCOUNT_LOOKUP_FAILING = ConcurrentHashMap.newKeySet();
    private static final HttpServer OTHER_SERVICES = startOtherServices();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    SpringDataMemberMoneyRepository wallets;

    @Autowired
    SpringDataMoneyChangingRequestRepository changes;

    @Autowired
    FakeBanking banking;

    @Autowired
    FakeMembership membership;

    @Autowired
    WalletRecharges walletRecharges;

    @DynamicPropertySource
    static void otherServices(DynamicPropertyRegistry registry) {
        String url = "http://127.0.0.1:" + OTHER_SERVICES.getAddress().getPort();
        registry.add("service.membership.url", () -> url);
        registry.add("service.banking.url", () -> url);
        registry.add("spring.kafka.bootstrap-servers", KafkaTestBroker::bootstrapServers);
    }

    String memberWithWallet() throws Exception {
        String member = String.valueOf(MEMBERS.incrementAndGet());
        mockMvc.perform(post("/money/create-member-money").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"membershipId\":\"" + member + "\"}"))
                .andExpect(status().isOk());
        assertThat(wallets.findByMembershipId(Long.parseLong(member)).orElseThrow().getAggregateIdentifier()).isNotBlank();
        return member;
    }

    JsonNode recharge(String requestId, String member, long amount) throws Exception {
        String body = mockMvc.perform(post("/money/increase-eda").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + requestId + "\",\"targetMembershipId\":\"" + member + "\",\"amount\":" + amount + "}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JSON.readTree(body);
    }

    JsonNode unconfirmedRecharge(String requestId, String member, long amount) throws Exception {
        String body = mockMvc.perform(post("/money/increase-eda").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + requestId + "\",\"targetMembershipId\":\"" + member + "\",\"amount\":" + amount + "}"))
                .andExpect(status().isServiceUnavailable())
                .andReturn().getResponse().getContentAsString();
        return JSON.readTree(body);
    }

    Optional<MoneyChangingStatus> statusOf(String requestId) {
        return changes.findById(requestId).map(MoneyChangingRequestJpaEntity::getStatus);
    }

    long balanceOf(String member) {
        return wallets.findByMembershipId(Long.parseLong(member)).map(MemberMoneyJpaEntity::getBalance).orElse(0L);
    }

    static String account(String member) {
        return "1002-" + member;
    }

    static List<JsonNode> flowSteps(String requestId, int count) {
        return KafkaTestBroker.awaitValues("jaypay.flow.events", requestId, values -> values.size() >= count, PATIENCE).stream()
                .map(RechargeSagaFixture::parse)
                .sorted(Comparator.comparing(step -> Instant.parse(step.get("occurredAt").asText())))
                .toList();
    }

    static JsonNode parse(String value) {
        try {
            return JSON.readTree(value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String stepOutcomeAndReason(JsonNode step) {
        return step.get("step").asText() + " " + step.get("outcome").asText() + " " + step.get("reason").asText();
    }

    static <T> T eventually(Supplier<Optional<T>> probe) throws InterruptedException {
        long until = System.nanoTime() + PATIENCE.toNanos();
        while (System.nanoTime() < until) {
            Optional<T> value = probe.get();
            if (value.isPresent()) {
                return value.get();
            }
            Thread.sleep(100);
        }
        throw new AssertionError("nothing happened within " + PATIENCE);
    }

    private static HttpServer startOtherServices() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/memberships/", exchange -> {
                String member = exchange.getRequestURI().getPath().substring("/memberships/".length());
                respond(exchange, 200, "{\"membershipId\":\"" + member + "\",\"name\":\"Member\",\"email\":\"member@example.com\","
                        + "\"address\":\"Seocho\",\"valid\":true,\"corp\":false}");
            });
            server.createContext("/banking/account/", exchange -> {
                String member = exchange.getRequestURI().getPath().substring("/banking/account/".length());
                if (WITHOUT_ACCOUNT.contains(member)) {
                    respond(exchange, 404, "{\"status\":404}");
                    return;
                }
                if (ACCOUNT_LOOKUP_DROPPED.contains(member)) {
                    exchange.close();
                    return;
                }
                if (ACCOUNT_LOOKUP_FAILING.contains(member)) {
                    respond(exchange, 503, "{\"status\":503}");
                    return;
                }
                respond(exchange, 200, "{\"registeredBankAccountId\":\"3\",\"membershipId\":\"" + member + "\",\"bankName\":\"jay-bank\","
                        + "\"bankAccountNumber\":\"" + account(member) + "\",\"linkedStatusIsValid\":true,\"aggregateIdentifier\":\"bank-" + member + "\"}");
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    @TestConfiguration
    static class OtherServicesOverAxon {
        @Bean
        FakeBanking fakeBanking(EventGateway eventGateway) {
            return new FakeBanking(eventGateway);
        }

        @Bean
        FakeMembership fakeMembership(EventGateway eventGateway) {
            return new FakeMembership(eventGateway);
        }

        @Bean
        WalletRecharges walletRecharges() {
            return new WalletRecharges();
        }
    }

    static final class WalletRecharges {
        private final List<WalletRechargedEvent> seen = new CopyOnWriteArrayList<>();

        List<WalletRechargedEvent> of(String rechargeId) {
            return seen.stream().filter(event -> event.rechargingRequestId().equals(rechargeId)).toList();
        }

        @EventHandler
        public void on(WalletRechargedEvent event) {
            seen.add(event);
        }
    }

    static final class FakeMembership {
        private final EventGateway eventGateway;
        private final Set<String> refusedMembers = ConcurrentHashMap.newKeySet();
        private final Set<String> silentMembers = ConcurrentHashMap.newKeySet();
        private final Set<String> disconnectedMembers = ConcurrentHashMap.newKeySet();
        private final List<String> checked = new CopyOnWriteArrayList<>();

        FakeMembership(EventGateway eventGateway) {
            this.eventGateway = eventGateway;
        }

        void refuse(String member) {
            refusedMembers.add(member);
        }

        void silence(String member) {
            silentMembers.add(member);
        }

        void disconnect(String member) {
            disconnectedMembers.add(member);
        }

        void confirmAgain(String member) {
            refusedMembers.remove(member);
        }

        long checks(String rechargeId) {
            return checked.stream().filter(rechargeId::equals).count();
        }

        @CommandHandler
        public void check(CheckMembershipCommand command) {
            if (disconnectedMembers.contains(command.membershipId())) {
                throw new IllegalStateException("membership-service is not connected");
            }
            checked.add(command.rechargingRequestId());
            if (silentMembers.contains(command.membershipId())) {
                return;
            }
            eventGateway.publish(new CheckedMembershipEvent(
                    command.checkMembershipId(),
                    command.rechargingRequestId(),
                    command.membershipId(),
                    !refusedMembers.contains(command.membershipId())));
        }
    }

    static final class FakeBanking {
        private final EventGateway eventGateway;
        private final Set<String> uncheckedAccounts = ConcurrentHashMap.newKeySet();
        private final Set<String> refusedAccounts = ConcurrentHashMap.newKeySet();
        private final Set<String> silentAccounts = ConcurrentHashMap.newKeySet();
        private final Set<String> heldAccounts = ConcurrentHashMap.newKeySet();
        private final Set<String> silentChecks = ConcurrentHashMap.newKeySet();
        private final Set<String> disconnectedChecks = ConcurrentHashMap.newKeySet();
        private final Set<String> disconnectedCharges = ConcurrentHashMap.newKeySet();
        private final Map<String, Integer> silentRollbacks = new ConcurrentHashMap<>();
        private final Map<String, Integer> failingRollbacks = new ConcurrentHashMap<>();
        private final Map<String, Integer> unconfirmedRefunds = new ConcurrentHashMap<>();
        private final Set<String> refusedRefunds = ConcurrentHashMap.newKeySet();
        private final Map<String, RequestFirmBankingFinishedEvent> heldConfirmations = new ConcurrentHashMap<>();
        private final List<String> checked = new CopyOnWriteArrayList<>();
        private final List<String> charged = new CopyOnWriteArrayList<>();
        private final List<String> rolledBack = new CopyOnWriteArrayList<>();
        private final List<String> refusedRollbacks = new CopyOnWriteArrayList<>();

        FakeBanking(EventGateway eventGateway) {
            this.eventGateway = eventGateway;
        }

        void failCheckOf(String account) {
            uncheckedAccounts.add(account);
        }

        void passCheckOf(String account) {
            uncheckedAccounts.remove(account);
        }

        void silenceCheckOf(String account) {
            silentChecks.add(account);
        }

        void disconnectCheckOf(String account) {
            disconnectedChecks.add(account);
        }

        void disconnectChargeOf(String account) {
            disconnectedCharges.add(account);
        }

        void silenceRollbacksOf(String account, int times) {
            silentRollbacks.put(account, times);
        }

        void failRollbacksOf(String account, int times) {
            failingRollbacks.put(account, times);
        }

        void leaveRefundsUnconfirmed(String account, int times) {
            unconfirmedRefunds.put(account, times);
        }

        void refuseRefundsOf(String account) {
            refusedRefunds.add(account);
        }

        void answerAgain(String account) {
            silentAccounts.remove(account);
        }

        void refuse(String account) {
            refusedAccounts.add(account);
        }

        void silence(String account) {
            silentAccounts.add(account);
        }

        void hold(String account) {
            heldAccounts.add(account);
        }

        void confirmHeld(String rechargeId) {
            eventGateway.publish(heldConfirmations.remove(rechargeId));
        }

        long checks(String rechargeId) {
            return checked.stream().filter(rechargeId::equals).count();
        }

        long charges(String rechargeId) {
            return charged.stream().filter(rechargeId::equals).count();
        }

        long rollbacks(String rechargeId) {
            return rolledBack.stream().filter(rechargeId::equals).count();
        }

        long failedRollbacks(String rechargeId) {
            return refusedRollbacks.stream().filter(rechargeId::equals).count();
        }

        @CommandHandler
        public void check(CheckRegisteredBankAccountCommand command) {
            if (disconnectedChecks.contains(command.getBankAccountNumber())) {
                throw new IllegalStateException("banking-service is not connected");
            }
            checked.add(command.getRechargeRequestId());
            if (silentChecks.contains(command.getBankAccountNumber())) {
                return;
            }
            eventGateway.publish(new CheckedRegisteredBankAccountEvent(
                    command.getRechargeRequestId(),
                    command.getCheckRegisteredBankAccountId(),
                    command.getMembershipId(),
                    !uncheckedAccounts.contains(command.getBankAccountNumber()),
                    command.getAmount(),
                    UUID.randomUUID().toString(),
                    command.getBankName(),
                    command.getBankAccountNumber()));
        }

        @CommandHandler
        public void charge(RequestFirmBankingCommand command) {
            String account = command.getFromBankAccountNumber();
            if (disconnectedCharges.contains(account)) {
                throw new IllegalStateException("banking-service is not connected");
            }
            charged.add(command.getRechargeRequestId());
            int status = silentAccounts.contains(account) ? RequestFirmBankingFinishedEvent.UNCONFIRMED
                    : refusedAccounts.contains(account) ? RequestFirmBankingFinishedEvent.REFUSED : RequestFirmBankingFinishedEvent.SUCCEEDED;
            RequestFirmBankingFinishedEvent finished = new RequestFirmBankingFinishedEvent(
                    command.getRequestFirmBankingId(),
                    command.getRechargeRequestId(),
                    command.getMembershipId(),
                    "Company bank",
                    "000",
                    command.getMoneyAmount(),
                    status,
                    command.getAggregateIdentifier());
            if (heldAccounts.contains(account)) {
                heldConfirmations.put(command.getRechargeRequestId(), finished);
                return;
            }
            eventGateway.publish(finished);
        }

        @CommandHandler
        public void rollback(RollbackFirmBankingRequestCommand command) {
            if (takeOne(failingRollbacks, command.getBankAccountNumber())) {
                refusedRollbacks.add(command.getRechargeRequestId());
                throw new IllegalStateException("banking-service refused the rollback");
            }
            rolledBack.add(command.getRechargeRequestId());
            if (takeOne(silentRollbacks, command.getBankAccountNumber())) {
                return;
            }
            String account = command.getBankAccountNumber();
            String rollbackId = command.getRollbackFirmbankingId();
            eventGateway.publish(refusedRefunds.contains(account) ? new RollbackFirmBankingRefusedEvent(rollbackId, command.getMembershipId())
                    : takeOne(unconfirmedRefunds, account) ? new RollbackFirmBankingUnconfirmedEvent(rollbackId, command.getMembershipId())
                    : new RollbackFirmBankingFinishedEvent(rollbackId, command.getMembershipId(), UUID.randomUUID().toString()));
        }

        private static boolean takeOne(Map<String, Integer> remaining, String account) {
            AtomicBoolean taken = new AtomicBoolean();
            remaining.computeIfPresent(account, (key, left) -> {
                taken.set(true);
                return left > 1 ? left - 1 : null;
            });
            return taken.get();
        }
    }
}
