package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.ByteBufUtils;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.ItemSword;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.core.pack.GeneratedTranslations;

/** Answers read from the bytecode of 1.7.10 and its Forge, for methods that did less or something else here. */
class OldBodies1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    /** A block that is air by its own word. */
    public static class Glow extends Block {
        public Glow(Material material) {
            super(material);
        }

        @Override
        public boolean isAir(IBlockAccess world, int x, int y, int z) {
            return y > 0;
        }
    }

    /** A block that says nothing. */
    public static class Plain extends Block {
        public Plain(Material material) {
            super(material);
        }
    }

    @Test
    void aBlockSaysItselfWhetherItIsAir() {
        assertTrue(OwnAir1710.says(new Glow(Material.circuits), null, 0, 5, 0));
        assertFalse(OwnAir1710.says(new Glow(Material.circuits), null, 0, 0, 0));
        assertTrue(OwnAir1710.says(new Plain(Material.air), null, 0, 5, 0));
        assertFalse(OwnAir1710.says(new Plain(Material.rock), null, 0, 5, 0));
    }

    @Test
    void aLargeTagIsSentCompressed() {
        var sent = new NBTTagCompound();
        sent.setByteArray("data", new byte[50000]);
        sent.setString("name", "kept");
        var buffer = Unpooled.buffer();
        ByteBufUtils.writeTag(buffer, sent);
        ByteBufUtils.writeTag(buffer, null);
        var got = ByteBufUtils.readTag(buffer);
        assertEquals(50000, got.getByteArray("data").length);
        assertEquals("kept", got.getString("name"));
        assertNull(ByteBufUtils.readTag(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void aMissingFieldIsTheErrorModsCatch() {
        assertThrows(ReflectionHelper.UnableToAccessFieldException.class, () -> ReflectionHelper.getPrivateValue(Random.class, new Random(), "noSuchField"));
        assertThrows(ReflectionHelper.UnableToAccessFieldException.class, () -> ReflectionHelper.setPrivateValue(Random.class, new Random(), 1, "noSuchField"));
    }

    @Test
    void onlyTheStackAModSetRepairsItsTools() {
        var material = legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addToolMaterial("OLDBODIES", 1, 100, 4.0F, 1.0F, 5);
        var set = new ItemStack(Items.dye, 1, 4);
        material.setRepairItem(set);
        assertEquals(4, material.getRepairItemStack().getItemDamage());
        assertThrows(RuntimeException.class, () -> material.setRepairItem(set));
        assertThrows(RuntimeException.class, () -> Item.ToolMaterial.IRON.setRepairItem(set));
        var sword = new ItemSword(material);
        assertTrue(sword.getIsRepairable(new ItemStack(sword), new ItemStack(Items.dye, 1, 4)));
        assertFalse(sword.getIsRepairable(new ItemStack(sword), new ItemStack(Items.dye, 1, 3)));
        assertEquals(32767, Item.ToolMaterial.IRON.getRepairItemStack().getItemDamage());
    }

    @Test
    void aTextIsFormattedWithoutValuesToo() {
        GeneratedTranslations.put("en_US", "oldbodies.full", "100%% full");
        GeneratedTranslations.put("en_US", "oldbodies.of", "%s of it");
        assertEquals("100% full", I18n.format("oldbodies.full"));
        assertEquals("all of it", I18n.format("oldbodies.of", "all"));
        assertEquals("Format error: %s of it", I18n.format("oldbodies.of"));
    }
}
