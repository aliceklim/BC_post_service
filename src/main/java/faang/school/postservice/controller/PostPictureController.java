package faang.school.postservice.controller;

import faang.school.postservice.service.picture.PictureSize;
import faang.school.postservice.service.picture.PostPictureService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/posts/{postId}/pictures")
public class PostPictureController {
    private final PostPictureService pictureService;

    @GetMapping("/{pictureId}")
    @Operation(summary = "Get a picture of a post that you may see")
    public ResponseEntity<byte[]> getPicture(@PathVariable long postId, @PathVariable UUID pictureId,
                                             @RequestParam(defaultValue = "SMALL") PictureSize size) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                // The picture behind an address never changes, so the browser never has to ask for it again
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate().immutable())
                .body(pictureService.get(postId, pictureId, size));
    }

    @PostMapping(consumes = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE})
    @Operation(summary = "Add a picture to your own post or draft. The request body is the file itself")
    public UUID addPicture(@PathVariable long postId, InputStream file) throws IOException {
        return pictureService.add(postId, file);
    }

    @DeleteMapping("/{pictureId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a picture of your own post or draft")
    public void deletePicture(@PathVariable long postId, @PathVariable UUID pictureId) {
        pictureService.delete(postId, pictureId);
    }
}
