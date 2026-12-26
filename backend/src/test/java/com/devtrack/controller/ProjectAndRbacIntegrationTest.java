package com.devtrack.controller;

import com.devtrack.dto.request.AddProjectMemberRequest;
import com.devtrack.dto.request.CreateProjectRequest;
import com.devtrack.dto.request.RegisterRequest;
import com.devtrack.dto.request.UpdateProjectMemberRoleRequest;
import com.devtrack.dto.request.UpdateProjectRequest;
import com.devtrack.enums.ProjectRole;
import com.devtrack.repository.ActivityLogRepository;
import com.devtrack.repository.CommentRepository;
import com.devtrack.repository.IssueRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProjectAndRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private IssueRepository issueRepository;

    @Autowired
    private ProjectMemberRepository projectMemberRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private UserRepository userRepository;

    private String pmToken;
    private Long pmUserId;
    private String devToken;
    private String viewerToken;
    private Long viewerUserId;
    private String outsiderToken;

    @BeforeEach
    void setUp() throws Exception {
        activityLogRepository.deleteAll();
        commentRepository.deleteAll();
        issueRepository.deleteAll();
        projectMemberRepository.deleteAll();
        projectRepository.deleteAll();
        userRepository.deleteAll();

        AuthInfo pm = registerUser("Manager", "pm@devtrack.io");
        AuthInfo dev = registerUser("Developer", "dev@devtrack.io");
        AuthInfo viewer = registerUser("Viewer", "viewer@devtrack.io");
        AuthInfo outsider = registerUser("Outsider", "outsider@devtrack.io");

        pmToken = pm.token();
        pmUserId = pm.userId();
        devToken = dev.token();
        viewerToken = viewer.token();
        viewerUserId = viewer.userId();
        outsiderToken = outsider.token();
    }

    @Test
    void creatorBecomesProjectManagerAndDuplicateKeyConflicts() throws Exception {
        Long projectId = createProject(pmToken, "DevTrack Core", "dev", "Core platform");

        mockMvc.perform(get("/api/v1/projects/{id}", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectKey").value("DEV"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.myRole").value("PROJECT_MANAGER"));

        mockMvc.perform(get("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].projectKey").value("DEV"));

        // Case-insensitive duplicate key -> 409 Conflict
        CreateProjectRequest dup = new CreateProjectRequest("Another", "DEV", "Dup");
        mockMvc.perform(post("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dup)))
                .andExpect(status().isConflict());
    }

    @Test
    void enforcesProjectLevelRbacAcrossRolesAndOutsiders() throws Exception {
        Long projectId = createProject(pmToken, "Payments", "PAY", "Billing service");

        addMember(projectId, "dev@devtrack.io", ProjectRole.DEVELOPER);
        addMember(projectId, "viewer@devtrack.io", ProjectRole.VIEWER);

        // Outsider is blocked from reading project & members -> 403
        mockMvc.perform(get("/api/v1/projects/{id}", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(outsiderToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/projects/{id}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(outsiderToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(outsiderToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        // Non-existent project -> 404
        mockMvc.perform(get("/api/v1/projects/{id}", 999999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken)))
                .andExpect(status().isNotFound());

        // Developer & Viewer can read project & list members
        mockMvc.perform(get("/api/v1/projects/{id}", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(devToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRole").value("DEVELOPER"));
        mockMvc.perform(get("/api/v1/projects/{id}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        // Developer & Viewer CANNOT update, archive, or manage members -> 403
        UpdateProjectRequest update = new UpdateProjectRequest("Hacked", "Nope");
        mockMvc.perform(patch("/api/v1/projects/{id}", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/projects/{id}", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewerToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/{id}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddProjectMemberRequest("outsider@devtrack.io", ProjectRole.VIEWER))))
                .andExpect(status().isForbidden());
    }

    @Test
    void protectsLastProjectManagerAndRejectsMutationsOnArchivedProject() throws Exception {
        Long projectId = createProject(pmToken, "Platform", "PLAT", "Infra");
        addMember(projectId, "viewer@devtrack.io", ProjectRole.VIEWER);

        // Duplicate member -> 409
        mockMvc.perform(post("/api/v1/projects/{id}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddProjectMemberRequest("viewer@devtrack.io", ProjectRole.DEVELOPER))))
                .andExpect(status().isConflict());

        // Cannot demote last PROJECT_MANAGER -> 400
        mockMvc.perform(patch("/api/v1/projects/{id}/members/{uid}", projectId, pmUserId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateProjectMemberRoleRequest(ProjectRole.DEVELOPER))))
                .andExpect(status().isBadRequest());

        // Cannot remove last PROJECT_MANAGER -> 400
        mockMvc.perform(delete("/api/v1/projects/{id}/members/{uid}", projectId, pmUserId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken)))
                .andExpect(status().isBadRequest());

        // Promote viewer to PROJECT_MANAGER -> now demoting original PM succeeds
        mockMvc.perform(patch("/api/v1/projects/{id}/members/{uid}", projectId, viewerUserId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateProjectMemberRoleRequest(ProjectRole.PROJECT_MANAGER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PROJECT_MANAGER"));

        // Archive project -> 204
        mockMvc.perform(delete("/api/v1/projects/{id}", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken)))
                .andExpect(status().isNoContent());

        // Updating archived project -> 400
        mockMvc.perform(patch("/api/v1/projects/{id}", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProjectRequest("Renamed", "Desc"))))
                .andExpect(status().isBadRequest());
    }

    private AuthInfo registerUser(String name, String email) throws Exception {
        RegisterRequest req = new RegisterRequest(name, email, "StrongPass123!");
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return new AuthInfo(json.get("accessToken").asText(), json.get("user").get("id").asLong());
    }

    private Long createProject(String token, String name, String key, String description) throws Exception {
        CreateProjectRequest req = new CreateProjectRequest(name, key, description);
        MvcResult result = mockMvc.perform(post("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private void addMember(Long projectId, String email, ProjectRole role) throws Exception {
        mockMvc.perform(post("/api/v1/projects/{id}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddProjectMemberRequest(email, role))))
                .andExpect(status().isCreated());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private record AuthInfo(String token, Long userId) {
    }
}
