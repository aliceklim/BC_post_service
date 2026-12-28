package faang.school.postservice.service.moderation;

import faang.school.postservice.model.Comment;
import faang.school.postservice.service.CommentService;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

/** Checks new and edited comments for forbidden words. */
@Slf4j
@Setter
@Service
@RequiredArgsConstructor
public class CommentModeratorSchedulerService {
    private final CommentService commentService;
    private final ModerationDictionary moderationDictionary;

    @Value("${comment.batch.size}")
    private int batchSize;

    @Scheduled(cron = "${comment.moderator.scheduler.cron}")
    public void moderateComments() {
        long lastId = 0;
        int checked = 0;
        List<Comment> batch;
        do {
            batch = commentService.findUnchecked(lastId, batchSize);
            for (Comment comment : batch) {
                boolean isClean = !moderationDictionary.checkWordContent(comment.getContent());
                commentService.saveCheck(comment, isClean);
                lastId = comment.getId();
            }
            checked += batch.size();
        } while (batch.size() == batchSize);
        log.info("Checked {} comments for forbidden words", checked);
    }
}
