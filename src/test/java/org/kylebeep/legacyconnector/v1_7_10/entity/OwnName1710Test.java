package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod whose entity reads and writes its name itself finds the bare text in the world's data, and the game can read what the mod wrote. */
class OwnName1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Pet extends Entity {
        String name = "";

        public Pet(legacyconnector.v1_7_10.net.minecraft.world.World world) {
            super(world);
        }

        @Override
        public void entityInit() {}

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {
            name = tag.getString("CustomName");
        }

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {
            if (name != null) tag.setString("CustomName", name);
        }
    }

    private static CompoundTag saved(Component name) {
        var tag = new CompoundTag();
        tag.putString("CustomName", Component.Serializer.toJson(name, RegistryAccess.EMPTY));
        return tag;
    }

    private static Component name(CompoundTag tag) {
        return Component.Serializer.fromJson(tag.getString("CustomName"), RegistryAccess.EMPTY);
    }

    @Test
    void theModReadsTheBareText() throws Exception {
        var pet = HostedMob1710.of(Pet.class);
        var tag = saved(Component.literal("Nibbles"));
        pet.mcc$readEntityFromNBT(new NBTTagCompound(tag));
        assertEquals("Nibbles", pet.name);
        assertEquals("\"Nibbles\"", tag.getString("CustomName"), "the saved tag is left alone");
        pet.mcc$readEntityFromNBT(new NBTTagCompound(saved(Component.literal("Red").withStyle(ChatFormatting.RED))));
        assertEquals("\u00a7cRed", pet.name, "the colour as its game wrote one");
        pet.mcc$readEntityFromNBT(new NBTTagCompound(saved(Component.literal("[Guard]"))));
        assertEquals("[Guard]", pet.name);
        pet.mcc$readEntityFromNBT(new NBTTagCompound(new CompoundTag()));
        assertEquals("", pet.name);
    }

    @Test
    void theGameReadsWhatTheModWrote() throws Exception {
        var pet = HostedMob1710.of(Pet.class);
        for (String name : new String[] {"Nibbles", "Big Nibbles", "[Guard]", "{a}", "\"quoted\"", "7"}) {
            pet.name = name;
            var tag = new CompoundTag();
            pet.mcc$writeEntityToNBT(new NBTTagCompound(tag));
            assertEquals(Component.literal(name), name(tag), name);
            pet.name = null;
            pet.mcc$readEntityFromNBT(new NBTTagCompound(tag));
            assertEquals(name, pet.name);
        }
        pet.name = "";
        var none = new CompoundTag();
        pet.mcc$writeEntityToNBT(new NBTTagCompound(none));
        assertFalse(none.contains("CustomName"));
    }

    @Test
    void theColourStaysWhereTheModLeavesIt() throws Exception {
        var red = Component.literal("Red").withStyle(ChatFormatting.RED);
        var pet = HostedMob1710.of(Pet.class);
        var tag = saved(red);
        pet.mcc$readEntityFromNBT(new NBTTagCompound(tag));
        pet.mcc$writeEntityToNBT(new NBTTagCompound(tag));
        assertEquals(red, name(tag));
        pet.name = null;
        pet.mcc$writeEntityToNBT(new NBTTagCompound(tag));
        assertEquals(red, name(tag), "a mod that does not write it");
        pet.name = "Red";
        pet.mcc$writeEntityToNBT(new NBTTagCompound(tag));
        assertEquals(Component.literal("Red"), name(tag), "a mod that writes it without its colour");
        pet.name = "Blue";
        pet.mcc$writeEntityToNBT(new NBTTagCompound(tag));
        assertEquals(Component.literal("Blue"), name(tag));
    }
}
