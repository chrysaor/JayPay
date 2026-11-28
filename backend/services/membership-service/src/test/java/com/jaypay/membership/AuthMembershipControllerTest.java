package com.jaypay.membership;

import com.jayway.jsonpath.JsonPath;
import com.jaypay.membership.application.port.out.CustomerAccountPort;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthMembershipControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerAccountPort customerAccountPort;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aSignInAnswersTokensThatValidate() throws Exception {
        String membershipId = register();

        String login = signIn(membershipId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipId").value(membershipId))
                .andReturn().getResponse().getContentAsString();

        for (String field : new String[]{"jwtToken", "refreshToken"}) {
            send("/memberships/token-validate", "jwtToken", JsonPath.read(login, "$." + field))
                    .andExpect(status().isOk())
                    .andExpect(content().string("true"));
        }
    }

    @Test
    void theRefreshTokenOfTheLastSignInAnswersANewAccessTokenForTheSameMember() throws Exception {
        String membershipId = register();
        String refreshToken = JsonPath.read(signIn(membershipId).andReturn().getResponse().getContentAsString(), "$.refreshToken");

        String refreshed = send("/memberships/refresh-token", "refreshToken", refreshToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipId").value(membershipId))
                .andExpect(jsonPath("$.refreshToken").value(refreshToken))
                .andReturn().getResponse().getContentAsString();

        send("/memberships/token-validate", "jwtToken", JsonPath.read(refreshed, "$.jwtToken"))
                .andExpect(content().string("true"));
    }

    @Test
    void anAccessTokenIsNotARefreshToken() throws Exception {
        String accessToken = JsonPath.read(signIn(register()).andReturn().getResponse().getContentAsString(), "$.jwtToken");

        send("/memberships/refresh-token", "refreshToken", accessToken)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("TOKEN_REFUSED"));
    }

    @Test
    void anAccessTokenAndTheRefreshTokenNameTheirMember() throws Exception {
        String membershipId = register();
        String login = signIn(membershipId).andReturn().getResponse().getContentAsString();

        for (String field : new String[]{"jwtToken", "refreshToken"}) {
            send("/memberships/auth", "jwtToken", JsonPath.read(login, "$." + field))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.membershipId").value(membershipId))
                    .andExpect(jsonPath("$.email").value("kim@example.com"));
        }
    }

    @Test
    void aMemberThatIsNotValidNeitherSignsInNorRefreshesAToken() throws Exception {
        String membershipId = register();
        String refreshToken = JsonPath.read(signIn(membershipId).andReturn().getResponse().getContentAsString(), "$.refreshToken");
        jdbc.update("update membership set is_valid = false where membership_id = ?", Long.valueOf(membershipId));

        signIn(membershipId)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("MEMBERSHIP_NOT_VALID"));
        send("/memberships/refresh-token", "refreshToken", refreshToken)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("MEMBERSHIP_NOT_VALID"));
    }

    @Test
    void aTextThatIsNoTokenRefreshesNothingAndNamesNoMember() throws Exception {
        for (String[] request : new String[][]{{"/memberships/refresh-token", "refreshToken"}, {"/memberships/auth", "jwtToken"}}) {
            send(request[0], request[1], "not-a-token")
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error").value("TOKEN_REFUSED"));
        }
    }

    @Test
    void aSignInOfAMemberThatDoesNotExistIsRefusedWith404() throws Exception {
        signIn("999999999")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("MEMBERSHIP_NOT_FOUND"));
    }

    private ResultActions signIn(String membershipId) throws Exception {
        return send("/memberships/login", "membershipId", membershipId);
    }

    private ResultActions send(String path, String field, String value) throws Exception {
        return mockMvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"%s": "%s"}
                        """.formatted(field, value)));
    }

    private String register() throws Exception {
        String body = mockMvc.perform(post("/memberships")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "kim", "email": "kim@example.com", "password": "a-password", "address": "address-%s", "corp": false}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.membershipId");
    }
}
