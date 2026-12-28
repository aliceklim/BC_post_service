package faang.school.postservice.service;

import faang.school.postservice.client.UserServiceClient;
import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.album.AlbumDto;
import faang.school.postservice.dto.album.SaveAlbumDto;
import faang.school.postservice.dto.post.PostDto;
import faang.school.postservice.exception.ActionNotPermittedException;
import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.exception.EntityNotFoundException;
import faang.school.postservice.mapper.PostMapper;
import faang.school.postservice.model.Post;
import faang.school.postservice.model.album.Album;
import faang.school.postservice.model.album.AlbumVisibility;
import faang.school.postservice.repository.AlbumRepository;
import faang.school.postservice.repository.AlbumRepository.AlbumSize;
import faang.school.postservice.repository.PostRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Users group their own published posts into albums and choose who can see each album. */
@Service
@RequiredArgsConstructor
public class AlbumService {
    private static final int MAX_ALBUMS = 100;
    private static final int MAX_POSTS = 100;

    private final AlbumRepository albumRepository;
    private final PostRepository postRepository;
    private final PostMapper postMapper;
    private final UserServiceClient userServiceClient;
    private final UserContext userContext;

    /** The albums of this author that the logged-in user may see, the newest first. */
    @Transactional(readOnly = true)
    public List<AlbumDto> getAlbumsOf(UUID authorId) {
        List<Album> albums = albumRepository.findAllByAuthorIdOrderByCreatedAtDescIdDesc(authorId);
        boolean mayDependOnFollowing = albums.stream()
                .anyMatch(album -> album.getVisibility() == AlbumVisibility.ONLY_SUBSCRIBERS);
        boolean isFollower = mayDependOnFollowing && !isOwnId(authorId) && isFollowerOf(authorId);
        return toDtos(albums.stream().filter(album -> isVisible(album, isFollower)).toList());
    }

    @Transactional(readOnly = true)
    public AlbumDto getAlbum(long albumId) {
        return toDto(findVisibleAlbum(albumId));
    }

    /** All posts of the album, the newest first. There are never more than MAX_POSTS. */
    @Transactional(readOnly = true)
    public List<PostDto> getPosts(long albumId) {
        findVisibleAlbum(albumId);
        return postRepository.findAllInAlbum(albumId, userContext.getUserId()).stream().map(postMapper::toDto).toList();
    }

    /** Which albums of the logged-in user have this post. */
    @Transactional(readOnly = true)
    public List<Long> getOwnAlbumIdsWith(long postId) {
        return albumRepository.findAlbumIdsWithPost(userContext.getUserId(), postId);
    }

    @Transactional
    public AlbumDto create(SaveAlbumDto dto) {
        UUID userId = userContext.getUserId();
        if (albumRepository.countByAuthorId(userId) >= MAX_ALBUMS) {
            throw new DataValidationException(String.format("You can have at most %d albums", MAX_ALBUMS));
        }
        return save(Album.builder().authorId(userId).build(), dto);
    }

    @Transactional
    public AlbumDto update(long albumId, SaveAlbumDto dto) {
        return save(findOwnAlbum(albumId), dto);
    }

    /** The posts themselves stay. */
    @Transactional
    public void delete(long albumId) {
        albumRepository.delete(findOwnAlbum(albumId));
    }

    /** Does nothing when the post is in the album already. */
    @Transactional
    public void addPost(long albumId, long postId) {
        findOwnAlbum(albumId);
        Post post = postRepository.findPublishedAndNotDeletedBy(postId)
                .orElseThrow(() -> new EntityNotFoundException(String.format("Post %d not found", postId)));
        if (!isOwnId(post.getAuthorId())) {
            throw new ActionNotPermittedException("You can only add your own posts");
        }
        albumRepository.addPost(albumId, postId);
        if (countPosts(List.of(albumId)).getOrDefault(albumId, 0L) > MAX_POSTS) {
            throw new DataValidationException(String.format("An album can have at most %d posts", MAX_POSTS));
        }
    }

    @Transactional
    public void removePost(long albumId, long postId) {
        findOwnAlbum(albumId);
        albumRepository.removePost(albumId, postId);
    }

    private AlbumDto save(Album album, SaveAlbumDto dto) {
        String description = dto.description();
        album.setTitle(dto.title().trim());
        album.setDescription(description == null || description.isBlank() ? null : description.trim());
        album.setVisibility(dto.visibility());
        try {
            return toDto(albumRepository.saveAndFlush(album));
        } catch (DataIntegrityViolationException e) {
            // The database allows each title once per author
            throw new DataValidationException("You already have an album with this title");
        }
    }

    /** Leaves out unknown albums too. */
    @Transactional(readOnly = true)
    public List<Long> keepVisible(Collection<Long> albumIds) {
        Map<UUID, Boolean> isFollowerByAuthor = new HashMap<>();
        return albumRepository.findAllById(albumIds).stream()
                .filter(album -> isVisible(album, album.getVisibility() == AlbumVisibility.ONLY_SUBSCRIBERS
                        && !isOwnId(album.getAuthorId())
                        && isFollowerByAuthor.computeIfAbsent(album.getAuthorId(), this::isFollowerOf)))
                .map(Album::getId).toList();
    }

    /** Albums that the logged-in user may not see look the same as albums that do not exist. */
    @Transactional(readOnly = true)
    public Album findVisibleAlbum(long albumId) {
        return albumRepository.findById(albumId).filter(this::isVisible).orElseThrow(() -> notFound(albumId));
    }

    private Album findOwnAlbum(long albumId) {
        Album album = albumRepository.findAndLock(albumId).orElseThrow(() -> notFound(albumId));
        if (!isOwnId(album.getAuthorId())) {
            if (isVisible(album)) {
                throw new ActionNotPermittedException("Only the author can change this album");
            }
            throw notFound(albumId);
        }
        return album;
    }

    private boolean isVisible(Album album) {
        boolean isFollower = album.getVisibility() == AlbumVisibility.ONLY_SUBSCRIBERS
                && !isOwnId(album.getAuthorId()) && isFollowerOf(album.getAuthorId());
        return isVisible(album, isFollower);
    }

    private boolean isVisible(Album album, boolean isFollower) {
        return isOwnId(album.getAuthorId()) || switch (album.getVisibility()) {
            case ALL_USERS -> true;
            case ONLY_SUBSCRIBERS -> isFollower;
            case ONLY_AUTHOR -> false;
        };
    }

    private boolean isOwnId(UUID userId) {
        return userContext.getUserId().equals(userId);
    }

    private boolean isFollowerOf(UUID authorId) {
        List<UUID> followerIds = userServiceClient.getUser(authorId).getFollowerIds();
        return followerIds != null && followerIds.contains(userContext.getUserId());
    }

    private Map<Long, Long> countPosts(List<Long> albumIds) {
        if (albumIds.isEmpty()) {
            return Map.of();
        }
        return albumRepository.countPosts(albumIds, userContext.getUserId()).stream()
                .collect(Collectors.toMap(AlbumSize::getAlbumId, AlbumSize::getPosts));
    }

    private AlbumDto toDto(Album album) {
        return toDtos(List.of(album)).get(0);
    }

    private List<AlbumDto> toDtos(List<Album> albums) {
        Map<Long, Long> postCounts = countPosts(albums.stream().map(Album::getId).toList());
        return albums.stream()
                .map(album -> new AlbumDto(album.getId(), album.getTitle(), album.getDescription(),
                        album.getAuthorId(), album.getVisibility(), postCounts.getOrDefault(album.getId(), 0L),
                        album.getCreatedAt()))
                .toList();
    }

    private static EntityNotFoundException notFound(long albumId) {
        return new EntityNotFoundException(String.format("Album %d not found", albumId));
    }
}
