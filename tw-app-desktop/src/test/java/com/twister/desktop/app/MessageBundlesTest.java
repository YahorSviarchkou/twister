package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every text the desktop shows exists in English and in Russian: the {@code %key} of the FXML files and the keys the
 * code passes to messages, notifications, dialogs and the menu. Keys may come from the bundle of any module.
 */
class MessageBundlesTest {

    private static final List<String> MODULES = List.of("desktop", "javafx", "workflow", "core");
    private static final String KEY = "([a-z]\\w*(?:\\.\\w+)+)";
    private static final Pattern FXML_KEY = Pattern.compile("\"%" + KEY + "\"");
    // Menu items and sections take their section or id first, then the key.
    private static final Pattern CODE_KEY = Pattern.compile("(?:get|set|success|warning|error|confirm)\\(\\s*\"" + KEY
            + "\"|confirm\\(\\s*\"[^\"]+\",\\s*\"" + KEY + "\",\\s*\"" + KEY + "\"|showModal\\([^,]+,\\s*\"" + KEY
            + "\"|Navigation(?:Item|Section)\\([^,]+,\\s*\"" + KEY + "\"");

    @Test
    void russianBundleTranslatesExactlyTheEnglishKeys() {
        Properties english = bundle("desktop", "");
        Properties russian = bundle("desktop", "_ru");

        assertThat(russian.stringPropertyNames()).isEqualTo(english.stringPropertyNames());
        russian.stringPropertyNames()
                .forEach(key -> assertThat(russian.getProperty(key)).as(key).isNotBlank());
    }

    @Test
    void everyKeyTheDesktopUsesExists() {
        Set<String> used = usedKeys();
        assertThat(used)
                .contains(
                        "signIn.title",
                        "signIn.pin.wrong",
                        "users.resetPin",
                        "navigation.users",
                        "navigation.section.administration");

        for (String language : List.of("", "_ru")) {
            Set<String> known = new TreeSet<>();
            MODULES.forEach(module -> known.addAll(bundle(module, language).stringPropertyNames()));
            assertThat(known).as("keys of messages%s", language).containsAll(used);
        }
    }

    private static Set<String> usedKeys() {
        Set<String> keys = new TreeSet<>();
        collect(Path.of("src/main/resources"), ".fxml", FXML_KEY, keys);
        collect(Path.of("src/main/java"), ".java", CODE_KEY, keys);
        return keys;
    }

    private static void collect(Path root, String suffix, Pattern pattern, Set<String> keys) {
        try (Stream<Path> paths = Files.walk(root)) {
            paths.filter(path -> path.toString().endsWith(suffix)).forEach(path -> {
                Matcher matcher = pattern.matcher(read(path));
                while (matcher.find()) {
                    for (int group = 1; group <= matcher.groupCount(); group++) {
                        if (matcher.group(group) != null) {
                            keys.add(matcher.group(group));
                        }
                    }
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Properties bundle(String module, String language) {
        String resource = "i18n/" + module + "/messages" + language + ".properties";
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
