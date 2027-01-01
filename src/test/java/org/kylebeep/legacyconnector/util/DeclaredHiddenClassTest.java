package org.kylebeep.legacyconnector.util;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Member;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import testentries.HiddenModClasses;

/** Public members of a class that is not public can be used, as through the interface the game called them by; members that are not public stay closed. */
class DeclaredHiddenClassTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void theJvmItselfRefusesThem(boolean nested) throws Exception {
        Object own = HiddenModClasses.members(nested);
        var method = own.getClass().getMethod("open");
        assertThrows(IllegalAccessException.class, () -> method.invoke(own));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aPublicMemberIsOpen(boolean nested) throws Exception {
        Object own = HiddenModClasses.members(nested);
        Class<?> type = own.getClass();
        assertEquals("open", Declared.publicMethod(type, "open").invoke(own));
        assertEquals("open", Declared.method(type, "open").invoke(own));
        assertEquals("open", named(Declared.publicMethods(type), "open").invoke(own));
        assertEquals("open", named(Declared.methods(type), "open").invoke(own));
        assertEquals(1, Declared.publicField(type, "open").get(own));
        assertEquals(1, Declared.field(type, "open").get(own));
        assertEquals(1, named(Declared.publicFields(type), "open").get(own));
        assertEquals(1, named(Declared.fields(type), "open").get(own));
        assertNotNull(Declared.publicConstructor(type).newInstance());
        assertNotNull(Declared.constructor(type).newInstance());
        assertNotNull(Declared.publicConstructors(type)[0].newInstance());
        for (var made : Declared.constructors(type)) if (made.getParameterCount() == 0) assertNotNull(made.newInstance());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void anotherMemberStaysClosed(boolean nested) throws Exception {
        Object own = HiddenModClasses.members(nested);
        Class<?> type = own.getClass();
        assertThrows(IllegalAccessException.class, () -> Declared.method(type, "closed").invoke(own));
        assertThrows(IllegalAccessException.class, () -> named(Declared.methods(type), "closed").invoke(own));
        assertThrows(IllegalAccessException.class, () -> Declared.field(type, "closed").get(own));
        assertThrows(IllegalAccessException.class, () -> Declared.constructor(type, int.class).newInstance(3));
    }

    @Test
    void aClassOfTheJdkIsAnsweredAsBefore() {
        Class<?> hidden = List.of(1).getClass();
        assertDoesNotThrow(() -> Declared.publicMethod(hidden, "size"));
        assertTrue(Declared.publicMethods(hidden).length > 0);
    }

    /**
     * No method, field or constructor of an object's own class is looked up past {@link Declared} in the layer's code: it would be refused for a class
     * that is not public. The files named here ask game or library classes, only whether something is declared, or belong to the layer's own checks.
     */
    @Test
    void theClassOfAnObjectIsAskedThroughDeclared() throws IOException {
        Pattern raw = Pattern.compile("\\.getClass\\(\\)\\s*\\.get(Method|Field|Constructor)s?\\(");
        Pattern right = Pattern.compile("(SelfTest|Audit|AuditB173|Fixture|ScreenshotTest|RefDriver|UnitWorlds|DebugCompat|SodiumSecondView|IsbrhBlockModel"
                + "|ModLoaderMp|OwnSpriteUploads|RolledChestEntry1710)[^/]*\\.java$");
        var found = new TreeSet<String>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
                String name = file.toString().replace('\\', '/');
                if (right.matcher(name).find()) continue;
                for (String line : Files.readAllLines(file)) {
                    String code = line.strip();
                    if (!code.startsWith("*") && !code.startsWith("//") && raw.matcher(code).find()) found.add(name + ": " + code);
                }
            }
        }
        assertEquals(new TreeSet<String>(), found);
    }

    private static <T extends AccessibleObject & Member> T named(T[] members, String name) {
        for (T member : members) if (member.getName().equals(name)) return member;
        throw new AssertionError(name);
    }
}
