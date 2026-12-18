package com.ccadro.identity.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ccadro.identity.dto.response.JobApplicationResponse;
import com.ccadro.identity.dto.response.StaffProfileResponse;
import com.ccadro.identity.entity.JobApplication;
import com.ccadro.identity.entity.StaffProfile;
import com.ccadro.identity.mapper.JobApplicationMapper;
import com.ccadro.identity.mapper.StaffProfileMapper;
import com.ccadro.identity.repository.custom.IdentityQueryRepositoryCustom;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

class IdentityListQueryServiceTest {
    private final IdentityQueryRepositoryCustom queries = mock(IdentityQueryRepositoryCustom.class);
    private final JobApplicationMapper applications = mock(JobApplicationMapper.class);
    private final StaffProfileMapper staff = mock(StaffProfileMapper.class);
    private final IdentityListQueryService service =
            new IdentityListQueryService(queries, null, applications, null, null, null, staff);

    @Test
    void recruitmentWithoutOptionalBranchStillReturnsTheApplication() {
        var input = new PageInput();
        var application = new JobApplication();
        var response = JobApplicationResponse.builder().build();
        when(queries.findRecruitment(input, null, null, null))
                .thenReturn(PageResult.of(List.of(application), input, 1));
        when(queries.findBranchNames(List.of())).thenReturn(Map.of());
        when(applications.toResponse(application, null)).thenReturn(response);
        assertSame(
                response, service.recruitment(input, null, null, null).content().get(0));
        verify(applications).toResponse(application, null);
    }

    @Test
    void staffWithoutOptionalBranchStillReturnsTheProfile() {
        var input = new PageInput();
        var profile = new StaffProfile();
        var response = StaffProfileResponse.builder().build();
        when(queries.findStaff(eq(input), any())).thenReturn(PageResult.of(List.of(profile), input, 1));
        when(queries.findBranchNames(List.of())).thenReturn(Map.of());
        when(staff.toResponse(profile, null)).thenReturn(response);
        assertSame(
                response,
                service.staff(input, null, null, null, null, null, null)
                        .content()
                        .get(0));
        verify(staff).toResponse(profile, null);
    }
}
