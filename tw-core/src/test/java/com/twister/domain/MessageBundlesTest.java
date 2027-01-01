package com.twister.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.twister.domain.access.Role;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderAction;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemStatus;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every message key tw-core throws or shows exists in the English bundle and in its Russian translation. The keys are
 * read from the string literals of the sources, so a new key cannot be forgotten.
 */
class MessageBundlesTest {

    private static final Pattern KEY_LITERAL = Pattern.compile("\"([a-z][a-zA-Z]*(?:\\.[a-zA-Z]+)+)\"");

    @Test
    void englishBundleHasEveryKey() {
        Properties english = bundle("i18n/core/messages.properties");

        Set<String> missing = new TreeSet<>(expectedKeys());
        missing.removeAll(english.stringPropertyNames());

        assertEquals(Set.of(), missing);
    }

    @Test
    void russianBundleTranslatesExactlyTheEnglishKeys() {
        Properties english = bundle("i18n/core/messages.properties");
        Properties russian = bundle("i18n/core/messages_ru.properties");

        assertEquals(english.stringPropertyNames(), russian.stringPropertyNames());
        russian.stringPropertyNames()
                .forEach(key -> assertFalse(russian.getProperty(key).isBlank(), key));
    }

    @Test
    void sourcesThrowMessageKeys() {
        assertTrue(literalKeys().contains("order.items.notDone"));
    }

    private static Set<String> expectedKeys() {
        Set<String> keys = new TreeSet<>(literalKeys());
        displayKeys(keys, "order.status.", OrderStatus.values());
        displayKeys(keys, "order.action.", OrderAction.values());
        displayKeys(keys, "order.approvalChannel.", ApprovalChannel.values());
        displayKeys(keys, "payment.kind.", PaymentKind.values());
        displayKeys(keys, "payment.method.", PaymentMethod.values());
        displayKeys(keys, "workItem.status.", WorkItemStatus.values());
        displayKeys(keys, "workItem.action.", WorkItemAction.values());
        displayKeys(keys, "access.role.", Role.values());
        return keys;
    }

    private static void displayKeys(Set<String> keys, String prefix, Enum<?>[] values) {
        Arrays.stream(values).map(value -> prefix + value.name()).forEach(keys::add);
    }

    private static Set<String> literalKeys() {
        Set<String> keys = new TreeSet<>();
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            sources.filter(path -> path.toString().endsWith(".java")).forEach(path -> {
                Matcher matcher = KEY_LITERAL.matcher(read(path));
                while (matcher.find()) {
                    keys.add(matcher.group(1));
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return keys;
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
            assertNotNull(stream, resource);
            Properties properties = new Properties();
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return properties;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
