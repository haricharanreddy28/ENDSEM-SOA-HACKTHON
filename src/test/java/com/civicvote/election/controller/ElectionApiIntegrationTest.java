package com.civicvote.election.controller;

import com.civicvote.common.security.TestTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test: the whole Election Service (Spring Security, controllers,
 * service, JPA relationships) running against an in-memory H2 database.
 */
// Pinned here because test properties outrank environment variables such as JWT_SECRET.
@SpringBootTest(properties = {"jwt.secret=" + TestTokens.SECRET,
        "auth.bootstrap.admin-id=test-admin", "auth.bootstrap.admin-password=test-admin-password-123456"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ElectionApiIntegrationTest {

    private static final String ADMIN = TestTokens.adminBearer();
    private static final String VOTER = TestTokens.voterBearer("voter-1", 1L);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullElectionLifecycleWithCandidates() throws Exception {
        long id = createElection("Lifecycle 2026",
                "[{\"candidateCode\":\"CAND-A\",\"name\":\"Asha Rao\",\"party\":\"Green\"}]");

        // Candidates sub-resource: POST, GET, PUT, DELETE
        String added = mockMvc.perform(post("/elections/" + id + "/candidates").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateCode\":\"CAND-B\",\"name\":\"Ben\",\"party\":\"Blue\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/elections/" + id + "/candidates/")))
                .andReturn().getResponse().getContentAsString();
        long candidateB = objectMapper.readTree(added).get("candidateId").asLong();

        mockMvc.perform(put("/elections/" + id + "/candidates/" + candidateB).header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateCode\":\"CAND-B\",\"name\":\"Ben Thomas\",\"party\":\"Blue\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ben Thomas"));
        mockMvc.perform(post("/elections/" + id + "/candidates").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"candidateCode\":\"CAND-C\",\"name\":\"Chen\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/elections/" + id + "/candidates").header("Authorization", VOTER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
        mockMvc.perform(delete("/elections/" + id + "/candidates/" + candidateB).header("Authorization", ADMIN))
                .andExpect(status().isNoContent());

        // Open, then candidates are frozen
        mockMvc.perform(put("/elections/" + id).header("Authorization", ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(update("Lifecycle 2026", "OPEN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.candidates", hasSize(2)));
        mockMvc.perform(post("/elections/" + id + "/candidates").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"candidateCode\":\"CAND-D\",\"name\":\"Dev\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/elections/" + id).header("Authorization", ADMIN))
                .andExpect(status().isConflict());

        // Filter by status, then close; reopening is not allowed
        mockMvc.perform(get("/elections?status=open").header("Authorization", VOTER))
                .andExpect(jsonPath("$[?(@.electionId == " + id + ")]").exists());
        mockMvc.perform(put("/elections/" + id).header("Authorization", ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(update("Lifecycle 2026", "CLOSED")))
                .andExpect(status().isOk());
        mockMvc.perform(put("/elections/" + id).header("Authorization", ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(update("Lifecycle 2026", "OPEN")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(containsString("PENDING -> OPEN -> CLOSED")));
    }

    @Test
    void pendingElectionCanBeDeleted() throws Exception {
        long id = createElection("To delete", "[]");

        mockMvc.perform(delete("/elections/" + id).header("Authorization", ADMIN))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/elections/" + id).header("Authorization", ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("election " + id + " not found"))
                .andExpect(jsonPath("$.path").value("/elections/" + id))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void cannotOpenElectionWithoutCandidates() throws Exception {
        long id = createElection("No candidates", "[]");

        mockMvc.perform(put("/elections/" + id).header("Authorization", ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content(update("No candidates", "OPEN")))
                .andExpect(status().isConflict());
    }

    @Test
    void duplicateElectionIsConflict() throws Exception {
        createElection("Duplicate check", "[]");

        mockMvc.perform(post("/elections").header("Authorization", ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionName\":\"Duplicate check\",\"electionDate\":\"2026-11-15\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsRequestsWithoutToken() throws Exception {
        mockMvc.perform(get("/elections"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void rejectsTamperedToken() throws Exception {
        // A voter rewrites the payload to claim ADMIN while keeping the original signature.
        String[] parts = VOTER.substring(7).split("\\.");
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"iss\":\"civicvote-auth\",\"aud\":\"civicvote-api\",\"sub\":\"voter-1\",\"role\":\"ADMIN\","
                        + "\"iat\":" + (System.currentTimeMillis() / 1000) + ",\"exp\":9999999999}").getBytes());

        mockMvc.perform(post("/elections").header("Authorization", "Bearer " + parts[0] + "." + forgedPayload + "." + parts[2])
                        .contentType(MediaType.APPLICATION_JSON).content("{\"electionName\":\"x\",\"electionDate\":\"2026-11-15\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void votersCanReadButNotChangeElections() throws Exception {
        mockMvc.perform(get("/elections").header("Authorization", VOTER))
                .andExpect(status().isOk());
        mockMvc.perform(post("/elections").header("Authorization", VOTER).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionName\":\"x\",\"electionDate\":\"2026-11-15\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("administrator role required"));
        mockMvc.perform(delete("/elections/1").header("Authorization", VOTER))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsInvalidElectionWithFieldErrors() throws Exception {
        mockMvc.perform(post("/elections").header("Authorization", ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionName\":\"\",\"electionDate\":\"15/11/2026\",\"status\":\"OPEN\","
                                + "\"candidates\":[{\"candidateCode\":\"bad code\",\"name\":\"\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("validation failed"))
                .andExpect(jsonPath("$.fields.electionName").exists())
                .andExpect(jsonPath("$.fields.electionDate").value("electionDate must use the yyyy-MM-dd format"))
                .andExpect(jsonPath("$.fields.status").exists())
                .andExpect(jsonPath("$.fields['candidates[0].candidateCode']").exists());
    }

    @Test
    void malformedRequestsGetProperStatusCodes() throws Exception {
        mockMvc.perform(post("/elections").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/elections/abc").header("Authorization", ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/elections").header("Authorization", ADMIN))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(post("/elections").header("Authorization", ADMIN)
                        .contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(get("/elections?status=SOMETIMES").header("Authorization", ADMIN))
                .andExpect(status().isBadRequest());
    }

    private long createElection(String name, String candidatesJson) throws Exception {
        String body = mockMvc.perform(post("/elections").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"electionName\":\"" + name + "\",\"electionDate\":\"2026-11-15\",\"candidates\":"
                                + candidatesJson + "}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("electionId").asLong();
    }

    private static String update(String name, String status) {
        return "{\"electionName\":\"" + name + "\",\"electionDate\":\"2026-11-15\",\"status\":\"" + status + "\"}";
    }
}
