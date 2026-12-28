package faang.school.postservice.controller;

import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.comment.CommentCountDto;
import faang.school.postservice.dto.comment.CommentDto;
import faang.school.postservice.service.CommentService;
import faang.school.postservice.validator.CommentValidator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/comments")
@Tag(name = "CommentController", description = "Creates, updates. deletes gets comments for a post")
@Slf4j
public class CommentController {

    private final CommentService commentService;
    private final CommentValidator commentValidator;
    private final UserContext userContext;

    @PostMapping("/new")
    @Operation(
            summary = "Comment creation",
            description = "Creates a comment for a post"
    )
    @Parameter(description = "Receives a commentDto")
    public CommentDto createComment(@Valid @RequestBody CommentDto commentDto) {
        log.info("Endpoint <createComment>, uri='/comments/new' was called");
        commentValidator.validateNewComment(
                commentDto.getId(), commentDto.getPostId(), userContext.getUserId(), commentDto.getAuthorId());

        return commentService.create(commentDto);
    }

    @PutMapping("/edit")
    @Operation(
            summary = "Updates",
            description = "Updates an existing comment"
    )
    @Parameter(description = "Receives a commentDto to update existing comment")
    public CommentDto updateComment(@Valid @RequestBody CommentDto commentDto) {
        log.info("Endpoint <updateComment>, uri='/comments/edit' was called");
        commentValidator.validateExistingComment(
                commentDto.getId(), commentDto.getPostId(), userContext.getUserId(), commentDto.getAuthorId());

        return commentService.update(commentDto);
    }

    @DeleteMapping("/{commentId}")
    @Operation(
            summary = "Deletion",
            description = "Deletes a comment by id"
    )
    @Parameter(description = "Receives a commentId to be deleted")
    public void deleteComment(@PathVariable Long commentId) {
        log.info("Endpoint <deleteComment>, uri='/comments/{}' was called", commentId);

        commentService.delete(commentId);
    }

    @GetMapping("/counts")
    @Operation(summary = "Get the number of comments on several posts, at most 100")
    public List<CommentCountDto> getCounts(@RequestParam List<Long> postIds) {
        return commentService.getCounts(postIds);
    }

    @GetMapping("/{postId}")
    @Operation(
            summary = "Gets a list of comments for postId")
    @Parameter(description = "Receives a postId to search for its comments, return a page of 20 comments")
    public Page<CommentDto> getCommentsByPost(@PathVariable @NotNull Long postId,
                                              @PageableDefault(size = 20) Pageable pageable) {
        log.info("Endpoint <getCommentsForPost>, uri='/comments/{}' was called", postId);

        return commentService.getCommentsByPost(postId, pageable);
    }
}