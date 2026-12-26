package faang.school.postservice.mapper.redis;

import faang.school.postservice.dto.post.RedisPostDto;
import faang.school.postservice.model.redis.RedisPost;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RedisPostMapperTest {

    private final RedisPostMapper mapper = new RedisPostMapperImpl(new RedisCommentMapperImpl());

    @Test
    void toRedisPostDtoKeepsPostIdTest() {
        RedisPost post = RedisPost.builder().postId(7L).content("content").build();

        RedisPostDto dto = mapper.toRedisPostDto(post);

        assertEquals(7L, dto.getId());
        assertEquals("content", dto.getContent());
    }
}
