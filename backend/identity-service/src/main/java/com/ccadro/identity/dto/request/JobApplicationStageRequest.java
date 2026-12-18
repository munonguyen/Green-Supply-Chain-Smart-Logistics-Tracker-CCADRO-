package com.ccadro.identity.dto.request;

import jakarta.validation.constraints.NotBlank;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class JobApplicationStageRequest {
    @NotBlank(message = "Trạng thái quy trình mới không được để trống")
    String applicationStatus;

    String screeningNotes;
    String interviewScheduledAt;

    @jakarta.validation.constraints.Min(0)
    @jakarta.validation.constraints.Max(100)
    Integer interviewScore;

    Boolean driveTestPassed;
    Boolean healthCheckDeclared;
    Boolean safetyTrainingDeclared;
    String rejectionReason;
}
