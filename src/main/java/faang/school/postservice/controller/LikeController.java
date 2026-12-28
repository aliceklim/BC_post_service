package faang.school.postservice.controller;

import faang.school.postservice.dto.like.LikesDto;
import faang.school.postservice.service.LikeService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Likes always belong to the logged-in user, so nobody can like something for someone else. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class LikeController {
    private final LikeService likeService;

    @Operation(summary = "Get the likes of several posts, at most 100")
    @GetMapping("/posts/likes")
    public List<LikesDto> getPostLikes(@RequestParam List<Long> ids) {
        return likeService.getPostLikes(ids);
    }

    @PutMapping("/posts/{postId}/like")
    public LikesDto likePost(@PathVariable long postId) {
        return likeService.likePost(postId);
    }

    @DeleteMapping("/posts/{postId}/like")
    public LikesDto unlikePost(@PathVariable long postId) {
        return likeService.unlikePost(postId);
    }

    @Operation(summary = "Get the likes of several comments, at most 100")
    @GetMapping("/comments/likes")
    public List<LikesDto> getCommentLikes(@RequestParam List<Long> ids) {
        return likeService.getCommentLikes(ids);
    }

    @PutMapping("/comments/{commentId}/like")
    public LikesDto likeComment(@PathVariable long commentId) {
        return likeService.likeComment(commentId);
    }

    @DeleteMapping("/comments/{commentId}/like")
    public LikesDto unlikeComment(@PathVariable long commentId) {
        return likeService.unlikeComment(commentId);
    }

    @Operation(summary = "Get the likes of several albums, at most 100")
    @GetMapping("/albums/likes")
    public List<LikesDto> getAlbumLikes(@RequestParam List<Long> ids) {
        return likeService.getAlbumLikes(ids);
    }

    @PutMapping("/albums/{albumId}/like")
    public LikesDto likeAlbum(@PathVariable long albumId) {
        return likeService.likeAlbum(albumId);
    }

    @DeleteMapping("/albums/{albumId}/like")
    public LikesDto unlikeAlbum(@PathVariable long albumId) {
        return likeService.unlikeAlbum(albumId);
    }
}
