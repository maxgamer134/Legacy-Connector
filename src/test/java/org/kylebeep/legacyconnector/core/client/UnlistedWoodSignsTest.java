package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.blockentity.HangingSignRenderer;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import net.minecraft.client.resources.model.Material;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.WoodType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Blocks1192;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** {@link UnlistedWoodSigns}: what a sign of a wood type that was only made, never registered, is drawn with. */
class UnlistedWoodSignsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** {@code WoodType.create} of 1.16.5 only makes the type; the mod that registers none is the case at hand. */
    @Test
    void makingAWoodTypeDoesNotRegisterIt() {
        WoodType made = Blocks1192.createWoodType("unlisted:driftwood");
        assertFalse(WoodType.values().anyMatch(made::equals));
    }

    @Test
    void theModelsHaveTheStandardSignsParts() {
        assertNotNull(new SignRenderer.SignModel(UnlistedWoodSigns.sign()).stick);
        HangingSignRenderer.HangingSignModel hanging = new HangingSignRenderer.HangingSignModel(UnlistedWoodSigns.hangingSign());
        assertNotNull(hanging.plank);
        assertNotNull(hanging.normalChains);
    }

    @Test
    void theTextureIsMadeOnceAndAKnownOneStays() {
        WoodType made = Blocks1192.createWoodType("unlisted:driftwood");
        ResourceLocation sheet = ResourceLocation.withDefaultNamespace("textures/atlas/signs.png");
        Map<WoodType, Material> known = new HashMap<>();
        Material first = UnlistedWoodSigns.material(null, known, made, w -> new Material(sheet, ResourceLocation.parse(w.name()).withPrefix("entity/signs/")));
        assertEquals("unlisted:entity/signs/driftwood", first.texture().toString());
        assertSame(first, known.get(made));
        Material own = new Material(sheet, ResourceLocation.parse("unlisted:own"));
        assertSame(own, UnlistedWoodSigns.material(own, known, made, w -> first));
        assertNull(UnlistedWoodSigns.material(null, known, null, w -> first));
    }

    /** The places the mixins change: one model lookup in each renderer's {@code render}, one layer in the edit screen's model. */
    @Test
    void theGameStillLooksTheModelUpWhereTheMixinsChangeIt() throws IOException {
        assertEquals(1, calls("net/minecraft/client/renderer/blockentity/SignRenderer", "render", "java/util/Map", "get"));
        assertEquals(1, calls("net/minecraft/client/renderer/blockentity/HangingSignRenderer", "render", "java/util/Map", "get"));
        assertEquals(1, calls("net/minecraft/client/renderer/blockentity/SignRenderer", "createSignModel", "net/minecraft/client/model/geom/EntityModelSet", "bakeLayer"));
    }

    private static int calls(String owner, String method, String target, String name) throws IOException {
        ClassNode node = new ClassNode();
        try (InputStream in = UnlistedWoodSignsTest.class.getClassLoader().getResourceAsStream(owner + ".class")) {
            assertTrue(in != null, owner);
            new ClassReader(in).accept(node, 0);
        }
        int n = 0;
        // the bridge method of the same name only casts and calls the real one
        for (var m : node.methods) if (m.name.equals(method)) for (var insn : m.instructions) if (insn instanceof MethodInsnNode call && call.owner.equals(target) && call.name.equals(name)) n++;
        return n;
    }
}
