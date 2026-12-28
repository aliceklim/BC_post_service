package faang.school.postservice.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.config.security.SecurityConfig;
import faang.school.postservice.service.AlbumService;
import faang.school.postservice.service.CommentService;
import faang.school.postservice.service.picture.PostPictureService;
import faang.school.postservice.validator.CommentValidator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({CommentController.class, AlbumController.class, PostPictureController.class})
@Import({SecurityConfig.class, UserContext.class})
@TestPropertySource(properties = "POST_SERVICE_CLIENT_SECRET=test")
class CommentSecurityTest {
    private static final UUID ALICE = new UUID(0L, 1L);
    private static final UUID BOB = new UUID(0L, 2L);

    @Autowired
    private MockMvc mvc;
    @MockBean
    private CommentService commentService;
    @MockBean
    private CommentValidator commentValidator;
    @MockBean
    private AlbumService albumService;
    @MockBean
    private PostPictureService pictureService;
    @MockBean
    private JwtDecoder decoder;

    @Test
    void refusesRequestsWithoutToken() throws Exception {
        mvc.perform(delete("/api/v1/comments/1").header("x-user-id", ALICE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(commentService);
    }

    @Test
    void takesUserFromTokenAndIgnoresHeader() throws Exception {
        mvc.perform(post("/api/v1/comments/new")
                        .header(HttpHeaders.AUTHORIZATION, token("default"))
                        .header("x-user-id", BOB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"postId\":7,\"content\":\"Hi\",\"authorId\":\"" + BOB + "\"}"))
                .andExpect(status().isOk());

        verify(commentValidator).validateNewComment(null, 7L, ALICE, BOB);
    }

    @Test
    void refusesOtherServices() throws Exception {
        mvc.perform(delete("/api/v1/comments/1").header(HttpHeaders.AUTHORIZATION, token("service")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(commentService);
    }

    @Test
    void albumsAreOnlyForLoggedInUsers() throws Exception {
        mvc.perform(get("/api/v1/albums/1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/albums/1").header(HttpHeaders.AUTHORIZATION, token("service")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(albumService);

        mvc.perform(get("/api/v1/albums/1/posts").header(HttpHeaders.AUTHORIZATION, token("default")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/albums/mine/with-post/7").header(HttpHeaders.AUTHORIZATION, token("default")))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/albums/1/posts/7").header(HttpHeaders.AUTHORIZATION, token("default")))
                .andExpect(status().isNoContent());
        verify(albumService).getPosts(1);
        verify(albumService).getOwnAlbumIdsWith(7);
        verify(albumService).removePost(1, 7);
    }

    @Test
    void picturesAreOnlyForLoggedInUsers() throws Exception {
        String address = "/api/v1/posts/7/pictures";
        mvc.perform(get(address + "/" + BOB)).andExpect(status().isUnauthorized());
        mvc.perform(get(address + "/" + BOB).header(HttpHeaders.AUTHORIZATION, token("service")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(pictureService);

        mvc.perform(get(address + "/" + BOB).header(HttpHeaders.AUTHORIZATION, token("default")))
                .andExpect(status().isOk());
        mvc.perform(post(address).contentType(MediaType.IMAGE_PNG).header(HttpHeaders.AUTHORIZATION, token("default")))
                .andExpect(status().isOk());
        mvc.perform(post(address).contentType("image/svg+xml").header(HttpHeaders.AUTHORIZATION, token("default")))
                .andExpect(status().is4xxClientError());
        mvc.perform(delete(address + "/" + BOB).header(HttpHeaders.AUTHORIZATION, token("default")))
                .andExpect(status().isNoContent());
    }

    @Test
    void refusesAddressesTheAppDoesNotUse() throws Exception {
        for (String path : List.of("/api/v1/posts/author/" + BOB + "/all", "/api/v1/posts/drafts/projects/1",
                "/api/v1/posts/all/hashtag/")) {
            mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token("default")))
                    .andExpect(status().isForbidden());
        }
        for (String path : List.of("/api/v1/posts/forcecorrect", "/api/v1/heat-feed")) {
            mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, token("default")))
                    .andExpect(status().isForbidden());
        }
    }

    private String token(String role) {
        when(decoder.decode("good")).thenReturn(Jwt.withTokenValue("good").header("alg", "RS256")
                .subject(ALICE.toString()).claim("realm_access", Map.of("roles", List.of(role))).build());
        return "Bearer good";
    }
}
