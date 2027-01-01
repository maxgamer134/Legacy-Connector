package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityMoveHelper;
import org.junit.jupiter.api.Test;

@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
/** EntityLiving.lastDamage was an int up to 1.5.2 (1.2.5: acq.cc), a float from 1.6: SDK's Mods casts the value it reads by name to Integer. */
class OldFieldTypesTest {
    @org.junit.jupiter.api.BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    static class Own {
        float lastDamage;
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        return owner.getDeclaredField(name);
    }

    @Test
    void anOldModReadsTheTypeOfItsOwnGame() throws Exception {
        Field damage = field(EntityLivingBase.class, "lastDamage"), speed = field(EntityMoveHelper.class, "speed");
        for (String version : new String[] {"1.4.7", "1.5.2"}) {
            assertEquals(Integer.valueOf(3), OldFieldTypes.asRead(damage, 3.5F, version));
            assertEquals(Float.valueOf(0.25F), OldFieldTypes.asRead(speed, 0.25D, version));
        }
    }

    /** A key that names no field of the shim, or one of another type, would never be asked for. */
    @Test
    void everyKeyNamesAFieldOfTheWiderType() throws Exception {
        for (String key : OldFieldTypes.INTS) assertSame(float.class, shimField(key).getType(), key);
        for (String key : OldFieldTypes.FLOATS) assertSame(double.class, shimField(key).getType(), key);
    }

    private static Field shimField(String key) throws Exception {
        String owner = key.substring(0, key.indexOf('.')), name = key.substring(key.indexOf('.') + 1);
        for (String place : new String[] {"entity.", "entity.ai.", "item.", "item.Item$", "pathfinding."}) {
            try {
                return Class.forName("legacyconnector.v1_7_10.net.minecraft." + place + owner, false, OldFieldTypes.class.getClassLoader()).getDeclaredField(name);
            } catch (ClassNotFoundException elsewhere) {
                // the next package
            }
        }
        throw new AssertionError("no class of the shim: " + key);
    }

    @Test
    void laterModsAndOtherFieldsKeepTheValue() throws Exception {
        Field damage = field(EntityLivingBase.class, "lastDamage");
        for (String version : new String[] {"1.6.4", "1.7.10", null}) assertEquals(3.5F, OldFieldTypes.asRead(damage, 3.5F, version));
        assertEquals(3.5F, OldFieldTypes.asRead(damage, 3.5F), "no mod on the stack");
        assertEquals(3.5F, OldFieldTypes.asRead(field(Own.class, "lastDamage"), 3.5F, "1.4.7"), "a mod's own field");
        assertEquals(3.5F, OldFieldTypes.asRead(field(EntityLivingBase.class, "limbSwing"), 3.5F, "1.4.7"));
    }

    /** IC2 looks for the field of SoundManager whose type is exactly the sound library's class, and reads it without an object. */
    @Test
    void theTypeAndTheHolderOfTheOldGame() throws Exception {
        Class<?> manager = legacyconnector.v1_7_10.net.minecraft.client.audio.SoundManager.class;
        Field system = field(manager, "sndSystem");
        for (String version : new String[] {"1.4.7", "1.5.2"}) {
            assertSame(legacyconnector.v1_7_10.paulscode.sound.SoundSystem.class, OldFieldTypes.typeAs(system, system.getType(), version));
        }
        assertSame(system.getType(), OldFieldTypes.typeAs(system, system.getType(), "1.7.10"));
        assertSame(int.class, OldFieldTypes.typeAs(field(EntityLivingBase.class, "lastDamage"), float.class, "1.4.7"));
        assertSame(float.class, OldFieldTypes.typeAs(field(EntityLivingBase.class, "lastDamage"), float.class, "1.6.4"));
        assertTrue(LegacyFieldOrder.wasStatic(manager, "sndSystem", "1.2.5"));
        assertTrue(LegacyFieldOrder.wasStatic(manager, "loaded", "1.4.7"));
        assertTrue(LegacyFieldOrder.wasStatic(manager, "loaded", "1.3.2"));
        assertFalse(LegacyFieldOrder.wasStatic(manager, "options", "1.4.7"));
        assertSame(system.getType(), ReflectionCompat.getType(system), "no mod on the stack");
    }

    /** BiomeGenBase.topBlock was the block's number up to 1.6.4: a mod puts back what it read. */
    @Test
    void aValueOfTheOldTypeIsTaken() throws Exception {
        var biome = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        Field top = field(legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.class, "topBlock");
        var before = biome.topBlock;
        try {
            ReflectionCompat.set(top, biome, (byte) 12);
            assertSame(legacyconnector.v1_7_10.net.minecraft.init.Blocks.sand, biome.topBlock);
            ReflectionCompat.set(top, biome, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone);
            assertSame(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, biome.topBlock);
        } finally {
            biome.topBlock = before;
        }
        assertNull(OldFieldTypes.writtenAs(field(Own.class, "lastDamage"), 3));
    }

    /** What was static in 1.2.5 is written without an object. */
    @Test
    void aWriteFindsTheFieldThatWasStatic() throws Exception {
        Field lit = field(legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.class, "isLit");
        assertTrue(java.lang.reflect.Modifier.isStatic(lit.getModifiers()));
        ReflectionCompat.setBoolean(lit, null, true);
        assertTrue(ReflectionCompat.getBoolean(lit, null));
        ReflectionCompat.setBoolean(lit, null, false);
        assertFalse(ReflectionCompat.getBoolean(lit, null));
    }

    /** WorldInfo.theGameType: NEI 1.0.5 writes the mode's number into it. */
    @Test
    void theGameModeIsWrittenByNumber() throws Exception {
        var info = new legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound());
        Field mode = ReflectionCompat.getDeclaredField(info.getClass(), "theGameType");
        assertEquals("theGameType", ReflectionCompat.getName(mode));
        ReflectionCompat.setInt(mode, info, 1);
        assertSame(legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.CREATIVE, info.getGameType());
        assertSame(info.getGameType(), ReflectionCompat.get(mode, info));
    }

    /** A field Forge added was never obfuscated: 1.2.5's table has it under its own name, so the place holds the shim's field. */
    @Test
    void forgesFieldsKeepTheirNames() {
        Field[] fields = LegacyFieldOrder.declaredFieldsAs(legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes.class, "1.2.5");
        assertEquals("metaSmeltingList", fields[2].getName());
    }
}
