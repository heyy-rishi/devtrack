package com.devtrack.controller;

import com.devtrack.dto.request.CreateCommentRequest;
import com.devtrack.dto.request.UpdateCommentRequest;
import com.devtrack.dto.response.CommentResponse;
import com.devtrack.security.UserPrincipal;
import com.devtrack.service.CommentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/issues/{issueId}/comments")
@Tag(name = "Comments", description = "Collaborate on issues through threaded comments")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @PostMapping
    @Operation(summary = "Add a comment to an issue (PROJECT_MANAGER or DEVELOPER)")
    public ResponseEntity<CommentResponse> addComment(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @Valid @RequestBody CreateCommentRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(commentService.addComment(projectId, issueId, request, principal));
    }

    @GetMapping
    @Operation(summary = "List comments on an issue in chronological order")
    public ResponseEntity<List<CommentResponse>> listComments(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(commentService.listComments(projectId, issueId, principal));
    }

    @PatchMapping("/{commentId}")
    @Operation(summary = "Edit your own comment")
    public ResponseEntity<CommentResponse> updateComment(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @PathVariable Long commentId,
            @Valid @RequestBody UpdateCommentRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(commentService.updateComment(projectId, issueId, commentId, request, principal));
    }

    @DeleteMapping("/{commentId}")
    @Operation(summary = "Delete a comment (author or PROJECT_MANAGER)")
    public ResponseEntity<Void> deleteComment(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @PathVariable Long commentId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        commentService.deleteComment(projectId, issueId, commentId, principal);
        return ResponseEntity.noContent().build();
    }
}
