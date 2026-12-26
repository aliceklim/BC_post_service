package faang.school.postservice.dto.user;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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
public class UserDto {
    private UUID id;
    private String username;
    private String name;
    private String surname;
    private String email;
    private List<UUID> followerIds;
    private List<UUID> followeeIds;
    private String phone;
    private String aboutMe;
    private boolean active;
    private String city;
    private Integer experience;
    private List<UUID> mentors;
    private List<UUID> mentees;
    private CountryDto country;
    private List<GoalDto> goals;
    private List<SkillDto> skills;
    private PreferredContact preference;
    public enum PreferredContact {
        EMAIL, SMS, TELEGRAM
    }
}
