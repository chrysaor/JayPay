package com.jaypay.membership;

import com.jaypay.membership.application.port.out.CustomerAccountPort;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NoSignInOfItsOwnTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerAccountPort customerAccountPort;

    @ParameterizedTest
    @ValueSource(strings = {"/memberships/login", "/memberships/refresh-token", "/memberships/token-validate", "/memberships/auth"})
    void theServiceIssuesAndChecksNoTokens(String path) throws Exception {
        mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId": "1", "refreshToken": "none", "jwtToken": "none"}
                                """))
                .andExpect(status().isMethodNotAllowed());
    }
}
