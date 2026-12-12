package com.verdant.shipment;

import com.verdant.shared.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AccountDirectory {
  private final ServiceClient client;

  @Value("${services.identity}")
  private String identity;

  public Contracts.Account get(Long id) {
    return client.internalGet(
        identity, "identity", "/internal/accounts/" + id, Contracts.Account.class);
  }

  public List<Contracts.Account> drivers() {
    return Arrays.asList(
        client.internalGet(
            identity, "identity", "/internal/accounts?role=DRIVER", Contracts.Account[].class));
  }
}
