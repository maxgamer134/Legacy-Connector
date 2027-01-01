package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.server.packs.resources.IoSupplier;
import org.junit.jupiter.api.Test;

/** The .lang files of packs that old mods add while the game runs are the game's language files. */
class AddedLanguageTest {
    private static IoSupplier<InputStream> file(String text) {
        return () -> new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private static JsonObject read(IoSupplier<InputStream> file) throws Exception {
        try (var in = file.get()) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void everyPackAddsItsWords() throws Exception {
        var all = read(AddedLanguage.of(List.of(file("{\"tile.lamp.name\": \"json\", \"only.json\": \"kept\"}")), List.of(
                file("# a remark\r\ntile.lamp.name=Lamp\r\n\r\nlamp.sum=a = b\nlamp.power=%d of %2$d, %.2f"), file("tile.lamp.name=Newer lamp\nno word"))));
        assertEquals("Newer lamp", all.get("tile.lamp.name").getAsString());
        assertEquals("kept", all.get("only.json").getAsString());
        assertEquals("a = b", all.get("lamp.sum").getAsString());
        assertEquals("%s of %2$s, %s", all.get("lamp.power").getAsString());
        assertEquals(4, all.size());
    }

    @Test
    void aFileWithEscapesIsReadAsProperties() throws Exception {
        assertEquals("one\ntwo", read(AddedLanguage.of(List.of(), List.of(file("#PARSE_ESCAPES\nlamp\\:text=one\\ntwo")))).get("lamp:text").getAsString());
    }

    @Test
    void onlyLanguageFiles() {
        assertEquals("lang/en_us.lang", AddedLanguage.oldName("lang/en_us.json"));
        assertNull(AddedLanguage.oldName("models/item/lamp.json"));
        assertNull(AddedLanguage.of(List.of(), List.of()));
    }

    /** 1.7.10 named its languages en_US, and every pack added its words, the newer over the older. */
    @Test
    void thePacksOf1710() throws Exception {
        var method = Class.forName("org.kylebeep.legacyconnector.v1_7_10.LegacyModPacks").getDeclaredMethod("words", List.class, net.minecraft.resources.ResourceLocation.class);
        method.setAccessible(true);
        var packs = List.of(pack("lamp.a=old\nlamp.b=stays"), pack("lamp.a=new"));
        @SuppressWarnings("unchecked")
        var words = (IoSupplier<InputStream>) method.invoke(null, packs, net.minecraft.resources.ResourceLocation.parse("lamps:lang/en_us.json"));
        assertEquals("{\"lamp.a\":\"new\",\"lamp.b\":\"stays\"}", read(words).toString());
        assertNull(method.invoke(null, packs, net.minecraft.resources.ResourceLocation.parse("lamps:lang/de_de.json")));
        assertNull(method.invoke(null, packs, net.minecraft.resources.ResourceLocation.parse("lamps:textures/lamp.png")));
    }

    private static legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack pack(String words) {
        return (legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack) java.lang.reflect.Proxy.newProxyInstance(AddedLanguageTest.class.getClassLoader(),
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack.class}, (p, m, a) -> switch (m.getName()) {
                    case "resourceExists" -> a[0].toString().equals("lamps:lang/en_US.lang");
                    case "getInputStream" -> new ByteArrayInputStream(words.getBytes(StandardCharsets.UTF_8));
                    case "equals" -> p == a[0];
                    case "hashCode" -> System.identityHashCode(p);
                    default -> null;
                });
    }
}
