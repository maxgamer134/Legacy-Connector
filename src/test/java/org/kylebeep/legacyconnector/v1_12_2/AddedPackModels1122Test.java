package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** The game lists its models; one that only a pack made in code has is known by its name alone, so the generated pack has it. */
class AddedPackModels1122Test {
    private static final JsonObject MODEL = JsonParser.parseString("{\"parent\": \"block/cube_all\", \"textures\": {\"all\": \"Made1122:items/Lamp\"}}").getAsJsonObject();

    @Test
    void theGeneratedPackHasTheModel() {
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        var read = Assets1122.addedModel("made1122", "block/lamp", MODEL.deepCopy(), out);
        assertEquals("made1122:items/lamp", read.getAsJsonObject("textures").get("all").getAsString());
        assertEquals(read, JsonParser.parseString(new String(out.get("assets/made1122/models/block/lamp.json").get(), StandardCharsets.UTF_8)));
    }

    /** An item whose model only such a pack has is no item drawn by code: the model is found when the pack's namespace is asked. */
    @Test
    void anItemsModelIsLookedForInThePack() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        String text = MODEL.toString();
        var pack = (legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack.class}, (proxy, method, args) -> {
                    boolean asked = args != null && args.length > 0 && args[0].toString().equals("packmade1122:models/item/gem.json");
                    return switch (method.getName()) {
                        case "resourceExists" -> asked;
                        case "getInputStream" -> {
                            if (!asked) throw new java.io.FileNotFoundException(String.valueOf(args[0]));
                            yield new java.io.ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
                        }
                        case "getResourceDomains" -> java.util.Set.of("packmade1122");
                        case "getPackName", "toString" -> "made in code";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> null;
                    };
                });
        var packs = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().mcc$defaultResourcePacks();
        packs.add(pack);
        try {
            Map<String, Supplier<byte[]>> out = new TreeMap<>();
            org.junit.jupiter.api.Assertions.assertFalse(Assets1122.inAddedPack("packmade1122:item/gem", java.util.Set.of(), out), "no pack has the namespace");
            org.junit.jupiter.api.Assertions.assertFalse(Assets1122.inAddedPack("packmade1122:item/none", java.util.Set.of("packmade1122"), out));
            org.junit.jupiter.api.Assertions.assertTrue(out.isEmpty());
            org.junit.jupiter.api.Assertions.assertTrue(Assets1122.inAddedPack("packmade1122:item/gem", java.util.Set.of("packmade1122"), out));
            org.junit.jupiter.api.Assertions.assertTrue(out.containsKey("assets/packmade1122/models/item/gem.json"));
        } finally {
            packs.remove(pack);
        }
    }

    @Test
    void aModelItHasAlreadyStays() {
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        Supplier<byte[]> there = () -> new byte[0];
        out.put("assets/made1122/models/block/lamp.json", there);
        var json = MODEL.deepCopy();
        assertSame(json, Assets1122.addedModel("made1122", "block/lamp", json, out));
        assertSame(there, out.get("assets/made1122/models/block/lamp.json"));
    }
}
