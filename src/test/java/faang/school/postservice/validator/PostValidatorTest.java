package faang.school.postservice.validator;

import faang.school.postservice.client.ProjectServiceClient;
import faang.school.postservice.client.UserServiceClient;
import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.post.PostDto;
import faang.school.postservice.exception.ActionNotPermittedException;
import faang.school.postservice.model.Post;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PostValidatorTest {
    private final UUID authorId = new UUID(0L, 1L);
    private final UUID otherUserId = new UUID(0L, 2L);

    @Mock
    private UserServiceClient userService;
    @Mock
    private ProjectServiceClient projectService;
    @Mock
    private UserContext userContext;
    @InjectMocks
    private PostValidator postValidator;

    @Test
    void authorCanChangeOwnPost() {
        when(userContext.getUserId()).thenReturn(new UUID(0L, 1L));

        assertDoesNotThrow(() -> postValidator.validateCurrentUserIsAuthor(postOf(authorId)));
    }

    @Test
    void otherUserCannotChangePost() {
        when(userContext.getUserId()).thenReturn(otherUserId);

        assertThrows(ActionNotPermittedException.class,
                () -> postValidator.validateCurrentUserIsAuthor(postOf(authorId)));
    }

    @Test
    void nobodyCanChangePostWithoutAuthor() {
        assertThrows(ActionNotPermittedException.class,
                () -> postValidator.validateCurrentUserIsAuthor(postOf(null)));
    }

    @Test
    void cannotCreatePostForAnotherUser() {
        when(userContext.getUserId()).thenReturn(otherUserId);
        PostDto post = PostDto.builder().authorId(authorId).content("Hello").build();

        assertThrows(ActionNotPermittedException.class, () -> postValidator.validateData(post));
    }

    private Post postOf(UUID userId) {
        return Post.builder().id(1L).authorId(userId).build();
    }
}
