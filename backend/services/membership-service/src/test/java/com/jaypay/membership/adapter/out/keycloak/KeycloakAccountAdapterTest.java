package com.jaypay.membership.adapter.out.keycloak;

import com.jaypay.common.CommonHttpClient;
import com.jaypay.membership.domain.AccountOutcomeUnknownException;
import com.jaypay.membership.domain.AccountRefusedException;
import com.jaypay.membership.domain.AccountsNotAvailableException;
import com.jaypay.membership.domain.AccountsRefuseTheServiceException;
import com.jaypay.membership.application.port.out.NewCustomerAccount;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KeycloakAccountAdapterTest {

    private static final NewCustomerAccount KIM = new NewCustomerAccount("42", "kim@example.com", "Kim", "a-password");

    private HttpServer keycloak;
    private KeycloakAccountAdapter adapter;
    private final List<String> tokenRequests = new ArrayList<>();
    private final List<String> userRequests = new ArrayList<>();
    private final List<String> userCalls = new ArrayList<>();
    private final List<String> userAuthorizations = new ArrayList<>();
    private final List<String> lookups = new ArrayList<>();
    private final CountDownLatch release = new CountDownLatch(1);
    private int tokenStatus = 200;
    private int userStatus = 201;
    private String userAnswer = "";
    private boolean userAnswersLate;
    private int lookupStatus = 200;
    private String lookupAnswer = "[]";

    @BeforeEach
    void startKeycloak() throws IOException {
        keycloak = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        keycloak.createContext("/realms/customer/protocol/openid-connect/token", exchange -> {
            tokenRequests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            answer(exchange, tokenStatus, "{\"access_token\":\"service-token\"}");
        });
        keycloak.createContext("/admin/realms/customer/users", exchange -> {
            userAuthorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
            if (exchange.getRequestMethod().equals("GET")) {
                lookups.add(exchange.getRequestURI().getQuery());
                answer(exchange, lookupStatus, lookupAnswer);
                return;
            }
            userCalls.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
            userRequests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            if (userAnswersLate) {
                awaitRelease();
            }
            answer(exchange, userStatus, userAnswer);
        });
        keycloak.setExecutor(Executors.newCachedThreadPool());
        keycloak.start();
        adapter = new KeycloakAccountAdapter(
                new CommonHttpClient(new SimpleMeterRegistry(), ObservationRegistry.NOOP, Duration.ofSeconds(1), Duration.ofMillis(300)),
                "http://localhost:" + keycloak.getAddress().getPort(), "customer", "jaypay-membership-service", "client-secret");
    }

    @AfterEach
    void stopKeycloak() {
        release.countDown();
        keycloak.stop(0);
    }

    @Test
    void theAccountSentToKeycloakPrintsWithoutItsPassword() {
        assertThat(new KeycloakAccountAdapter.User(KIM).toString()).doesNotContain("a-password");
        assertThat(new KeycloakAccountAdapter.User(KIM).credentials().toString()).doesNotContain("a-password");
    }

    @Test
    void createsAnAccountThatCarriesTheMemberId() {
        adapter.createAccount(KIM);

        assertThat(tokenRequests).containsExactly("grant_type=client_credentials&client_id=jaypay-membership-service&client_secret=client-secret");
        assertThat(userAuthorizations).containsExactly("Bearer service-token");
        assertThat(userRequests).hasSize(1);
        assertThat(userRequests.getFirst())
                .contains("\"username\":\"kim@example.com\"")
                .contains("\"email\":\"kim@example.com\"")
                .contains("\"firstName\":\"Kim\"")
                .contains("\"emailVerified\":false")
                .contains("\"enabled\":true")
                .contains("\"membership_id\":[\"42\"]")
                .contains("\"type\":\"password\"")
                .contains("\"value\":\"a-password\"")
                .contains("\"temporary\":false");
    }

    @Test
    void anAddressThatHasAnAccountIsRefused() {
        userStatus = 409;
        userAnswer = "{\"errorMessage\":\"User exists with same email\"}";

        assertThatThrownBy(() -> adapter.createAccount(KIM))
                .isInstanceOfSatisfying(AccountRefusedException.class, refused -> assertThat(refused.error()).isEqualTo("EMAIL_TAKEN"));
    }

    @Test
    void aPasswordBelowThePolicyIsRefusedWithTheRuleItBroke() {
        userStatus = 400;
        userAnswer = "{\"error\":\"invalidPasswordMinLengthMessage\",\"error_description\":\"Invalid password: minimum length 12.\"}";

        assertThatThrownBy(() -> adapter.createAccount(KIM))
                .isInstanceOfSatisfying(AccountRefusedException.class, refused -> {
                    assertThat(refused.error()).isEqualTo("PASSWORD_REFUSED");
                    assertThat(refused.getMessage()).isEqualTo("Invalid password: minimum length 12.");
                });
    }

    @Test
    void anotherRefusalIsNotAPasswordRefusal() {
        userStatus = 400;
        userAnswer = "{\"field\":\"email\",\"errorMessage\":\"error-invalid-email\"}";

        assertThatThrownBy(() -> adapter.createAccount(KIM))
                .isInstanceOfSatisfying(AccountRefusedException.class, refused -> assertThat(refused.error()).isEqualTo("ACCOUNT_REFUSED"));
    }

    @Test
    void anAnswerOf5xxIsNotARefusal() {
        userStatus = 503;

        assertThatThrownBy(() -> adapter.createAccount(KIM)).isInstanceOf(AccountsNotAvailableException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403})
    void aRefusedServiceTokenIsARefusalOfTheServiceThatARetryCannotFix(int status) {
        tokenStatus = status;

        assertThatThrownBy(() -> adapter.createAccount(KIM)).isInstanceOf(AccountsRefuseTheServiceException.class);
        assertThat(userRequests).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403})
    void anAdminApiThatRefusesTheServiceIsARefusalOfTheServiceThatARetryCannotFix(int status) {
        userStatus = status;

        assertThatThrownBy(() -> adapter.createAccount(KIM)).isInstanceOf(AccountsRefuseTheServiceException.class);
    }

    @Test
    void aServiceTokenThatIsNotIssuedFor5xxIsNotARefusalOfTheService() {
        tokenStatus = 503;

        assertThatThrownBy(() -> adapter.createAccount(KIM)).isInstanceOf(AccountsNotAvailableException.class);
    }

    @Test
    void noAnswerIsNotARefusal() {
        keycloak.stop(0);

        assertThatThrownBy(() -> adapter.createAccount(KIM)).isInstanceOf(AccountsNotAvailableException.class);
    }

    @Test
    void anAccountRequestThatIsNotAnsweredInTimeMayHaveCreatedTheAccount() {
        userAnswersLate = true;

        assertThatThrownBy(() -> adapter.createAccount(KIM)).isInstanceOf(AccountOutcomeUnknownException.class);
        assertThat(userRequests).hasSize(1);
    }

    @Test
    void findsTheAccountThatNamesTheMember() {
        lookupAnswer = "[{\"id\":\"u1\",\"attributes\":{\"membership_id\":[\"420\"]}},{\"id\":\"u2\",\"attributes\":{\"membership_id\":[\"42\"]}}]";

        assertThat(adapter.hasAccount("42")).isTrue();
        assertThat(lookups).containsExactly("briefRepresentation=false&q=membership_id:42");
        assertThat(userAuthorizations).containsExactly("Bearer service-token");
    }

    @Test
    void anAccountOfAnotherMemberIsNotTheAccountOfTheMember() {
        lookupAnswer = "[{\"id\":\"u1\",\"attributes\":{\"membership_id\":[\"420\"]}}]";

        assertThat(adapter.hasAccount("42")).isFalse();
    }

    @Test
    void noAccountNamesTheMember() {
        assertThat(adapter.hasAccount("42")).isFalse();
    }

    @Test
    void aLookupAnsweredWith5xxIsNotAnAnswer() {
        lookupStatus = 503;

        assertThatThrownBy(() -> adapter.hasAccount("42")).isInstanceOf(AccountsNotAvailableException.class);
    }

    @Test
    void aLookupThatRefusesTheServiceIsARefusalOfTheService() {
        lookupStatus = 403;

        assertThatThrownBy(() -> adapter.hasAccount("42")).isInstanceOf(AccountsRefuseTheServiceException.class);
    }

    @Test
    void changesTheEmailUsernameAndNameOfTheAccountThatNamesTheMemberAndKeepsTheRest() {
        lookupAnswer = "[{\"id\":\"u2\",\"username\":\"kim@example.com\",\"email\":\"kim@example.com\",\"firstName\":\"Kim\","
                + "\"enabled\":true,\"emailVerified\":false,\"attributes\":{\"membership_id\":[\"42\"]}}]";
        userStatus = 204;

        adapter.changeAccount("42", "lee@example.com", "Lee");

        assertThat(lookups).containsExactly("briefRepresentation=false&q=membership_id:42");
        assertThat(userCalls).containsExactly("PUT /admin/realms/customer/users/u2");
        assertThat(userRequests.getFirst())
                .contains("\"username\":\"lee@example.com\"")
                .contains("\"email\":\"lee@example.com\"")
                .contains("\"firstName\":\"Lee\"")
                .contains("\"enabled\":true")
                .contains("\"membership_id\":[\"42\"]");
    }

    @Test
    void anEmailThatAnotherAccountHasIsRefusedForAChange() {
        lookupAnswer = "[{\"id\":\"u2\",\"attributes\":{\"membership_id\":[\"42\"]}}]";
        userStatus = 409;

        assertThatThrownBy(() -> adapter.changeAccount("42", "lee@example.com", "Lee"))
                .isInstanceOfSatisfying(AccountRefusedException.class, refused -> assertThat(refused.error()).isEqualTo("EMAIL_TAKEN"));
    }

    @Test
    void aMemberWithoutAnAccountHasNoAccountToChange() {
        adapter.changeAccount("42", "lee@example.com", "Lee");

        assertThat(userCalls).isEmpty();
    }

    @Test
    void aChangeThatIsNotAnsweredInTimeMayHaveChangedTheAccount() {
        lookupAnswer = "[{\"id\":\"u2\",\"attributes\":{\"membership_id\":[\"42\"]}}]";
        userAnswersLate = true;

        assertThatThrownBy(() -> adapter.changeAccount("42", "lee@example.com", "Lee")).isInstanceOf(AccountOutcomeUnknownException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403})
    void aChangeThatTheAdminApiRefusesIsARefusalOfTheService(int status) {
        lookupAnswer = "[{\"id\":\"u2\",\"attributes\":{\"membership_id\":[\"42\"]}}]";
        userStatus = status;

        assertThatThrownBy(() -> adapter.changeAccount("42", "lee@example.com", "Lee")).isInstanceOf(AccountsRefuseTheServiceException.class);
    }

    private void awaitRelease() {
        try {
            release.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static void answer(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }
}
