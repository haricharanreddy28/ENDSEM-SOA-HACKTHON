package com.civicvote.auth.controller;

import com.civicvote.common.security.TestTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test: the whole Auth Service (Spring Security, controller, service,
 * JPA) running against an in-memory H2 database.
 */
// Pinned here because test properties outrank environment variables such as JWT_SECRET.
@SpringBootTest(properties = {"jwt.secret=" + TestTokens.SECRET,
        "auth.bootstrap.admin-id=test-admin", "auth.bootstrap.admin-password=test-admin-password-123456"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void bootstrapAdminLogsInAndManagesVoterLifecycle() throws Exception {
        String admin = login("test-admin", "test-admin-password-123456");

        mockMvc.perform(post("/auth/voters").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"voterId\":\"alice\",\"password\":\"alice-password-1\",\"eligibleElectionIds\":[1,2]}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/auth/voters/alice")))
                .andExpect(jsonPath("$.role").value("VOTER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        mockMvc.perform(get("/auth/voters").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].voterId", hasItem("alice")));
        mockMvc.perform(get("/auth/voters?electionId=2").header("Authorization", admin))
                .andExpect(jsonPath("$[0].voterId").value("alice"));

        String voter = login("alice", "alice-password-1");
        mockMvc.perform(get("/auth/validate").header("Authorization", voter))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("VOTER"))
                .andExpect(jsonPath("$.eligibleElectionIds[1]").value(2));

        mockMvc.perform(put("/auth/voters/alice").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(loginRequest("alice", "alice-password-1"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/auth/voters/alice").header("Authorization", admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/voters/alice").header("Authorization", admin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("voter alice not found"))
                .andExpect(jsonPath("$.path").value("/auth/voters/alice"));
    }

    @Test
    void adminCreatesAnotherAdminWhoCanLogIn() throws Exception {
        String admin = login("test-admin", "test-admin-password-123456");
        String body = "{\"adminId\":\"second-admin\",\"password\":\"second-admin-pass\"}";

        mockMvc.perform(post("/auth/admins").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(post("/auth/admins").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/auth/validate").header("Authorization", login("second-admin", "second-admin-pass")))
                .andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(post("/auth/admins").header("Authorization", TestTokens.voterBearer("bob", 1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"adminId\":\"x-admin\",\"password\":\"x-admin-password\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void wrongPasswordIsUnauthorized() throws Exception {
        mockMvc.perform(loginRequest("test-admin", "wrong-password"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("invalid credentials"));
    }

    @Test
    void loginValidatesBody() throws Exception {
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.voterId").value("voterId is required"))
                .andExpect(jsonPath("$.fields.password").value("password is required"));
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"voterId\":"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void protectedEndpointsNeedAToken() throws Exception {
        mockMvc.perform(get("/auth/validate"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));
        mockMvc.perform(get("/auth/voters").header("Authorization", "Bearer forged.token.value"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void votersCannotManageAccounts() throws Exception {
        mockMvc.perform(get("/auth/voters").header("Authorization", TestTokens.voterBearer("bob", 1L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("administrator role required"));
        mockMvc.perform(post("/auth/voters").header("Authorization", TestTokens.voterBearer("bob", 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"voterId\":\"eve\",\"password\":\"eve-password-12\",\"eligibleElectionIds\":[1]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void voterCreationIsValidated() throws Exception {
        String admin = TestTokens.adminBearer();
        mockMvc.perform(post("/auth/voters").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"voterId\":\"bad id!\",\"password\":\"short\",\"eligibleElectionIds\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.voterId").exists())
                .andExpect(jsonPath("$.fields.password").value("password must be at least 12 characters"))
                .andExpect(jsonPath("$.fields.eligibleElectionIds").exists());
    }

    @Test
    void duplicateVoterIsConflict() throws Exception {
        String admin = TestTokens.adminBearer();
        String body = "{\"voterId\":\"carol\",\"password\":\"carol-password-1\",\"eligibleElectionIds\":[1]}";
        mockMvc.perform(post("/auth/voters").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/auth/voters").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void corsPreflightIsAnsweredForAllowedOrigin() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/auth/login")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/auth/login")
                        .header("Origin", "https://hackthon-mu-tan.vercel.app")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://hackthon-mu-tan.vercel.app"));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/auth/login")
                        .header("Origin", "http://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    private org.springframework.test.web.servlet.RequestBuilder loginRequest(String id, String password) {
        return post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"voterId\":\"" + id + "\",\"password\":\"" + password + "\"}");
    }

    private String login(String id, String password) throws Exception {
        String body = mockMvc.perform(loginRequest(id, password))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("token").asText();
    }
}
