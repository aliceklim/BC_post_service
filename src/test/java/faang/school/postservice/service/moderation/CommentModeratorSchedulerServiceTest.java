package faang.school.postservice.service.moderation;

import faang.school.postservice.model.Comment;
import faang.school.postservice.service.CommentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommentModeratorSchedulerServiceTest {
    @Mock
    private CommentService commentService;
    private CommentModeratorSchedulerService moderator;

    @BeforeEach
    void setUp() {
        ModerationDictionary dictionary = new ModerationDictionary();
        dictionary.initDictionary();
        moderator = new CommentModeratorSchedulerService(commentService, dictionary);
        moderator.setBatchSize(2);
    }

    @Test
    void checksAllCommentsInBatches() {
        Comment clean = comment(3, "Nice post");
        Comment rude = comment(5, "Shit, what a post!");
        Comment last = comment(8, "Thanks");
        when(commentService.findUnchecked(0, 2)).thenReturn(List.of(clean, rude));
        when(commentService.findUnchecked(5, 2)).thenReturn(List.of(last));

        moderator.moderateComments();

        verify(commentService).saveCheck(clean, true);
        verify(commentService).saveCheck(rude, false);
        verify(commentService).saveCheck(last, true);
        verifyNoMoreInteractions(commentService);
    }

    @Test
    void doesNothingWithoutNewComments() {
        when(commentService.findUnchecked(0, 2)).thenReturn(List.of());

        moderator.moderateComments();

        verifyNoMoreInteractions(commentService);
    }

    private Comment comment(long id, String content) {
        return Comment.builder().id(id).content(content).build();
    }
}
