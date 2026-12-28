package faang.school.postservice.dto.album;

import faang.school.postservice.model.album.AlbumVisibility;

import java.time.LocalDateTime;
import java.util.UUID;

public record AlbumDto(long id,
                       String title,
                       String description,
                       UUID authorId,
                       AlbumVisibility visibility,
                       long postCount,
                       LocalDateTime createdAt) {
}
