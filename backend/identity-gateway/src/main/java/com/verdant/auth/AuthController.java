package com.verdant.auth;

import com.verdant.shared.Role;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AuthController {
  private final AccountService accounts;

  @GetMapping("/auth/csrf")
  public Map<String, String> csrf(CsrfToken token) {
    return Map.of("token", token.getToken(), "headerName", token.getHeaderName());
  }

  @GetMapping("/auth/me")
  public AccountService.AccountView me(Authentication auth) {
    return AccountService.view(accounts.current(auth));
  }

  @GetMapping("/accounts")
  @PreAuthorize("hasRole('OPERATOR')")
  public List<AccountService.AccountView> list(@RequestParam Role role) {
    return accounts.list(role);
  }

  @PostMapping("/accounts")
  @PreAuthorize("hasRole('OPERATOR')")
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  public AccountService.AccountView create(@Valid @RequestBody AccountService.CreateAccount data) {
    return accounts.create(data);
  }
}
