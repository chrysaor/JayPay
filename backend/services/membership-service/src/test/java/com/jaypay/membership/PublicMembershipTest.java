package com.jaypay.membership;

import com.jaypay.common.customer.SignedInCustomer;
import com.jaypay.membership.adapter.out.persistence.MembershipJpaEntity;
import com.jaypay.membership.adapter.out.persistence.SpringDataMembershipRepository;
import com.jaypay.membership.application.port.out.CustomerAccountPort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PublicMembershipTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpringDataMembershipRepository membershipRepository;

    @MockitoBean
    private CustomerAccountPort customerAccountPort;

    @Test
    void listsTheValidCorporateMembersWithTheirNameOnly() throws Exception {
        String merchant = member("Jay Coffee", true, true);
        String closedMerchant = member("Closed Coffee", true, false);
        String person = member("Kim", false, true);
        String signedIn = member("Lee", false, true);

        mockMvc.perform(get("/memberships/merchants").header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, signedIn))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.membershipId == '%s')].name".formatted(merchant)).value("Jay Coffee"))
                .andExpect(jsonPath("$[?(@.membershipId == '%s')].corp".formatted(merchant)).value(true))
                .andExpect(jsonPath("$[*].membershipId").value(not(hasItem(closedMerchant))))
                .andExpect(jsonPath("$[*].membershipId").value(not(hasItem(person))))
                .andExpect(jsonPath("$[*].email").doesNotExist())
                .andExpect(jsonPath("$[*].address").doesNotExist())
                .andExpect(jsonPath("$[*].valid").doesNotExist());
    }

    @Test
    void anotherMemberLearnsTheNameOfAMemberAndNothingElse() throws Exception {
        String receiver = member("Park", false, true);
        String signedIn = member("Lee", false, true);

        mockMvc.perform(get("/memberships/" + receiver + "/name").header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, signedIn))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipId").value(receiver))
                .andExpect(jsonPath("$.name").value("Park"))
                .andExpect(jsonPath("$.corp").value(false))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.address").doesNotExist())
                .andExpect(jsonPath("$.valid").doesNotExist());
    }

    @Test
    void theNameOfAMemberThatDoesNotExistOrIsNotValidIs404() throws Exception {
        String signedIn = member("Lee", false, true);
        String closed = member("Choi", false, false);

        for (String membershipId : new String[]{closed, "999999999999", "not-a-member"}) {
            mockMvc.perform(get("/memberships/" + membershipId + "/name").header(SignedInCustomer.SITE_HEADER, "true").header(SignedInCustomer.MEMBER_HEADER, signedIn))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error").value("MEMBERSHIP_NOT_FOUND"));
        }
    }

    private String member(String name, boolean corp, boolean valid) {
        return membershipRepository.save(new MembershipJpaEntity(name, "stored-" + UUID.randomUUID(), "address-" + UUID.randomUUID(), valid, corp, ""))
                .getMembershipId().toString();
    }
}
