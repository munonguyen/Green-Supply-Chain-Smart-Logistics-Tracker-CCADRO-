package com.ccadro.notification.controller;

import static com.ccadro.pagination.JpaPages.filters;

import com.ccadro.notification.dto.response.EmergencyNotificationResponse;
import com.ccadro.notification.entity.EmergencyNotification;
import com.ccadro.notification.mapper.EmergencyNotificationMapper;
import com.ccadro.pagination.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Transactional(
    readOnly = true,
    isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class PagedListController {
  private final EntityManager em;
  private final EmergencyNotificationMapper notifications;

  @GetMapping("/notifications/page")
  public PageEnvelope<PageResult<EmergencyNotificationResponse>> notifications(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String targetRole,
      @RequestParam(required = false) UUID tripId) {
    return PageEnvelope.of(
        JpaPages.query(
                em,
                EmergencyNotification.class,
                input,
                filters("status", status, "targetRole", targetRole, "tripId", tripId),
                "createdAt",
                false)
            .map(notifications::toResponse));
  }
}
