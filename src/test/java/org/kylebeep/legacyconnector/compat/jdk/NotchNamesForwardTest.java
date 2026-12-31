package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * A 1.6.4 mod reflects into a game class by its own version's names (Smart Moving 14.6: {@code NetServerHandler.ticksForFloatKick}, obfuscated
 * {@code "f"}). 1.7.10 renamed the class to NetHandlerPlayServer and gave every field a new SRG id, so neither the SRG nor the notch table finds it:
 * the lookup goes through the same forward tables the loader renames the mod's bytecode with.
 */
class NotchNamesForwardTest {
    private static final Class<?> HANDLER = legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer.class;

    @Test
    void aPre17ModFindsARenamedClassesFieldsByItsOwnNames() throws Exception {
        withA164Mod(() -> {
            assertEquals("floatingTickCount", NotchNames.forwardField(HANDLER, "ticksForFloatKick"), "1.6.4 MCP name");
            assertEquals("floatingTickCount", NotchNames.forwardField(HANDLER, "f"), "1.6.4 notch name");
            assertEquals("floatingTickCount", NotchNames.forwardField(HANDLER, "field_72572_g"), "1.6.4 SRG id");
            assertEquals("serverController", NotchNames.forwardField(HANDLER, "mcServer"));
            assertEquals("floatingTickCount", ReflectionCompat.getDeclaredField(HANDLER, "ticksForFloatKick").getName());
            // a class 1.7.10 kept, a field the hand table renames
            assertEquals("chunkPosX", ReflectionCompat.getDeclaredField(legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition.class, "x").getName());
            assertEquals("field_149877_a", ReflectionCompat.getDeclaredField(legacyconnector.v1_7_10.net.minecraft.block.BlockStem.class, "fruitType").getName());
            assertNull(NotchNames.forwardField(HANDLER, "noSuchFieldAnywhere"));
        });
    }

    @Test
    void aPre17ModFindsARenamedClassesMethodsByItsOwnNames() throws Exception {
        Class<?> attribute = legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.IAttributeInstance.class;
        withA164Mod(() -> {
            // 1.6.4 AttributeInstance.setAttribute(D) is 1.7.10 IAttributeInstance.setBaseValue(D): class and method renamed together
            assertTrue(NotchNames.forwardMethods(attribute, "setAttribute").contains("setBaseValue"));
            assertEquals("setBaseValue", ReflectionCompat.getMethod(attribute, "setAttribute", double.class).getName());
            // a class 1.7.10 kept, a method the hand table renames
            assertEquals("removeTileEntity", ReflectionCompat.getMethod(legacyconnector.v1_7_10.net.minecraft.world.World.class,
                    "removeBlockTileEntity", int.class, int.class, int.class).getName());
            assertTrue(NotchNames.forwardMethods(attribute, "noSuchMethodAnywhere").isEmpty());
        });
    }

    /** NEI 1.6's {@code API.hideItem(int)} (static) and 1.6.4's {@code World.toggleRain()}: only the version's facades have them. */
    @Test
    void aPre17ModFindsMethodsOnlyTheFacadesHave() throws Exception {
        Class<?> api = legacyconnector.v1_7_10.codechicken.nei.api.API.class;
        Class<?> world = legacyconnector.v1_7_10.net.minecraft.world.World.class;
        withA164Mod(() -> {
            assertEquals(1, ReflectionCompat.getMethod(api, "hideItem", int.class).getParameterCount());
            var toggle = ReflectionCompat.getMethod(world, "toggleRain");
            assertEquals(List.of(world), List.of(toggle.getParameterTypes()));
            var id = ReflectionCompat.getMethod(world, "getBlockId", int.class, int.class, int.class);
            assertEquals(int.class, id.getReturnType(), "declared by the facade of an interface of World");
            org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class, () -> ReflectionCompat.invoke(id, null, 1, 2, 3));
            org.junit.jupiter.api.Assertions.assertThrows(NoSuchMethodException.class, () -> ReflectionCompat.getMethod(world, "getBlockId", String.class));
        });
        withMods(List.of(), () -> org.junit.jupiter.api.Assertions.assertThrows(NoSuchMethodException.class, () -> ReflectionCompat.getMethod(world, "toggleRain")));
    }

    /** Block.bedrock and Block.dragonEgg moved to Blocks in 1.7: mods replaced them by name (Thaumic Tinkerer) or by going through Block's fields (Dragon Mounts). */
    @Test
    void aPre17ModReplacesABlockConstant() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        Class<?> block = legacyconnector.v1_7_10.net.minecraft.block.Block.class;
        Object egg = legacyconnector.v1_7_10.net.minecraft.init.Blocks.dragon_egg, bedrock = legacyconnector.v1_7_10.net.minecraft.init.Blocks.bedrock;
        var mine = new legacyconnector.v1_7_10.net.minecraft.block.Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock) {};
        org.junit.jupiter.api.Assertions.assertNotNull(egg);
        withA164Mod(() -> {
            for (String name : new String[] {"bedrock", "field_71986_z"}) assertEquals(bedrock, ReflectionCompat.get(ReflectionCompat.getDeclaredField(block, name), null), name);
            int replaced = 0;
            for (Field f : LegacyFieldOrder.declaredFieldsAs(block, "1.4.7")) {
                int modifiers = ReflectionCompat.getModifiers(f);
                ReflectionCompat.setAccessible(f, true);
                if (!java.lang.reflect.Modifier.isStatic(modifiers)) continue;
                if (ReflectionCompat.get(f, null) != egg) continue;
                ReflectionCompat.set(f, null, mine);
                replaced++;
            }
            assertEquals(1, replaced);
            assertEquals(mine, legacyconnector.v1_6_4.facade.net.minecraft.block.Block.mcc$get$dragonEgg());
            legacyconnector.v1_6_4.facade.net.minecraft.block.Block.mcc$set$dragonEgg((legacyconnector.v1_7_10.net.minecraft.block.Block) egg);
        });
        withMods(List.of(), () -> org.junit.jupiter.api.Assertions.assertThrows(NoSuchFieldException.class, () -> ReflectionCompat.getDeclaredField(block, "bedrock")));
    }

    @Test
    void withoutAPre17ModNothingIsTranslated() throws Exception {
        withMods(List.of(), () -> assertNull(NotchNames.forwardField(HANDLER, "ticksForFloatKick")));
    }

    private interface Body {
        void run() throws Exception;
    }

    private static void withA164Mod(Body body) throws Exception {
        var meta = new JsonObject();
        meta.addProperty("modernId", "example164");
        meta.addProperty("name", "Example");
        meta.addProperty("version", "1.0");
        withMods(List.of(new LegacyModRecord("1.6.4", "Example", "example.Main", null, null, meta)), body);
    }

    @SuppressWarnings("unchecked")
    private static void withMods(List<LegacyModRecord> mods, Body body) throws Exception {
        var all = (List<LegacyModRecord>) field(LegacyMods.class, "MODS").get(null);
        var byId = (Map<String, LegacyModRecord>) field(LegacyMods.class, "BY_LEGACY_ID").get(null);
        var previous = new ArrayList<>(all);
        var ids = new HashMap<>(byId);
        Field active = field(NotchNames.class, "active");
        try {
            all.clear();
            byId.clear();
            all.addAll(mods); // NotchNames asks LegacyMods.all() for the versions present
            active.set(null, null);
            body.run();
        } finally {
            all.clear();
            all.addAll(previous);
            byId.clear();
            byId.putAll(ids);
            active.set(null, null);
        }
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
