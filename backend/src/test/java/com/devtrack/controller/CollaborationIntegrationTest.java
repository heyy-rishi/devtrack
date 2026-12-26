package com.devtrack.controller;

import com.devtrack.dto.request.AddProjectMemberRequest;
import com.devtrack.dto.request.CreateCommentRequest;
import com.devtrack.dto.request.CreateIssueRequest;
import com.devtrack.dto.request.CreateProjectRequest;
import com.devtrack.dto.request.RegisterRequest;
import com.devtrack.dto.request.UpdateCommentRequest;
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

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CollaborationIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ActivityLogRepository activityLogRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private IssueRepository issueRepository;
    @Autowired private ProjectMemberRepository projectMemberRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private UserRepository userRepository;

    private String pmToken;
    private String devToken;
    private String viewerToken;
    private String outsiderToken;
    private Long projectId;
    private Long issueId;

    @BeforeEach
    void setUp() throws Exception {
        activityLogRepository.deleteAll();
        commentRepository.deleteAll();
        issueRepository.deleteAll();
        projectMemberRepository.deleteAll();
        projectRepository.deleteAll();
        userRepository.deleteAll();

        pmToken = register("Manager", "pm@devtrack.io");
        devToken = register("Developer", "dev@devtrack.io");
        viewerToken = register("Viewer", "viewer@devtrack.io");
        outsiderToken = register("Outsider", "outsider@devtrack.io");

        projectId = createProject(pmToken, "DevTrack Collab", "COL");
        addMember(projectId, "dev@devtrack.io", ProjectRole.DEVELOPER);
        addMember(projectId, "viewer@devtrack.io", ProjectRole.VIEWER);
        issueId = createIssue(pmToken, projectId, "Add comment thread");
    }

    @Test
    void enforcesCommentPermissionsAndRecordsAutomaticActivityLogs() throws Exception {
        // Viewer CANNOT add comments -> 403
        mockMvc.perform(post("/api/v1/projects/{pid}/issues/{iid}/comments", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateCommentRequest("Should fail"))))
                .andExpect(status().isForbidden());

        // Developer adds a comment -> 201
        MvcResult commentRes = mockMvc.perform(post("/api/v1/projects/{pid}/issues/{iid}/comments", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateCommentRequest("Investigating root cause"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authorName").value("Developer"))
                .andReturn();
        Long commentId = objectMapper.readTree(commentRes.getResponse().getContentAsString()).get("id").asLong();

        // Viewer CAN read comments -> 200
        mockMvc.perform(get("/api/v1/projects/{pid}/issues/{iid}/comments", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Outsider blocked from comments & activity -> 403
        mockMvc.perform(get("/api/v1/projects/{pid}/issues/{iid}/comments", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(outsiderToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/projects/{pid}/activities", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(outsiderToken)))
                .andExpect(status().isForbidden());

        // PM CANNOT edit someone else's comment -> 403
        mockMvc.perform(patch("/api/v1/projects/{pid}/issues/{iid}/comments/{cid}", projectId, issueId, commentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCommentRequest("Edited by PM"))))
                .andExpect(status().isForbidden());

        // Author CAN edit own comment -> 200
        mockMvc.perform(patch("/api/v1/projects/{pid}/issues/{iid}/comments/{cid}", projectId, issueId, commentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCommentRequest("Found the bug!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Found the bug!"));

        // PM changes issue status -> logged automatically
        mockMvc.perform(patch("/api/v1/projects/{pid}/issues/{iid}/status", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateIssueStatusRequest(IssueStatus.IN_REVIEW, 0L))))
                .andExpect(status().isOk());

        // PM CAN moderate-delete developer's comment -> 204
        mockMvc.perform(delete("/api/v1/projects/{pid}/issues/{iid}/comments/{cid}", projectId, issueId, commentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken)))
                .andExpect(status().isNoContent());

        // Project activity feed automatically recorded every action!
        mockMvc.perform(get("/api/v1/projects/{pid}/activities", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(viewerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].activityType", hasItem("PROJECT_CREATED")))
                .andExpect(jsonPath("$.content[*].activityType", hasItem("MEMBER_ADDED")))
                .andExpect(jsonPath("$.content[*].activityType", hasItem("ISSUE_CREATED")))
                .andExpect(jsonPath("$.content[*].activityType", hasItem("COMMENT_ADDED")))
                .andExpect(jsonPath("$.content[*].activityType", hasItem("COMMENT_UPDATED")))
                .andExpect(jsonPath("$.content[*].activityType", hasItem("ISSUE_STATUS_CHANGED")))
                .andExpect(jsonPath("$.content[*].activityType", hasItem("COMMENT_DELETED")));

        // Issue deletion preserves ISSUE_DELETED as a project-level audit record!
        mockMvc.perform(delete("/api/v1/projects/{pid}/issues/{iid}", projectId, issueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/projects/{pid}/activities", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].activityType", hasItem("ISSUE_DELETED")));
    }

    private String register(String name, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(name, email, "StrongPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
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

    private void addMember(Long projectId, String email, ProjectRole role) throws Exception {
        mockMvc.perform(post("/api/v1/projects/{pid}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(pmToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddProjectMemberRequest(email, role))))
                .andExpect(status().isCreated());
    }

    private Long createIssue(String token, Long projectId, String title) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/projects/{pid}/issues", projectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateIssueRequest(title, "Desc", IssueType.TASK, IssuePriority.MEDIUM, null, null))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return json.get("id").asLong();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
