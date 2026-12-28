package faang.school.postservice.dto.post;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PostDto {
    @NotNull
    private Long id;
    @NotBlank(message = "Content can't be cannot be empty")
    @Size(min = 1, max = 4096, message = "Content should be at least 1 symbol long and max 4096 symbols")
    private String content;
    @NotNull
    private UUID authorId;
    private Long projectId;
    private List<Long> likesId;
    private List<Long> commentsId;
    /** In the order they were added. Changes only through the picture addresses. */
    private List<UUID> pictureIds;
    private Long adId;
    private boolean published;
    private LocalDateTime publishedAt;
    private LocalDateTime scheduledAt;
    private boolean deleted;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** True when the text has forbidden words, so only the author sees it. */
    private boolean hidden;
}
