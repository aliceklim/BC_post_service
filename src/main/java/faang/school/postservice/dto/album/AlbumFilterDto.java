package faang.school.postservice.dto.album;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AlbumFilterDto {
    private String title;
    private UUID authorId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
