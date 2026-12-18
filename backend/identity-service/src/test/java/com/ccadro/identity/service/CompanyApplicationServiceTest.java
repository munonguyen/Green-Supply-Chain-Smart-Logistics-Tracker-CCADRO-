package com.ccadro.identity.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.identity.dto.response.CompanyResponse;
import com.ccadro.identity.entity.User;
import com.ccadro.identity.repository.UserRepository;
import com.ccadro.identity.repository.custom.CompanyRepositoryCustomImpl;
import com.fasterxml.jackson.databind.ObjectMapper;

class CompanyApplicationServiceTest {
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final UserRepository users = mock(UserRepository.class);
    final CompanyService companies = mock(CompanyService.class);
    final CompanyApplicationService service =
            new CompanyApplicationService(new CompanyRepositoryCustomImpl(jdbc), new ObjectMapper(), users, companies);
    final UUID id = UUID.randomUUID();
    final CompanyApplicationService.Decision approve =
            new CompanyApplicationService.Decision(true, true, true, true, "REGISTRY-123", null);

    @Test
    void existingCompanyMemberCannotRegisterAnotherCompany() {
        when(users.findByUsername("customer"))
                .thenReturn(
                        Optional.of(User.builder().companyId(UUID.randomUUID()).build()));
        assertThrows(ResponseStatusException.class, () -> service.submit("customer", null));
        verifyNoInteractions(companies);
    }

    @Test
    void applicantCannotApproveOwnApplication() {
        when(jdbc.queryForList("SELECT * FROM company_applications WHERE id=? FOR UPDATE", id))
                .thenReturn(List.of(Map.of("status", "PENDING_REVIEW", "applicant_username", "customer")));
        assertThrows(ResponseStatusException.class, () -> service.review(id, "customer", approve));
        verifyNoInteractions(companies);
    }

    @Test
    void missingVerificationDoesNotCreateCompany() {
        when(jdbc.queryForList("SELECT * FROM company_applications WHERE id=? FOR UPDATE", id))
                .thenReturn(List.of(Map.of("status", "PENDING_REVIEW", "applicant_username", "customer")));
        var incomplete = new CompanyApplicationService.Decision(true, true, false, true, "REF", null);
        assertThrows(ResponseStatusException.class, () -> service.review(id, "reviewer", incomplete));
        verifyNoInteractions(companies);
    }

    @Test
    void verifiedApplicationLinksUserToNewCompany() throws Exception {
        String profile = new ObjectMapper()
                .writeValueAsString(Map.of(
                        "companyName",
                        "QA doanh nghiệp",
                        "taxCode",
                        "0123456789",
                        "businessLicenseNumber",
                        "REG-123",
                        "companyEmail",
                        "qa@example.invalid",
                        "companyPhone",
                        "0900000000",
                        "address",
                        "QA address",
                        "representativeName",
                        "QA representative",
                        "representativeTitle",
                        "Director"));
        when(jdbc.queryForList("SELECT * FROM company_applications WHERE id=? FOR UPDATE", id))
                .thenReturn(List.of(
                        Map.of("status", "PENDING_REVIEW", "applicant_username", "customer", "profile_json", profile)));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("0123456789")))
                .thenReturn(0);
        User user = User.builder().username("customer").build();
        when(users.findByUsername("customer")).thenReturn(Optional.of(user));
        UUID companyId = UUID.randomUUID();
        when(companies.createCompany(any()))
                .thenReturn(CompanyResponse.builder()
                        .id(companyId)
                        .companyCode("BIZ-QA")
                        .build());
        assertEquals("APPROVED", service.review(id, "reviewer", approve).get("status"));
        assertEquals(companyId, user.getCompanyId());
        assertEquals("BIZ-QA", user.getCustomerId());
        verify(users).saveAndFlush(user);
    }
}
