package com.civicvote.auth.service;

import com.civicvote.auth.entity.Account;
import com.civicvote.auth.model.AccountResponse;
import com.civicvote.auth.model.AdminRequest;
import com.civicvote.auth.model.AuthResponse;
import com.civicvote.auth.model.VoterRequest;
import com.civicvote.auth.model.VoterUpdateRequest;
import com.civicvote.auth.repository.AccountRepository;
import com.civicvote.common.security.JwtSupport;
import com.civicvote.common.web.ApiException;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Account management and JWT issuing. All database work runs in transactions;
 * read-only methods are marked readOnly.
 */
@Service
public class AuthService {

    /** Compared against when the account does not exist, so response time does not reveal valid IDs. */
    private static final String DUMMY_PASSWORD_HASH =
            "pbkdf2$600000$AAAAAAAAAAAAAAAAAAAAAA$AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";

    private final AccountRepository accountRepository;
    private final Pbkdf2PasswordEncoder passwordEncoder;
    private final String jwtSecret;
    private final long tokenLifetimeMillis;
    private final String bootstrapAdminId;
    private final String bootstrapAdminPassword;

    public AuthService(AccountRepository accountRepository, Pbkdf2PasswordEncoder passwordEncoder,
                       @Value("${jwt.secret}") String jwtSecret,
                       @Value("${jwt.expiration:3600000}") long tokenLifetimeMillis,
                       @Value("${auth.bootstrap.admin-id:}") String bootstrapAdminId,
                       @Value("${auth.bootstrap.admin-password:}") String bootstrapAdminPassword) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtSecret = jwtSecret;
        this.tokenLifetimeMillis = tokenLifetimeMillis;
        this.bootstrapAdminId = bootstrapAdminId;
        this.bootstrapAdminPassword = bootstrapAdminPassword;
    }

    @Transactional
    public AuthResponse login(String accountId, String password) {
        if (tokenLifetimeMillis < 60000 || tokenLifetimeMillis > 86400000) {
            throw unavailable();
        }
        provisionBootstrapAdmin();
        Optional<Account> found = accountRepository.findById(accountId.trim());
        boolean passwordValid = passwordEncoder.matches(password,
                found.map(Account::getPasswordHash).orElse(DUMMY_PASSWORD_HASH));
        if (found.isEmpty() || !found.get().isEnabled() || !passwordValid) {
            throw invalidCredentials();
        }
        Account account = found.get();
        if (!account.isAdmin() && account.getEligibleElectionIds().isEmpty()) {
            throw invalidCredentials();
        }
        return issueToken(account);
    }

    @Transactional
    public AccountResponse createVoter(VoterRequest request) {
        String voterId = request.getVoterId().trim();
        Set<Long> elections = distinct(request.getEligibleElectionIds());
        if (accountRepository.existsById(voterId)) {
            throw ApiException.conflict("account already exists");
        }
        Account account = new Account(voterId, passwordEncoder.encode(request.getPassword()), Account.ROLE_VOTER, elections);
        return AccountResponse.from(accountRepository.save(account));
    }

    @Transactional
    public AccountResponse createAdmin(AdminRequest request) {
        String adminId = request.getAdminId().trim();
        if (accountRepository.existsById(adminId)) {
            throw ApiException.conflict("account already exists");
        }
        Account account = new Account(adminId, passwordEncoder.encode(request.getPassword()), Account.ROLE_ADMIN, Set.of());
        return AccountResponse.from(accountRepository.save(account));
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> listVoters(Long electionId) {
        List<Account> voters = electionId == null
                ? accountRepository.findByRoleOrderByAccountIdAsc(Account.ROLE_VOTER)
                : accountRepository.findVotersEligibleFor(electionId);
        return voters.stream().map(AccountResponse::from).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public AccountResponse getVoter(String voterId) {
        return AccountResponse.from(findVoter(voterId));
    }

    @Transactional
    public AccountResponse updateVoter(String voterId, VoterUpdateRequest request) {
        Account account = findVoter(voterId);
        if (request.getEligibleElectionIds() != null) {
            account.setEligibleElectionIds(distinct(request.getEligibleElectionIds()));
        }
        if (request.getEnabled() != null) {
            account.setEnabled(request.getEnabled());
        }
        if (request.getPassword() != null) {
            account.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        }
        return AccountResponse.from(accountRepository.save(account));
    }

    @Transactional
    public void deleteVoter(String voterId) {
        accountRepository.delete(findVoter(voterId));
    }

    private Account findVoter(String voterId) {
        return accountRepository.findById(voterId)
                .filter(account -> Account.ROLE_VOTER.equals(account.getRole()))
                .orElseThrow(() -> ApiException.notFound("voter " + voterId + " not found"));
    }

    private void provisionBootstrapAdmin() {
        if (accountRepository.existsByRole(Account.ROLE_ADMIN)) {
            return;
        }
        if (isBlank(bootstrapAdminId) || bootstrapAdminId.trim().length() > 128
                || isBlank(bootstrapAdminPassword) || bootstrapAdminPassword.length() < 20
                || bootstrapAdminPassword.length() > 1024) {
            throw unavailable();
        }
        String id = bootstrapAdminId.trim();
        if (accountRepository.existsById(id)) {
            throw unavailable();
        }
        accountRepository.save(new Account(id, passwordEncoder.encode(bootstrapAdminPassword), Account.ROLE_ADMIN, Set.of()));
    }

    private AuthResponse issueToken(Account account) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        JwtBuilder builder = Jwts.builder()
                .setIssuer(JwtSupport.TOKEN_ISSUER)
                .setAudience(JwtSupport.TOKEN_AUDIENCE)
                .setSubject(account.getAccountId())
                .claim("role", account.getRole())
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(tokenLifetimeMillis, ChronoUnit.MILLIS)));
        if (!account.isAdmin()) {
            builder.claim("eligibleElectionIds", new ArrayList<>(account.getEligibleElectionIds()));
        }
        String token = builder.signWith(JwtSupport.signingKey(jwtSecret)).compact();
        return new AuthResponse(token, tokenLifetimeMillis / 1000, account.getAccountId());
    }

    private static Set<Long> distinct(List<Long> ids) {
        Set<Long> set = new LinkedHashSet<>(ids);
        if (set.size() != ids.size()) {
            throw ApiException.badRequest("eligibleElectionIds must not contain duplicates");
        }
        return set;
    }

    private static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "invalid credentials");
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "authentication service unavailable");
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
