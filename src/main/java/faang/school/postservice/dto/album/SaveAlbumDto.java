package faang.school.postservice.dto.album;

import faang.school.postservice.model.album.AlbumVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The author is always the logged-in user. */
public record SaveAlbumDto(
        @NotBlank(message = "Give the album a title")
        @Size(max = 64, message = "A title can be at most 64 characters")
        String title,
        @Size(max = 4096, message = "A description can be at most 4096 characters")
        String description,
        @NotNull(message = "Choose who can see the album")
        AlbumVisibility visibility) {
}
