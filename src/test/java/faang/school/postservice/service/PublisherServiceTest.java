package faang.school.postservice.service;

import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.mapper.PostEventMapperImpl;
import faang.school.postservice.messaging.publisher.redis.PostEventPublisher;
import faang.school.postservice.model.Post;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.*;
import java.util.UUID;

@ExtendWith(MockitoExtension.class)
public class PublisherServiceTest {
    @Spy
    private PostEventMapperImpl postEventMapper;
    @Mock
    private PostEventPublisher eventPublisher;
    @Mock
    private UserContext userContext;
    @InjectMocks
    private PublisherService publisherService;
    private Post post;

    @BeforeEach
    void initPost() {
        post = Post.builder()
                .id(1L)
                .authorId(new UUID(0L, 2L))
                .build();
    }

    @Test
    void testPublishPostEventToRedis() {
        publisherService.publishPostEventToRedis(post);

        verify(userContext).getUserId();
        verify(eventPublisher).publish(any());
    }
}