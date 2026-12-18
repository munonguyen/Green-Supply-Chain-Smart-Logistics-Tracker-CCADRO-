package com.ccadro.identity.validation;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.validation.Validation;

import org.junit.jupiter.api.Test;

import com.ccadro.identity.dto.request.*;

class PasswordPolicyTest {
    @Test
    void checksCharactersAndBcryptUtf8ByteLimitWithoutTruncation() {
        assertFalse(PasswordPolicy.accepts(null));
        assertFalse(PasswordPolicy.accepts("a1B"));
        assertFalse(PasswordPolicy.accepts(" ".repeat(12)));
        assertTrue(PasswordPolicy.accepts("abcdefghijkL"));
        assertTrue(PasswordPolicy.accepts("x".repeat(72)));
        assertFalse(PasswordPolicy.accepts("x".repeat(73)));
        assertTrue(PasswordPolicy.accepts("ắ".repeat(24)));
        assertFalse(PasswordPolicy.accepts("ắ".repeat(25)));
    }

    @Test
    void allCredentialEntryDtosUseTheSameConstraint() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertFalse(validator
                    .validateValue(UserCreationRequest.class, "password", "a1B")
                    .isEmpty());
            assertFalse(validator
                    .validateValue(RegisterCustomerRequest.class, "password", "a1B")
                    .isEmpty());
            assertFalse(validator
                    .validateValue(ProvisionHubAccountRequest.class, "password", "a1B")
                    .isEmpty());
            assertFalse(validator
                    .validateValue(ResetPasswordRequest.class, "newPassword", "a1B")
                    .isEmpty());
            assertFalse(validator
                    .validateValue(ChangePasswordRequest.class, "newPassword", "a1B")
                    .isEmpty());
            // An existing credential is verified on login, not rejected by the new-password policy.
            assertTrue(validator
                    .validateValue(AuthenticationRequest.class, "password", "a1B")
                    .isEmpty());
        }
    }
}
