package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Forge 1.12.2 read a language file with the line {@code #PARSE_ESCAPES} as Java properties ({@code FMLCommonHandler.loadLanguage}), any other line by line at "=". */
class EscapedLangTest {
    private static Map<String, String> read(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        LegacyResourceConverter.parseLang(text, out);
        return out;
    }

    @Test
    void aMarkedFileIsReadAsProperties() {
        assertEquals(Map.of("tile.lamp.name", "Lamp", "tile.a:b.name", "Two\nlines", "item.long.name", "One long name", "item.count", "%s left", "item.umlaut", "\u00e4",
                "late.name", "Late"),
                read("# PARSE_ESCAPES \r\n! a note\ntile.lamp.name: Lamp\ntile.a\\:b.name=Two\\nlines\nitem.long.name=One \\\n    long name\nitem.count=%d left\n"
                        + "item.umlaut=\\u00e4\nlate.name = Late\n"));
        assertEquals(Map.of("before.name", "a:b"), read("before.name=a\\:b\n#PARSE_ESCAPES\n"), "the mark counts for the whole file");
    }

    @Test
    void anyOtherFileIsNot() {
        assertEquals(Map.of("a.b", "C:\\new"), read("a.b=C:\\new\nc.d: no\n"));
    }

    @Test
    void aBrokenEscapeLosesNoOtherName() {
        assertEquals(Map.of("a.b", "One", "c.d", "x\\u12"), read("#PARSE_ESCAPES\na.b=One\nc.d=x\\u12\n"));
    }
}
