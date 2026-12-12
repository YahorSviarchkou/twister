package com.twister.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every message key tw-workflow throws exists in the workflow or core bundle and in its Russian translation. Keys
 * are read from the sources: each kind passed to {@code NotFoundException} needs {@code <what>.notFound} and
 * {@code <what>.stale} (repositories throw the latter), and literal keys passed to {@code DomainException} or by its
 * subclasses to {@code super} are taken as they are.
 */
class MessageBundlesTest {

    private static final Pattern STORED_KIND = Pattern.compile("new (?:NotFound|StaleData)Exception\\(\"(\\w+)\"");
    private static final Pattern LITERAL_KEY = Pattern.compile("(?:new DomainException|super)\\(\"([a-z][\\w.]*)\"");

    @Test
    void englishBundleHasEveryKey() {
        Set<String> keys =
                new TreeSet<>(bundle("i18n/workflow/messages.properties").stringPropertyNames());
        keys.addAll(bundle("i18n/core/messages.properties").stringPropertyNames());
        assertThat(keys).containsAll(expectedKeys());
    }

    @Test
    void russianBundleTranslatesExactlyTheEnglishKeys() {
        Properties english = bundle("i18n/workflow/messages.properties");
        Properties russian = bundle("i18n/workflow/messages_ru.properties");

        assertThat(russian.stringPropertyNames()).isEqualTo(english.stringPropertyNames());
        russian.stringPropertyNames()
                .forEach(key -> assertThat(russian.getProperty(key)).as(key).isNotBlank());
    }

    @Test
    void sourcesThrowMessageKeys() {
        assertThat(expectedKeys()).contains("order.notFound", "order.stale", "access.denied", "access.notSignedIn");
    }

    private static Set<String> expectedKeys() {
        Set<String> keys = new TreeSet<>();
        for (String source : sources()) {
            Matcher kind = STORED_KIND.matcher(source);
            while (kind.find()) {
                keys.add(kind.group(1) + ".notFound");
                keys.add(kind.group(1) + ".stale");
            }
            Matcher literal = LITERAL_KEY.matcher(source);
            while (literal.find()) {
                keys.add(literal.group(1));
            }
        }
        return keys;
    }

    private static Set<String> sources() {
        Set<String> texts = new TreeSet<>();
        try (Stream<Path> paths = Files.walk(Path.of("src/main/java"))) {
            paths.filter(path -> path.toString().endsWith(".java")).forEach(path -> texts.add(read(path)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return texts;
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Properties bundle(String resource) {
        try (InputStream stream = MessageBundlesTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertThat(stream).as(resource).isNotNull();
            Properties properties = new Properties();
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return properties;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
