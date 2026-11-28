package com.jaypay.membership;

import com.jayway.jsonpath.JsonPath;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MembershipListTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpringDataMembershipRepository membershipRepository;

    @MockitoBean
    private CustomerAccountPort customerAccountPort;

    @Test
    void listsTheMembersWhoseNameHoldsTheSearchNewestFirstOnePageAtATime() throws Exception {
        String token = UUID.randomUUID().toString();
        String oldest = member("Kim " + token, false, true);
        String middle = member("Lee " + token.toUpperCase(), true, false);
        String newest = member("Park " + token, false, true);
        member("Choi " + UUID.randomUUID(), false, true);

        mockMvc.perform(get("/memberships").param("search", token).param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[*].membershipId").value(contains(newest, middle)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3));

        mockMvc.perform(get("/memberships").param("search", token).param("size", "2").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[*].membershipId").value(contains(oldest)))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.total").value(3));
    }

    @Test
    void eachMemberShowsItsIdNameTypeAndStateAndNeitherTheEmailNorTheAddress() throws Exception {
        String token = UUID.randomUUID().toString();
        String merchant = member("Jay Coffee " + token, true, false);

        String body = mockMvc.perform(get("/memberships").param("search", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[0].membershipId").value(merchant))
                .andExpect(jsonPath("$.members[0].name").value("Jay Coffee " + token))
                .andExpect(jsonPath("$.members[0].corp").value(true))
                .andExpect(jsonPath("$.members[0].valid").value(false))
                .andReturn().getResponse().getContentAsString();

        List<Map<String, Object>> members = JsonPath.read(body, "$.members");
        assertThat(members.getFirst()).containsOnlyKeys("membershipId", "name", "corp", "valid");
        assertThat(body).doesNotContain("stored-").doesNotContain("address-");
    }

    @Test
    void aSearchOfDigitsFindsTheMemberWithThatId() throws Exception {
        String wanted = member("Han " + UUID.randomUUID(), false, true);

        mockMvc.perform(get("/memberships").param("search", " " + wanted + " "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[*].membershipId").value(contains(wanted)))
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(get("/memberships").param("search", wanted).param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members").value(empty()))
                .andExpect(jsonPath("$.total").value(1));

        for (String nobody : new String[]{"9223372036854775807", "99999999999999999999999"}) {
            mockMvc.perform(get("/memberships").param("search", nobody))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.members").value(empty()))
                    .andExpect(jsonPath("$.total").value(0));
        }
    }

    @Test
    void aSearchTakesPercentAndUnderscoreAsTheyAre() throws Exception {
        String token = UUID.randomUUID().toString();
        member("Seo " + token, false, true);

        for (String search : new String[]{token + "%", token.replace('-', '_')}) {
            mockMvc.perform(get("/memberships").param("search", search))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.members").value(empty()))
                    .andExpect(jsonPath("$.total").value(0));
        }
    }

    @Test
    void withoutASearchEveryMemberIsListed() throws Exception {
        String newest = member("Yoon " + UUID.randomUUID(), false, true);

        mockMvc.perform(get("/memberships"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[0].membershipId").value(newest))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void aPageHoldsAtMostOneHundredMembers() throws Exception {
        String body = mockMvc.perform(get("/memberships").param("size", "100000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andReturn().getResponse().getContentAsString();

        List<Object> members = JsonPath.read(body, "$.members");
        assertThat(members.size()).isLessThanOrEqualTo(100);
    }

    @Test
    void aPageBeforeTheFirstOrOfNoMembersIsTheFirstPageOfOneMember() throws Exception {
        mockMvc.perform(get("/memberships").param("page", "-3").param("size", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1));
    }

    @Test
    void aRequestOfTheCustomerSiteListsNoMembers() throws Exception {
        String signedIn = member("Jung " + UUID.randomUUID(), false, true);

        mockMvc.perform(get("/memberships")
                        .header(SignedInCustomer.SITE_HEADER, "true")
                        .header(SignedInCustomer.MEMBER_HEADER, signedIn))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"))
                .andExpect(jsonPath("$.members").doesNotExist());
    }

    private String member(String name, boolean corp, boolean valid) {
        return membershipRepository.save(new MembershipJpaEntity(name, "stored-" + UUID.randomUUID(), "address-" + UUID.randomUUID(), valid, corp, ""))
                .getMembershipId().toString();
    }
}
