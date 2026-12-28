package faang.school.postservice.service.moderation;

import jakarta.annotation.PostConstruct;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
@Setter
@Slf4j
public class ModerationDictionary {
    private static final String FILE = "profanity-words.txt";

    private Set<String> obsceneWordsDictionary;

    /** Returns true when the text has a forbidden word. Also finds words with punctuation around or inside them. */
    public boolean checkWordContent(String content) {
        String text = content.toLowerCase();
        Stream<String> words = Stream.of(text.split("[^\\p{L}\\p{N}]+"));
        Stream<String> wordsWithoutPunctuation = Stream.of(text.split("\\s+"))
                .map(word -> word.replaceAll("[^\\p{L}\\p{N}]", ""));

        return Stream.concat(words, wordsWithoutPunctuation).anyMatch(obsceneWordsDictionary::contains);
    }

    @PostConstruct
    public void initDictionary() {
        try {
            obsceneWordsDictionary = new ClassPathResource(FILE).getContentAsString(StandardCharsets.UTF_8)
                    .lines()
                    .map(word -> word.trim().toLowerCase())
                    .filter(word -> !word.isEmpty())
                    .collect(Collectors.toSet());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + FILE, e);
        }
        log.info("Loaded {} forbidden words", obsceneWordsDictionary.size());
    }
}
