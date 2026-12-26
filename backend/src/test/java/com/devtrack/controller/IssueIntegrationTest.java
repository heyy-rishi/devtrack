package com.devtrack.controller;

import com.devtrack.dto.request.AddProjectMemberRequest;
import com.devtrack.dto.request.AssignIssueRequest;
import com.devtrack.dto.request.CreateIssueRequest;
import com.devtrack.dto.request.CreateProjectRequest;
import com.devtrack.dto.request.RegisterRequest;
import com.devtrack.dto.request.UpdateIssuePriorityRequest;
import com.devtrack.dto.request.UpdateIssueRequest;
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

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IssueIntegrationTest {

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

    private AuthInfo pm;
    private AuthInfo dev1;
    private AuthInfo dev2;
    private AuthInfo viewer;
    private AuthInfo outsider;
    private Long projectId;
    private Long otherProjectId;

    @BeforeEach
    void setUp() throws Exception {
        activityLogRepository.deleteAll();
        commentRepository.deleteAll();
        issueRepository.deleteAll();
        projectMemberRepository.deleteAll();
        projectRepository.deleteAll();
        userRepository.deleteAll();

        pm = register("Manager", "pm@devtrack.io");
        dev1 = register("Dev One", "dev1@devtrack.io");
        dev2 = register("Dev Two", "dev2@devtrack.io");
        viewer = register("Viewer", "viewer@devtrack.io");
        outsider = register("Outsider", "outsider@devtrack.io");

        projectId = createProject(pm.token(), "DevTrack Core", "DEV");
        otherProjectId = createProject(pm.token(), "Other Project", "OTH");

        addMember(projectId, "dev1@devtrack.io", ProjectRole.DEVELOPER);
        addMember(projectId, "dev2@devtrack.io", ProjectRole.DEVELOPER);
        addMember(projectId, "viewer@devtrack.io", ProjectRole.VIEWER);
    }

    @Test
    void enforcesRoleRulesMemberOnlyAssignmentAndIdorProtection() throws Exception {
        // Assigning an outsider at creation fails -> 400
        CreateIssueRequest badAssignee = new CreateIssueRequest(
                "Invalid assignment", "Desc", IssueType.BUG, IssuePriority.HIGH, outsider.userId(), null);
        mockMvc.perform(post("/api/v1/projects/{pid}/issues", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pm.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badAssignee)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Assignee must be a member of this project"));

        // Developer CANNOT assign at creation -> 403
        CreateIssueRequest devAssign = new CreateIssueRequest(
                "Dev tries assign", "Desc", IssueType.TASK, IssuePriority.LOW, dev1.userId(), null);
        mockMvc.perform(post("/api/v1/projects/{pid}/issues", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(dev1.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(devAssign)))
                .andExpect(status().isForbidden());

        // Viewer CANNOT create issues -> 403
        CreateIssueRequest viewerCreate = new CreateIssueRequest(
                "Viewer issue", "Desc", IssueType.TASK, IssuePriority.LOW, null, null);
        mockMvc.perform(post("/api/v1/projects/{pid}/issues", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(viewerCreate)))
                .andExpect(status().isForbidden());

        // PM creates issue assigned to dev1 -> 201 (version = 0)
        Long issueId = createIssue(pm.token(), projectId, "Fix login bug", "Token check fails",
                IssueType.BUG, IssuePriority.CRITICAL, dev1.userId(), LocalDate.of(2027, 2, 1));

        // Cross-project IDOR lookup returns 404
        mockMvc.perform(get("/api/v1/projects/{pid}/issues/{iid}", otherProjectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pm.token())))
                .andExpect(status().isNotFound());

        // Outsider blocked -> 403
        mockMvc.perform(get("/api/v1/projects/{pid}/issues/{iid}", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(outsider.token())))
                .andExpect(status().isForbidden());

        // Viewer can read -> 200
        mockMvc.perform(get("/api/v1/projects/{pid}/issues/{iid}", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigneeName").value("Dev One"))
                .andExpect(jsonPath("$.version").value(0));

        // Unrelated developer (dev2) CANNOT edit dev1's issue -> 403
        mockMvc.perform(patch("/api/v1/projects/{pid}/issues/{iid}/status", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(dev2.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateIssueStatusRequest(IssueStatus.IN_PROGRESS, 0L))))
                .andExpect(status().isForbidden());

        // Assignee (dev1) CAN update status -> 200 (version increments 0 -> 1)
        mockMvc.perform(patch("/api/v1/projects/{pid}/issues/{iid}/status", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(dev1.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateIssueStatusRequest(IssueStatus.IN_PROGRESS, 0L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.version").value(1));

        // Stale version conflict -> 409 Conflict
        mockMvc.perform(patch("/api/v1/projects/{pid}/issues/{iid}/priority", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(dev1.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateIssuePriorityRequest(IssuePriority.LOW, 0L))))
                .andExpect(status().isConflict());

        // Developer CANNOT reassign or delete -> 403
        mockMvc.perform(patch("/api/v1/projects/{pid}/issues/{iid}/assignee", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(dev1.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignIssueRequest(dev2.userId(), null))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/projects/{pid}/issues/{iid}", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(dev1.token())))
                .andExpect(status().isForbidden());

        // PM can unassign and delete -> 200 / 204
        mockMvc.perform(patch("/api/v1/projects/{pid}/issues/{iid}/assignee", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pm.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignIssueRequest(null, 1L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigneeId").doesNotExist())
                .andExpect(jsonPath("$.version").value(2));

        mockMvc.perform(delete("/api/v1/projects/{pid}/issues/{iid}", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pm.token())))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/projects/{pid}/issues/{iid}", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pm.token())))
                .andExpect(status().isNotFound());
    }

    @Test
    void filtersSearchesPaginatesAndValidatesSortFields() throws Exception {
        Long id1 = createIssue(pm.token(), projectId, "Fix JWT refresh", "Handle expired tokens gracefully",
                IssueType.BUG, IssuePriority.CRITICAL, dev1.userId(), null);
        createIssue(pm.token(), projectId, "Add dark mode", "Theme toggle in React sidebar",
                IssueType.FEATURE, IssuePriority.LOW, dev2.userId(), null);
        createIssue(pm.token(), projectId, "Optimize SQL query", "Add index for JWT audit lookups",
                IssueType.IMPROVEMENT, IssuePriority.HIGH, dev1.userId(), null);

        // Move id1 to IN_PROGRESS
        mockMvc.perform(patch("/api/v1/projects/{pid}/issues/{iid}", projectId, id1)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pm.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateIssueRequest(null, null, null, null, IssueStatus.IN_PROGRESS, null, 0L))))
                .andExpect(status().isOk());

        // Filter by status + assigneeId
        mockMvc.perform(get("/api/v1/projects/{pid}/issues", projectId)
                        .param("status", "IN_PROGRESS")
                        .param("assigneeId", String.valueOf(dev1.userId()))
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Fix JWT refresh"));

        // Case-insensitive search across title OR description ("jwt" matches 2 issues)
        mockMvc.perform(get("/api/v1/projects/{pid}/issues", projectId)
                        .param("search", "jwt")
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(2));

        // Pagination (size=2)
        mockMvc.perform(get("/api/v1/projects/{pid}/issues", projectId)
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "createdAt,desc")
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.page.totalPages").value(2));

        // Invalid sort field -> 400 Bad Request
        mockMvc.perform(get("/api/v1/projects/{pid}/issues", projectId)
                        .param("sort", "reporter.passwordHash,asc")
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewer.token())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unsupported sort field: reporter.passwordHash"));
    }

    private AuthInfo register(String name, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(name, email, "StrongPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return new AuthInfo(json.get("accessToken").asText(), json.get("user").get("id").asLong());
    }

    private Long createProject(String token, String name, String key) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateProjectRequest(name, key, "Desc"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private void addMember(Long projectId, String email, ProjectRole role) throws Exception {
        mockMvc.perform(post("/api/v1/projects/{pid}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pm.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddProjectMemberRequest(email, role))))
                .andExpect(status().isCreated());
    }

    private Long createIssue(
            String token, Long projectId, String title, String desc,
            IssueType type, IssuePriority priority, Long assigneeId, LocalDate dueDate
    ) throws Exception {
        CreateIssueRequest req = new CreateIssueRequest(title, desc, type, priority, assigneeId, dueDate);
        MvcResult result = mockMvc.perform(post("/api/v1/projects/{pid}/issues", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private record AuthInfo(String token, Long userId) {
    }
}
