package com.verdant.auth;

import com.verdant.shared.Role;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface AccountRepository extends JpaRepository<Account, Long> {
  Optional<Account> findByUsernameIgnoreCase(String username);

  List<Account> findByRoleAndActiveTrueOrderByDisplayName(Role role);
}
