package faang.school.postservice.service.picture;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.errors.MinioException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import faang.school.postservice.exception.StorageException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Keeps the pictures in a private MinIO bucket. Only this service reads it, for logged-in users. */
@Component
public class PictureStorage {
    private final MinioClient minio;
    private final String bucket;

    public PictureStorage(MinioClient minio, @Value("${minio.postPictureBucket}") String bucket) {
        this.minio = minio;
        this.bucket = bucket;
    }

    public void save(long postId, UUID pictureId, Map<PictureSize, byte[]> pictures) {
        call(() -> {
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            for (Map.Entry<PictureSize, byte[]> picture : pictures.entrySet()) {
                byte[] bytes = picture.getValue();
                minio.putObject(PutObjectArgs.builder()
                        .bucket(bucket)
                        .object(name(postId, pictureId, picture.getKey()))
                        .contentType("image/jpeg")
                        .stream(new ByteArrayInputStream(bytes), bytes.length, -1)
                        .build());
            }
            return null;
        });
    }

    public Optional<byte[]> find(long postId, UUID pictureId, PictureSize size) {
        return call(() -> {
            try (InputStream picture = minio.getObject(GetObjectArgs.builder()
                    .bucket(bucket).object(name(postId, pictureId, size)).build())) {
                return Optional.of(picture.readAllBytes());
            } catch (ErrorResponseException e) {
                String code = e.errorResponse().code();
                if ("NoSuchKey".equals(code) || "NoSuchBucket".equals(code)) {
                    return Optional.empty();
                }
                throw e;
            }
        });
    }

    public void delete(long postId, UUID pictureId) {
        call(() -> {
            for (PictureSize size : PictureSize.values()) {
                minio.removeObject(RemoveObjectArgs.builder()
                        .bucket(bucket).object(name(postId, pictureId, size)).build());
            }
            return null;
        });
    }

    private static String name(long postId, UUID pictureId, PictureSize size) {
        return postId + "/" + pictureId + "-" + size.name().toLowerCase() + ".jpg";
    }

    private static <T> T call(StorageCall<T> call) {
        try {
            return call.run();
        } catch (MinioException | IOException | GeneralSecurityException e) {
            throw new StorageException("The picture storage did not answer. Try again later.", e);
        }
    }

    private interface StorageCall<T> {
        T run() throws MinioException, IOException, GeneralSecurityException;
    }
}
