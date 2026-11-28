package com.civicvote.auth.service;

import com.civicvote.auth.entity.Account;
import com.civicvote.auth.model.AuthResponse;
import com.civicvote.auth.model.VoterRequest;
import com.civicvote.auth.model.VoterUpdateRequest;
import com.civicvote.auth.repository.AccountRepository;
import com.civicvote.common.security.JwtSupport;
import com.civicvote.common.security.TestTokens;
import com.civicvote.common.web.ApiException;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests: AuthService with a mocked repository. */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Pbkdf2PasswordEncoder ENCODER = new Pbkdf2PasswordEncoder();
    private static final String VOTER_HASH = ENCODER.encode("valid-password-1");

    @Mock
    private AccountRepository accountRepository;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(accountRepository, ENCODER, TestTokens.SECRET, 3_600_000L, "", "");
    }

    @Test
    void voterLoginIssuesTokenWithRoleAndEligibility() {
        when(accountRepository.existsByRole("ADMIN")).thenReturn(true);
        when(accountRepository.findById("voter-1")).thenReturn(Optional.of(voter("voter-1", Set.of(7L))));

        AuthResponse response = authService.login("voter-1", "valid-password-1");

        Claims claims = JwtSupport.parseToken(response.getToken(), TestTokens.SECRET);
        assertEquals("voter-1", claims.getSubject());
        assertEquals("VOTER", claims.get("role"));
        assertEquals(List.of(7), claims.get("eligibleElectionIds"));
        assertEquals(3600, response.getExpiresIn());
    }

    @Test
    void wrongPasswordIsRejected() {
        when(accountRepository.existsByRole("ADMIN")).thenReturn(true);
        when(accountRepository.findById("voter-1")).thenReturn(Optional.of(voter("voter-1", Set.of(7L))));

        ApiException e = assertThrows(ApiException.class, () -> authService.login("voter-1", "wrong-password"));

        assertEquals(HttpStatus.UNAUTHORIZED, e.getStatus());
    }

    @Test
    void unknownAccountGetsSameErrorAsWrongPassword() {
        when(accountRepository.existsByRole("ADMIN")).thenReturn(true);
        when(accountRepository.findById("nobody")).thenReturn(Optional.empty());

        ApiException e = assertThrows(ApiException.class, () -> authService.login("nobody", "whatever-password"));

        assertEquals("invalid credentials", e.getMessage());
    }

    @Test
    void disabledAccountCannotLogIn() {
        Account account = voter("voter-1", Set.of(7L));
        account.setEnabled(false);
        when(accountRepository.existsByRole("ADMIN")).thenReturn(true);
        when(accountRepository.findById("voter-1")).thenReturn(Optional.of(account));

        assertThrows(ApiException.class, () -> authService.login("voter-1", "valid-password-1"));
    }

    @Test
    void missingBootstrapAdminConfigurationFailsClosed() {
        when(accountRepository.existsByRole("ADMIN")).thenReturn(false);

        ApiException e = assertThrows(ApiException.class, () -> authService.login("anyone", "any-password"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatus());
    }

    @Test
    void createVoterStoresHashedPasswordNeverPlainText() {
        when(accountRepository.existsById("voter-2")).thenReturn(false);
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var created = authService.createVoter(new VoterRequest("voter-2", "a-long-password-1", List.of(3L)));

        assertEquals("VOTER", created.getRole());
        verify(accountRepository).save(org.mockito.ArgumentMatchers.argThat(account ->
                account.getPasswordHash().startsWith("pbkdf2$") && !account.getPasswordHash().contains("a-long-password-1")));
    }

    @Test
    void createVoterRejectsExistingId() {
        when(accountRepository.existsById("voter-2")).thenReturn(true);

        ApiException e = assertThrows(ApiException.class,
                () -> authService.createVoter(new VoterRequest("voter-2", "a-long-password-1", List.of(3L))));

        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        verify(accountRepository, never()).save(any());
    }

    @Test
    void createVoterRejectsDuplicateElectionIds() {
        ApiException e = assertThrows(ApiException.class,
                () -> authService.createVoter(new VoterRequest("voter-2", "a-long-password-1", List.of(3L, 3L))));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
    }

    @Test
    void updateVoterChangesOnlyProvidedFields() {
        Account account = voter("voter-1", Set.of(7L));
        String oldHash = account.getPasswordHash();
        when(accountRepository.findById("voter-1")).thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);
        VoterUpdateRequest request = new VoterUpdateRequest();
        request.setEnabled(false);
        request.setEligibleElectionIds(List.of(8L, 9L));

        authService.updateVoter("voter-1", request);

        assertFalse(account.isEnabled());
        assertEquals(Set.of(8L, 9L), account.getEligibleElectionIds());
        assertEquals(oldHash, account.getPasswordHash());
    }

    @Test
    void updatingPasswordReplacesHash() {
        Account account = voter("voter-1", Set.of(7L));
        String oldHash = account.getPasswordHash();
        when(accountRepository.findById("voter-1")).thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);
        VoterUpdateRequest request = new VoterUpdateRequest();
        request.setPassword("a-brand-new-password");

        authService.updateVoter("voter-1", request);

        assertNotEquals(oldHash, account.getPasswordHash());
        assertTrue(ENCODER.matches("a-brand-new-password", account.getPasswordHash()));
    }

    @Test
    void adminAccountsAreNotManagedThroughVoterEndpoints() {
        when(accountRepository.findById("admin-1")).thenReturn(Optional.of(
                new Account("admin-1", VOTER_HASH, "ADMIN", Set.of())));

        ApiException e = assertThrows(ApiException.class, () -> authService.deleteVoter("admin-1"));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        verify(accountRepository, never()).delete(any());
    }

    @Test
    void passwordEncoderRejectsMalformedHashes() {
        assertFalse(ENCODER.matches("x", "plain-text"));
        assertFalse(ENCODER.matches("x", "pbkdf2$1$AAAA$AAAA"));
        assertTrue(ENCODER.matches("valid-password-1", VOTER_HASH));
    }

    private static Account voter(String id, Set<Long> elections) {
        return new Account(id, VOTER_HASH, "VOTER", elections);
    }
}
