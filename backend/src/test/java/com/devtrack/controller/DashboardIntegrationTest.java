package com.devtrack.controller;

import com.devtrack.dto.request.AddProjectMemberRequest;
import com.devtrack.dto.request.CreateIssueRequest;
import com.devtrack.dto.request.CreateProjectRequest;
import com.devtrack.dto.request.RegisterRequest;
import com.devtrack.dto.request.UpdateIssueStatusRequest;
import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;
import com.devtrack.enums.IssueType;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ActivityLogRepository activityLogRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private IssueRepository issueRepository;
    @Autowired private ProjectMemberRepository projectMemberRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        activityLogRepository.deleteAll();
        commentRepository.deleteAll();
        issueRepository.deleteAll();
        projectMemberRepository.deleteAll();
        projectRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void aggregatesMetricsSafelyAcrossMultipleProjectsAndHandlesEmptyMembership() throws Exception {
        AuthInfo pm = register("Manager", "pm@devtrack.io");
        AuthInfo dev = register("Developer", "dev@devtrack.io");
        AuthInfo newcomer = register("New User", "new@devtrack.io");

        // New user with 0 projects gets clean zeroed dashboard (no SQL IN () error!)
        mockMvc.perform(get("/api/v1/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, bearer(newcomer.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProjects").value(0))
                .andExpect(jsonPath("$.totalIssues").value(0))
                .andExpect(jsonPath("$.issuesByStatus.OPEN").value(0))
                .andExpect(jsonPath("$.issuesByPriority.CRITICAL").value(0))
                .andExpect(jsonPath("$.assignedToMe.length()").value(0))
                .andExpect(jsonPath("$.recentActivity.length()").value(0));

        Long p1 = createProject(pm.token(), "Core", "CORE");
        Long p2 = createProject(pm.token(), "Mobile", "MOB");
        addMember(pm.token(), p1, "dev@devtrack.io", ProjectRole.DEVELOPER);

        Long i1 = createIssue(pm.token(), p1, "Bug 1", IssueType.BUG, IssuePriority.CRITICAL, dev.userId());
        Long i2 = createIssue(pm.token(), p1, "Task 1", IssueType.TASK, IssuePriority.HIGH, dev.userId());
        createIssue(pm.token(), p2, "Feature 1", IssueType.FEATURE, IssuePriority.LOW, pm.userId());

        // Transition i1 -> IN_PROGRESS, i2 -> RESOLVED
        updateStatus(pm.token(), p1, i1, IssueStatus.IN_PROGRESS);
        updateStatus(pm.token(), p1, i2, IssueStatus.RESOLVED);

        // PM sees both projects (3 total issues)
        mockMvc.perform(get("/api/v1/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, bearer(pm.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProjects").value(2))
                .andExpect(jsonPath("$.totalIssues").value(3))
                .andExpect(jsonPath("$.openIssues").value(1))
                .andExpect(jsonPath("$.inProgressIssues").value(1))
                .andExpect(jsonPath("$.resolvedIssues").value(1))
                .andExpect(jsonPath("$.assignedToMeCount").value(1))
                .andExpect(jsonPath("$.issuesByPriority.CRITICAL").value(1))
                .andExpect(jsonPath("$.issuesByPriority.HIGH").value(1))
                .andExpect(jsonPath("$.issuesByPriority.LOW").value(1))
                .andExpect(jsonPath("$.issuesByPriority.MEDIUM").value(0))
                .andExpect(jsonPath("$.issuesByStatus.CLOSED").value(0))
                .andExpect(jsonPath("$.recentActivity.length()").value(8));

        // Dev sees ONLY project p1 (2 issues, both assigned to dev)
        mockMvc.perform(get("/api/v1/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, bearer(dev.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProjects").value(1))
                .andExpect(jsonPath("$.totalIssues").value(2))
                .andExpect(jsonPath("$.assignedToMeCount").value(2))
                .andExpect(jsonPath("$.assignedToMe.length()").value(2));

        // Per-project dashboard enforces RBAC (dev blocked from p2 -> 403)
        mockMvc.perform(get("/api/v1/dashboard/projects/{pid}", p2)
                        .header(HttpHeaders.AUTHORIZATION, bearer(dev.token())))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/dashboard/projects/{pid}", p1)
                        .header(HttpHeaders.AUTHORIZATION, bearer(dev.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProjects").value(1))
                .andExpect(jsonPath("$.totalIssues").value(2));
    }

    private AuthInfo register(String name, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(name, email, "StrongPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return new AuthInfo(json.get("accessToken").asText(), json.get("user").get("id").asLong());
    }

    private Long createProject(String token, String name, String key) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateProjectRequest(name, key, "Desc"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private void addMember(String pmToken, Long pid, String email, ProjectRole role) throws Exception {
        mockMvc.perform(post("/api/v1/projects/{pid}/members", pid)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddProjectMemberRequest(email, role))))
                .andExpect(status().isCreated());
    }

    private Long createIssue(String token, Long pid, String title, IssueType type,
                             IssuePriority priority, Long assigneeId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/projects/{pid}/issues", pid)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateIssueRequest(title, "Desc", type, priority, assigneeId, null))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private void updateStatus(String token, Long pid, Long iid, IssueStatus status) throws Exception {
        mockMvc.perform(patch("/api/v1/projects/{pid}/issues/{iid}/status", pid, iid)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateIssueStatusRequest(status, 0L))))
                .andExpect(status().isOk());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private record AuthInfo(String token, Long userId) {
    }
}
