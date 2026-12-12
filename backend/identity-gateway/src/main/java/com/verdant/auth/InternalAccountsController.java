package com.verdant.auth;

import com.verdant.shared.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/internal/accounts")
@RequiredArgsConstructor
public class InternalAccountsController {
  private final AccountRepository accounts;

  @GetMapping("/{id}")
  public Contracts.Account get(@PathVariable Long id) {
    return view(
        accounts
            .findById(id)
            .filter(Account::isActive)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản hoạt động")));
  }

  @GetMapping
  public List<Contracts.Account> list(@RequestParam Role role) {
    return accounts.findByRoleAndActiveTrueOrderByDisplayName(role).stream()
        .map(this::view)
        .toList();
  }

  private Contracts.Account view(Account a) {
    return new Contracts.Account(a.getId(), a.getUsername(), a.getDisplayName(), a.getRole());
  }
}
