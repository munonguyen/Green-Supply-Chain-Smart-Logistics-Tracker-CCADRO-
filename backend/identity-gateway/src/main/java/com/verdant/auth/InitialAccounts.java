package com.verdant.auth;

import com.verdant.shared.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Bootstrap only an empty MVP database. Existing accounts/passwords are never reset. */
@Component
@RequiredArgsConstructor
public class InitialAccounts implements ApplicationRunner {
  private final AccountRepository accounts;
  private final AccountService service;

  @Value("${app.initial-password}")
  private String password;

  @Value("${app.demo-enabled}")
  private boolean demo;

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (accounts.count() != 0) return;
    if (password == null
        || password.length() < 12
        || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new IllegalStateException(
          "Set APP_INITIAL_PASSWORD (12-72 UTF-8 bytes) for the first operator account");
    service.create(
        new AccountService.CreateAccount("operator", password, "Điều phối", Role.OPERATOR));
    if (demo) {
      service.create(
          new AccountService.CreateAccount("driver", password, "Tài xế demo", Role.DRIVER));
      service.create(
          new AccountService.CreateAccount("customer", password, "Khách hàng demo", Role.CUSTOMER));
    }
  }
}
