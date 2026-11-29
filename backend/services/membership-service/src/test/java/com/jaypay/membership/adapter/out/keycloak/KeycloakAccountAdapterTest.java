package com.jaypay.membership.adapter.out.keycloak;

import com.jaypay.common.CommonHttpClient;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KeycloakAccountAdapterTest {

    private static final NewCustomerAccount KIM = new NewCustomerAccount("42", "kim@example.com", "Kim", "a-password");

    private HttpServer keycloak;
    private KeycloakAccountAdapter adapter;
    private final List<String> tokenRequests = new ArrayList<>();
    private final List<String> userRequests = new ArrayList<>();
    private final List<String> userAuthorizations = new ArrayList<>();
    private int tokenStatus = 200;
    private int userStatus = 201;
    private String userAnswer = "";

    @BeforeEach
    void startKeycloak() throws IOException {
        keycloak = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        keycloak.createContext("/realms/customer/protocol/openid-connect/token", exchange -> {
            tokenRequests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            answer(exchange, tokenStatus, "{\"access_token\":\"service-token\"}");
        });
        keycloak.createContext("/admin/realms/customer/users", exchange -> {
            userAuthorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
            userRequests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            answer(exchange, userStatus, userAnswer);
        });
        keycloak.start();
        adapter = new KeycloakAccountAdapter(
                new CommonHttpClient(new SimpleMeterRegistry(), ObservationRegistry.NOOP, Duration.ofSeconds(2), Duration.ofSeconds(5)),
                "http://localhost:" + keycloak.getAddress().getPort(), "customer", "jaypay-membership-service", "client-secret");
    }

    @AfterEach
    void stopKeycloak() {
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
