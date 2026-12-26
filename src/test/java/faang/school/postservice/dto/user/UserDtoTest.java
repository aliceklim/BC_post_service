package faang.school.postservice.dto.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UserDtoTest {

    private static final UUID USER_ID = new UUID(0L, 1L);
    private static final UUID FOLLOWER_ID = new UUID(0L, 2L);
    private static final UUID NESTED_ID = new UUID(0L, 3L);

    @Test
    void readsUserServiceResponseTest() throws Exception {
        String json = """
                {"id":"%s","name":"Alice","surname":"Klim","email":"alice@example.com","active":true,
                 "followerIds":["%s"],"followeeIds":[],"mentors":[],"mentees":[],
                 "country":{"id":"%s","title":"Italy"},
                 "goals":[{"id":"%s","title":"Learn Java","skillIds":["%s"],"userIds":["%s"]}],
                 "skills":[{"id":"%s","title":"Java"}],
                 "fieldAddedLater":"ignored"}
                """.formatted(USER_ID, FOLLOWER_ID, NESTED_ID, NESTED_ID, NESTED_ID, USER_ID, NESTED_ID);

        UserDto user = new ObjectMapper().readValue(json, UserDto.class);

        assertEquals(USER_ID, user.getId());
        assertEquals("Alice", user.getName());
        assertEquals("Klim", user.getSurname());
        assertEquals(List.of(FOLLOWER_ID), user.getFollowerIds());
        assertEquals("Italy", user.getCountry().getTitle());
        assertEquals(NESTED_ID, user.getGoals().get(0).getId());
        assertEquals("Java", user.getSkills().get(0).getTitle());
    }
}
