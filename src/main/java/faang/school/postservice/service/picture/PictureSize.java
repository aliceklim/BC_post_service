package faang.school.postservice.service.picture;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PictureSize {
    /** Next to the text of a post. */
    SMALL(800),
    /** The full picture. */
    LARGE(2048);

    /** The longer side is never longer than this. */
    private final int pixels;
}
