package faang.school.postservice.service.moderation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModerationDictionaryTest {
    private final ModerationDictionary dictionary = new ModerationDictionary();

    @BeforeEach
    void setUp() {
        dictionary.setObsceneWordsDictionary(Set.of("shit", "drug", "fuck"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"you are piece of shit", "drug in this post", "f.u.c.k.", "SHIT!", "oh,shit,no", "oh\nshit\nno"})
    void findsForbiddenWords(String text) {
        assertTrue(dictionary.checkWordContent(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"this is good content", "Zhenya <3", "drugstore", "Привет, Алёна!", "", "..."})
    void acceptsOtherTexts(String text) {
        assertFalse(dictionary.checkWordContent(text));
    }

    @Test
    void readsWordsFromTheFile() {
        dictionary.initDictionary();

        assertTrue(dictionary.checkWordContent("Shit happens"));
        assertFalse(dictionary.checkWordContent(""));
    }
}
