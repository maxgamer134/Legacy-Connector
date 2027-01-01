package org.kylebeep.legacyconnector.compat.multipart;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class UnknownMaterialsTest {
    /** As the mod saves after the part was read: the name of material 0, then what the loader added. */
    private static String saved1122(String name, int material) {
        var in = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        in.setString("material", name);
        String kept = UnknownMaterials.read(in, material, this0());
        var out = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        out.setString("material", "minecraft:stone");
        UnknownMaterials.write(out, material, kept);
        return out.getString("material");
    }

    private static String saved1710(String name, int material) {
        var in = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        in.setString("material", name);
        String kept = UnknownMaterials.read(in, material, this0());
        var out = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        out.setString("material", "minecraft:stone");
        UnknownMaterials.write(out, material, kept);
        return out.getString("material");
    }

    private static Object this0() {
        return new UnknownMaterialsTest();
    }

    @Test
    void aNameNoModKnowsIsWrittenAgain() {
        assertEquals("gone:marble[kind=3]", saved1122("gone:marble[kind=3]", 0));
        assertEquals("gone:marble_3", saved1710("gone:marble_3", 0));
    }

    @Test
    void aKnownMaterialIsSavedAsTheModSavesIt() {
        assertEquals("minecraft:stone", saved1122("minecraft:stone", 0));
        assertEquals("minecraft:stone", saved1710("minecraft:stone", 0));
        assertNull(UnknownMaterials.read(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(), 0, this0()), "a tag without a name");
        // found under its number: nothing is asked and nothing is kept
        assertEquals("minecraft:stone", saved1122("gone:marble", 5));
    }
}
