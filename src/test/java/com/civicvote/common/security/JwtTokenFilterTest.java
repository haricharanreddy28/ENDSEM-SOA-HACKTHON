package com.civicvote.common.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests for the Spring Security filter that turns a JWT into an authenticated principal. */
class JwtTokenFilterTest {

    private final JwtTokenFilter filter = new JwtTokenFilter(TestTokens.SECRET);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validAdminTokenAuthenticatesWithAdminRole() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/elections");
        request.addHeader("Authorization", TestTokens.adminBearer());
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(chain.getRequest());
        assertEquals("ROLE_ADMIN", authentication.getAuthorities().iterator().next().getAuthority());
        assertTrue(((AuthenticatedUser) authentication.getPrincipal()).isAdmin());
    }

    @Test
    void validVoterTokenAuthenticatesWithVoterRole() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/votes");
        request.addHeader("Authorization", TestTokens.voterBearer("voter-1", 7L));

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertEquals("ROLE_VOTER", authentication.getAuthorities().iterator().next().getAuthority());
        assertEquals("voter-1", ((AuthenticatedUser) authentication.getPrincipal()).getId());
    }

    @Test
    void missingTokenLeavesRequestAnonymous() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("GET", "/elections"), new MockHttpServletResponse(), chain);

        assertNotNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void invalidTokenLeavesRequestAnonymous() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/elections");
        request.addHeader("Authorization", "Bearer not.a.jwt");

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void basicAuthHeaderIsIgnored() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/elections");
        request.addHeader("Authorization", "Basic dXNlcjpwYXNz");

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void refusesWeakSecret() {
        assertThrows(IllegalArgumentException.class, () -> new JwtTokenFilter("short"));
    }

    @Test
    void corsAllowsConfiguredOriginsAndMethods() {
        org.springframework.web.cors.CorsConfiguration cors =
                ServletSecurityConfig.corsConfiguration("http://localhost:3000, http://localhost:5173");

        assertEquals("http://localhost:3000", cors.checkOrigin("http://localhost:3000"));
        assertNull(cors.checkOrigin("http://evil.example"));
        assertTrue(cors.getAllowedMethods().containsAll(java.util.List.of("GET", "POST", "PUT", "DELETE")));
        assertTrue(cors.getAllowedHeaders().contains("Authorization"));
    }
}
