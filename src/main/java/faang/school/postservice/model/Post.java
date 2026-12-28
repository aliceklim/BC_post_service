package faang.school.postservice.model;

import faang.school.postservice.model.ad.Ad;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "post")
public class Post {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(name = "content", nullable = false, length = 4096)
    private String content;

    @Column(name = "author_id")
    private UUID authorId;

    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "views")
    private long views;

    @OneToMany(mappedBy = "post", orphanRemoval = true)
    private List<Like> likes;

    @OneToMany(mappedBy = "post", orphanRemoval = true)
    private List<Comment> comments;

    @ManyToMany(cascade = {CascadeType.PERSIST, CascadeType.MERGE}, fetch = FetchType.LAZY)
    @JoinTable(
            name = "post_hashtag",
            joinColumns = @JoinColumn(name = "post_id"),
            inverseJoinColumns = @JoinColumn(name = "hashtag_id")
    )
    @Builder.Default
    private Set<Hashtag> hashtags = new HashSet<>();

    @OneToOne(mappedBy = "post", cascade = CascadeType.ALL)
    private Ad ad;

    @Column(name = "published", nullable = false)
    private boolean published;

    @Column(name = "corrected", nullable = false)
    private boolean corrected;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt;

    @Column(name = "deleted", nullable = false)
    private boolean deleted;

    @CreationTimestamp
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Only for reading. PostPictureService adds and deletes pictures. */
    @OneToMany
    @JoinColumn(name = "post_id", insertable = false, updatable = false)
    @OrderBy("place")
    @BatchSize(size = 100)
    private List<PostPicture> pictures;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "verified_date")
    private LocalDateTime verifiedDate;

    @Column(name = "verified", nullable = false)
    private boolean verified;

    /** Saves the result of the check for forbidden words. */
    public void setChecked(boolean isClean) {
        verified = isClean;
        verifiedDate = LocalDateTime.now();
    }

    /** Only the author sees a text with forbidden words. */
    public boolean isHidden() {
        return !verified;
    }

    public boolean isVisibleTo(UUID viewerId) {
        return published && !deleted && (!isHidden() || (authorId != null && authorId.equals(viewerId)));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Post post = (Post) o;
        return id == post.id && views == post.views && published == post.published && corrected == post.corrected &&
                deleted == post.deleted && verified == post.verified && Objects.equals(content, post.content) &&
                Objects.equals(authorId, post.authorId) && Objects.equals(projectId, post.projectId) &&
                Objects.equals(likes, post.likes) && Objects.equals(comments, post.comments) &&
                Objects.equals(hashtags, post.hashtags) &&
                Objects.equals(ad, post.ad) && Objects.equals(publishedAt, post.publishedAt) &&
                Objects.equals(scheduledAt, post.scheduledAt) && Objects.equals(createdAt, post.createdAt) &&
                Objects.equals(updatedAt, post.updatedAt) && Objects.equals(pictures, post.pictures) &&
                Objects.equals(verifiedDate, post.verifiedDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, content, authorId, projectId, views, likes, comments, hashtags, ad, published,
                corrected, publishedAt, scheduledAt, deleted, createdAt, updatedAt, pictures, verifiedDate, verified);
    }
}
