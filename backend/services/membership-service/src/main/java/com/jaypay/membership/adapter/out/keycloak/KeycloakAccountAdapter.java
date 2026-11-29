package com.jaypay.membership.adapter.out.keycloak;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jaypay.common.CommonHttpClient;
import com.jaypay.common.HttpReply;
import com.jaypay.membership.domain.AccountOutcomeUnknownException;
import com.jaypay.membership.domain.AccountRefusedException;
import com.jaypay.membership.domain.AccountsNotAvailableException;
import com.jaypay.membership.domain.AccountsRefuseTheServiceException;
import com.jaypay.membership.application.port.out.CustomerAccountPort;
import com.jaypay.membership.application.port.out.NewCustomerAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ConnectException;
import java.net.URLEncoder;
import java.net.http.HttpConnectTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class KeycloakAccountAdapter implements CustomerAccountPort {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final CommonHttpClient commonHttpClient;
    private final String tokenUrl;
    private final String usersUrl;
    private final String clientId;
    private final String clientSecret;

    public KeycloakAccountAdapter(CommonHttpClient commonHttpClient,
                                  @Value("${customer-accounts.url}") String keycloakUrl,
                                  @Value("${customer-accounts.realm}") String realm,
                                  @Value("${customer-accounts.client-id}") String clientId,
                                  @Value("${customer-accounts.client-secret}") String clientSecret) {
        this.commonHttpClient = commonHttpClient;
        this.tokenUrl = keycloakUrl + "/realms/" + realm + "/protocol/openid-connect/token";
        this.usersUrl = keycloakUrl + "/admin/realms/" + realm + "/users";
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    @Override
    public void createAccount(NewCustomerAccount account) {
        String serviceToken = serviceToken();
        HttpReply<String> reply;
        try {
            reply = commonHttpClient.postWithBearer(usersUrl, serviceToken, new User(account));
        } catch (UncheckedIOException noAnswer) {
            throw unanswered(noAnswer);
        }
        requireAccepted(reply, "An account with this email address exists. Sign in with it.");
    }

    @Override
    public boolean hasAccount(String membershipId) {
        return findAccount(serviceToken(), membershipId).isPresent();
    }

    @Override
    public void changeAccount(String membershipId, String email, String name) {
        String serviceToken = serviceToken();
        Optional<JsonNode> found = findAccount(serviceToken, membershipId);
        if (found.isEmpty()) {
            return;
        }
        ObjectNode account = ((ObjectNode) found.get()).put("username", email).put("email", email).put("firstName", name);
        HttpReply<String> reply;
        try {
            reply = commonHttpClient.putWithBearer(usersUrl + "/" + account.path("id").asText(), serviceToken, account);
        } catch (UncheckedIOException noAnswer) {
            throw unanswered(noAnswer);
        }
        requireAccepted(reply, "Another account has this email address, so nothing changed.");
    }

    private static void requireAccepted(HttpReply<String> reply, String emailTaken) {
        if (reply.isSuccessful()) {
            return;
        }
        if (reply.status() == 409) {
            throw new AccountRefusedException("EMAIL_TAKEN", emailTaken);
        }
        if (reply.status() == 400) {
            throw refusal(reply.body());
        }
        throw failure(reply.status(), 401, 403);
    }

    private Optional<JsonNode> findAccount(String serviceToken, String membershipId) {
        String query = "?briefRepresentation=false&q=" + URLEncoder.encode("membership_id:" + membershipId, StandardCharsets.UTF_8);
        HttpReply<String> reply;
        try {
            reply = commonHttpClient.getWithBearer(usersUrl + query, serviceToken);
        } catch (UncheckedIOException noAnswer) {
            throw new AccountsNotAvailableException("no answer");
        }
        if (!reply.isSuccessful()) {
            throw failure(reply.status(), 401, 403);
        }
        for (JsonNode user : users(reply.body())) {
            for (JsonNode named : user.path("attributes").path("membership_id")) {
                if (named.asText().equals(membershipId)) {
                    return Optional.of(user);
                }
            }
        }
        return Optional.empty();
    }

    private static JsonNode users(String body) {
        try {
            return JSON.readTree(body);
        } catch (IOException unreadable) {
            throw new AccountsNotAvailableException("an unreadable list of users");
        }
    }

    private static RuntimeException unanswered(UncheckedIOException noAnswer) {
        if (noAnswer.getCause() instanceof ConnectException || noAnswer.getCause() instanceof HttpConnectTimeoutException) {
            return new AccountsNotAvailableException("no connection");
        }
        return new AccountOutcomeUnknownException(noAnswer);
    }

    private static RuntimeException failure(int status, Integer... refusalsOfTheService) {
        if (List.of(refusalsOfTheService).contains(status)) {
            return new AccountsRefuseTheServiceException("HTTP " + status);
        }
        return new AccountsNotAvailableException("HTTP " + status);
    }

    private String serviceToken() {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "client_credentials");
        form.put("client_id", clientId);
        form.put("client_secret", clientSecret);
        HttpReply<Token> reply;
        try {
            reply = commonHttpClient.postForm(tokenUrl, form, Token.class);
        } catch (UncheckedIOException noAnswer) {
            throw new AccountsNotAvailableException("no answer");
        }
        if (!reply.isSuccessful()) {
            throw failure(reply.status(), 400, 401, 403);
        }
        if (reply.body() == null || reply.body().accessToken() == null) {
            throw new AccountsNotAvailableException("no service token, HTTP " + reply.status());
        }
        return reply.body().accessToken();
    }

    private static AccountRefusedException refusal(String body) {
        try {
            JsonNode answer = JSON.readTree(body == null ? "" : body);
            if (answer.path("error").asText().startsWith("invalidPassword")) {
                return new AccountRefusedException("PASSWORD_REFUSED", answer.path("error_description").asText());
            }
        } catch (IOException unreadable) {
            return new AccountRefusedException("ACCOUNT_REFUSED", "The account was refused. Check the email address.");
        }
        return new AccountRefusedException("ACCOUNT_REFUSED", "The account was refused. Check the email address.");
    }

    record Token(@JsonProperty("access_token") String accessToken) {
    }

    record User(String username, String email, String firstName, boolean emailVerified, boolean enabled,
                Map<String, List<String>> attributes, List<Credential> credentials) {

        User(NewCustomerAccount account) {
            this(account.email(), account.email(), account.name(), false, true,
                    Map.of("membership_id", List.of(account.membershipId())),
                    List.of(new Credential("password", account.password(), false)));
        }

        @Override
        public String toString() {
            return "User[username=" + username + "]";
        }
    }

    record Credential(String type, String value, boolean temporary) {

        @Override
        public String toString() {
            return "Credential[type=" + type + "]";
        }
    }
}
