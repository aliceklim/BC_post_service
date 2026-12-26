package faang.school.postservice.dto.user;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class GoalDto {
    private UUID id;
    @NotNull(message = "Title cannot be null")
    @Size(min = 3, message = "Title must have at least 3 letters")
    private String title;
    private String description;
    private Long parentId;
    private GoalStatus status;
    private List<UUID> skillIds;
    private List<UUID> userIds;
    private List<String> skills;
}