package faang.school.postservice.validator;

import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.exception.ActionNotPermittedException;
import faang.school.postservice.client.ProjectServiceClient;
import faang.school.postservice.client.UserServiceClient;
import faang.school.postservice.dto.post.PostDto;
import faang.school.postservice.exception.EntityNotFoundException;
import faang.school.postservice.exception.SamePostAuthorException;
import faang.school.postservice.exception.UpdatePostException;
import faang.school.postservice.model.Post;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class PostValidator {

    private final UserServiceClient userService;
    private final ProjectServiceClient projectService;
    private final UserContext userContext;

    public void validateData(PostDto postDto) {
        UUID userId = postDto.getAuthorId();
        Long projectId = postDto.getProjectId();

        if (userId != null && projectId != null) {
            throw new SamePostAuthorException("The author of the post cannot be both a user and a project");
        }
        if (userId != null) {
            validateCurrentUserIs(userId);
            validateUserId(userId);
        } else {
            validateProjectId(projectId);
        }
    }

    /** Posts of projects have no author, so this check doesn't cover them. */
    public void validateCurrentUserIsAuthor(Post post) {
        if (post.getAuthorId() != null) {
            validateCurrentUserIs(post.getAuthorId());
        }
    }

    private void validateCurrentUserIs(UUID authorId) {
        if (!authorId.equals(userContext.getUserId())) {
            throw new ActionNotPermittedException("Only author can perform this action");
        }
    }

    public void validateAuthorUpdate(Post post, PostDto updatePost) {
        UUID authorId = post.getAuthorId();
        Long projectId = post.getProjectId();
        UUID updateAuthorId = updatePost.getAuthorId();
        Long updateProjectId = updatePost.getProjectId();

        if (authorId != null) {
            if (updateAuthorId == null || !updateAuthorId.equals(authorId)) {
                throw new UpdatePostException("Author of the post cannot be deleted or changed");
            }
        } else {
            if (updateProjectId == null || !updateProjectId.equals(projectId)) {
                throw new UpdatePostException("Project id cannot be deleted or changed");
            }
        }
    }

    public void validateUserId(UUID id) {
        try {
            userService.getUser(id, id);
        } catch (FeignException e) {
            System.out.println("FeignException" + e.getMessage());
            e.printStackTrace();
            throw new EntityNotFoundException("This user is not found");
        }
    }

    public void validateProjectId(long id) {
        try {
            projectService.getProject(id);
        } catch (FeignException e) {
            throw new EntityNotFoundException("This project is not found");
        }
    }
}
