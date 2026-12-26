package faang.school.postservice.dto.album;

import faang.school.postservice.model.album.AlbumVisibility;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AlbumUpdateDto {
    private String title;
    private String description;
    @NotNull
    private UUID authorId;
    private List<Long> postsId;
    private AlbumVisibility visibility;
    private List<UUID> usersWithAccessIds;
    private LocalDateTime updatedAt;
}
