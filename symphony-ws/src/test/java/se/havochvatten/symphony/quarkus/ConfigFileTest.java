package se.havochvatten.symphony.quarkus;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reads application.properties as a file, so it sees every profile, including those no test runs in. A JDBC URL that
 * applies to the test profile, even through a multi-profile key such as {@code %dev,test.} or a parent profile,
 * silently turns Dev Services off.
 */
class ConfigFileTest {
    private static final Path APPLICATION_PROPERTIES = Path.of("src/main/resources/application.properties");

    @Test
    void noUnprofiledOrTestJdbcUrl() throws IOException {
        assertEquals(List.of(), jdbcUrlsReachingTests(read(APPLICATION_PROPERTIES)));
    }

    /** With the local profile as its parent, for example, the test profile would get the local JDBC URL. */
    @Test
    void testProfileHasNoParent() throws IOException {
        assertEquals(List.of(), profileParentsReachingTests(read(APPLICATION_PROPERTIES)));
    }

    @Test
    void rootPathIsUnprofiled() throws IOException {
        List<Entry> entries = read(APPLICATION_PROPERTIES);
        assertEquals("/symphony-ws", unprofiledValue(entries, "quarkus.http.root-path"));
        assertEquals(List.of(), profiledRootPaths(entries));
    }

    @Test
    void schemaManagementIsNoneEverywhere() throws IOException {
        List<Entry> entries = read(APPLICATION_PROPERTIES);
        assertEquals("none", unprofiledValue(entries, "quarkus.hibernate-orm.schema-management.strategy"));
        assertEquals(List.of(), schemaManagementOtherThanNone(entries));
    }

    @Test
    void checksCatchProfiledKeys() throws IOException {
        List<Entry> entries = parse("""
            quarkus.datasource.jdbc.url=jdbc:postgresql://a/x
            %test.quarkus.datasource.jdbc.url=jdbc:postgresql://b/x
            %dev,test,prod.quarkus.datasource.jdbc.url=jdbc:postgresql://c/x
            "%dev,test".quarkus.datasource.jdbc.url=jdbc:postgresql://d/x
            %prod.quarkus.datasource.jdbc.url=jdbc:postgresql://e/x
            %dev,prod.quarkus.datasource.jdbc.url=jdbc:postgresql://f/x
            %local.quarkus.http.root-path=/other
            %prod,dev.quarkus.hibernate-orm.schema-management.strategy=update
            %dev.quarkus.hibernate-orm.database.generation=drop-and-create
            quarkus.hibernate-orm.schema-management.strategy=none
            quarkus.config.profile.parent=local
            %test.quarkus.config.profile.parent=local
            %dev,test.smallrye.config.profile.parent=local
            %dev.quarkus.config.profile.parent=local
            """);

        assertEquals(Set.of(
                "quarkus.datasource.jdbc.url",
                "%test.quarkus.datasource.jdbc.url",
                "%dev,test,prod.quarkus.datasource.jdbc.url",
                "\"%dev,test\".quarkus.datasource.jdbc.url"),
            Set.copyOf(jdbcUrlsReachingTests(entries)));
        assertEquals(Set.of(
                "quarkus.config.profile.parent",
                "%test.quarkus.config.profile.parent",
                "%dev,test.smallrye.config.profile.parent"),
            Set.copyOf(profileParentsReachingTests(entries)));
        assertEquals(List.of("%local.quarkus.http.root-path"), profiledRootPaths(entries));
        assertEquals(Set.of(
                "%prod,dev.quarkus.hibernate-orm.schema-management.strategy",
                "%dev.quarkus.hibernate-orm.database.generation"),
            Set.copyOf(schemaManagementOtherThanNone(entries)));
    }

    private static List<String> jdbcUrlsReachingTests(List<Entry> entries) {
        return keysReachingTests(entries, "quarkus.datasource.jdbc.url");
    }

    /** The key of Quarkus and the one of SmallRye Config, which Quarkus maps it to. */
    private static List<String> profileParentsReachingTests(List<Entry> entries) {
        return keysReachingTests(entries, "config.profile.parent");
    }

    private static List<String> keysReachingTests(List<Entry> entries, String nameEnd) {
        return entries.stream()
            .filter(e -> e.name.endsWith(nameEnd))
            .filter(e -> e.profiles.isEmpty() || e.profiles.contains("test"))
            .map(e -> e.key)
            .toList();
    }

    private static List<String> profiledRootPaths(List<Entry> entries) {
        return entries.stream()
            .filter(e -> e.name.endsWith("quarkus.http.root-path"))
            .filter(e -> !e.profiles.isEmpty())
            .map(e -> e.key)
            .toList();
    }

    /** Both the current key and its older name, which Quarkus still reads. */
    private static List<String> schemaManagementOtherThanNone(List<Entry> entries) {
        return entries.stream()
            .filter(e -> e.name.endsWith("schema-management.strategy") || e.name.endsWith("database.generation"))
            .filter(e -> !e.value.equals("none"))
            .map(e -> e.key)
            .toList();
    }

    private static String unprofiledValue(List<Entry> entries, String name) {
        List<String> values = entries.stream()
            .filter(e -> e.profiles.isEmpty() && e.name.equals(name))
            .map(e -> e.value)
            .toList();
        assertTrue(values.size() == 1, () -> "expected one unprofiled " + name + ", found " + values);
        return values.get(0);
    }

    private static List<Entry> read(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return parse(reader);
        }
    }

    private static List<Entry> parse(String text) throws IOException {
        return parse(new StringReader(text));
    }

    /** One entry per key, with the profile list split off: {@code %dev,test.a.b} is profiles [dev, test], name a.b. */
    private static List<Entry> parse(Reader reader) throws IOException {
        Properties props = new Properties();
        props.load(reader);
        List<Entry> entries = new ArrayList<>();
        for (String key : props.stringPropertyNames()) {
            String value = props.getProperty(key).trim();
            String unquoted = key.startsWith("\"%") ? key.replaceFirst("^\"(%[^\"]*)\"", "$1") : key;
            if (unquoted.startsWith("%")) {
                int dot = unquoted.indexOf('.');
                List<String> profiles = Arrays.stream(unquoted.substring(1, dot).split(","))
                    .map(String::trim)
                    .toList();
                entries.add(new Entry(key, profiles, unquoted.substring(dot + 1), value));
            } else {
                entries.add(new Entry(key, List.of(), key, value));
            }
        }
        return entries;
    }

    private record Entry(String key, List<String> profiles, String name, String value) {}
}
