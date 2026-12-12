package com.verdant.auth;

import com.verdant.shared.Role;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccountService {
  private final AccountRepository accounts;
  private final PasswordEncoder passwords;

  public Account current(Authentication auth) {
    return accounts
        .findByUsernameIgnoreCase(auth.getName())
        .filter(Account::isActive)
        .orElseThrow(
            () ->
                new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Tài khoản không còn hoạt động"));
  }

  public static AccountView view(Account account) {
    return new AccountView(
        account.getId(), account.getUsername(), account.getDisplayName(), account.getRole());
  }

  public List<AccountView> list(Role role) {
    return accounts.findByRoleAndActiveTrueOrderByDisplayName(role).stream()
        .map(AccountService::view)
        .toList();
  }

  @Transactional
  public AccountView create(CreateAccount data) {
    if (data.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu quá dài");
    if (accounts.findByUsernameIgnoreCase(data.username()).isPresent())
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Tên đăng nhập đã tồn tại");
    var account = new Account();
    account.setUsername(data.username());
    account.setDisplayName(data.displayName());
    account.setRole(data.role());
    account.setPasswordHash(passwords.encode(data.password()));
    return view(accounts.save(account));
  }

  public record AccountView(Long id, String username, String displayName, Role role) {}

  public record CreateAccount(
      @jakarta.validation.constraints.Pattern(regexp = "[a-zA-Z0-9_.-]{3,40}")
          @jakarta.validation.constraints.NotBlank
          String username,
      @jakarta.validation.constraints.NotBlank
          @jakarta.validation.constraints.Size(min = 12, max = 72)
          String password,
      @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 100)
          String displayName,
      @jakarta.validation.constraints.NotNull Role role) {}
}
