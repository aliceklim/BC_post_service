package faang.school.postservice.controller;

import faang.school.postservice.dto.album.AlbumDto;
import faang.school.postservice.dto.album.SaveAlbumDto;
import faang.school.postservice.dto.post.PostDto;
import faang.school.postservice.service.AlbumService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Only the author can change an album. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/albums")
public class AlbumController {
    private final AlbumService albumService;

    @Operation(summary = "Get the albums of an author that you may see")
    @GetMapping
    public List<AlbumDto> getAlbums(@RequestParam UUID authorId) {
        return albumService.getAlbumsOf(authorId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AlbumDto createAlbum(@RequestBody @Valid SaveAlbumDto album) {
        return albumService.create(album);
    }

    @GetMapping("/{albumId}")
    public AlbumDto getAlbum(@PathVariable long albumId) {
        return albumService.getAlbum(albumId);
    }

    @PutMapping("/{albumId}")
    public AlbumDto updateAlbum(@PathVariable long albumId, @RequestBody @Valid SaveAlbumDto album) {
        return albumService.update(albumId, album);
    }

    @DeleteMapping("/{albumId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAlbum(@PathVariable long albumId) {
        albumService.delete(albumId);
    }

    @GetMapping("/{albumId}/posts")
    public List<PostDto> getAlbumPosts(@PathVariable long albumId) {
        return albumService.getPosts(albumId);
    }

    @PutMapping("/{albumId}/posts/{postId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addPostToAlbum(@PathVariable long albumId, @PathVariable long postId) {
        albumService.addPost(albumId, postId);
    }

    @DeleteMapping("/{albumId}/posts/{postId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removePostFromAlbum(@PathVariable long albumId, @PathVariable long postId) {
        albumService.removePost(albumId, postId);
    }

    @Operation(summary = "Get the IDs of your albums that have this post")
    @GetMapping("/mine/with-post/{postId}")
    public List<Long> getOwnAlbumIdsWithPost(@PathVariable long postId) {
        return albumService.getOwnAlbumIdsWith(postId);
    }
}
