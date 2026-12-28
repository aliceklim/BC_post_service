package faang.school.postservice.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.util.UUID;

/** The files themselves are in the picture storage. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "post_picture")
public class PostPicture implements Persistable<UUID> {
    @Id
    private UUID id;

    @Column(name = "post_id", nullable = false)
    private long postId;

    /** Set by the database: pictures added later have a higher number. */
    @Column(name = "place", insertable = false, updatable = false)
    private Long place;

    public PostPicture(UUID id, long postId) {
        this(id, postId, null);
    }

    /** Without this, saving a new picture would first look for an old one with the same ID. */
    @Override
    public boolean isNew() {
        return place == null;
    }
}
