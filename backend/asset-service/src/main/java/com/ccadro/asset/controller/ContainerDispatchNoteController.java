package com.ccadro.asset.controller;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.service.ContainerDispatchNoteService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assets/containers/{code}/dispatch-notes")
@RequiredArgsConstructor
public class ContainerDispatchNoteController {

    private final ContainerDispatchNoteService dispatchNoteService;

    public record NoteRequest(
            @NotBlank @Pattern(regexp = "OPERATIONS|DELAY|DEVICE|CARGO|HANDOVER") String category,
            @NotBlank @Size(max = 2000) String content) {}

    public record Note(UUID id, String category, String content, String createdBy, Instant createdAt) {}

    private void authorize(String scope) {
        if (!ContainerOperationsAccess.allows(scope)) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
    }

    @GetMapping
    public ApiResponse<List<Note>> list(
            @PathVariable String code,
            @RequestHeader(value = "X-Auth-Scope", required = false) String scope) {
        authorize(scope);
        return ApiResponse.success(dispatchNoteService.list(code));
    }

    @PostMapping
    public ApiResponse<Note> create(
            @PathVariable String code,
            @Valid @RequestBody NoteRequest request,
            @RequestHeader(value = "X-Auth-Scope", required = false) String scope,
            @RequestHeader(value = "X-Auth-Username", required = false) String username) {
        authorize(scope);
        if (username == null || username.isBlank()) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        return ApiResponse.success("Đã ghi nhận cập nhật điều hành", dispatchNoteService.create(code, request, username));
    }
}
