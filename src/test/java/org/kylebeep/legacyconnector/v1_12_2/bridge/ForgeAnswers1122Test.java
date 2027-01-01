package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Small answers of the game's own 1.12.2 classes that ask another one of its methods. */
class ForgeAnswers1122Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    public static class ByState extends Block {
        public ByState() {
            super(Material.ROCK);
        }

        @Override
        public boolean hasTileEntity(IBlockState state) {
            return true;
        }
    }

    public static class HandsOn extends Block {
        public HandsOn() {
            super(Material.ROCK);
        }

        @Override
        public boolean hasTileEntity(IBlockState state) {
            return super.hasTileEntity(state);
        }
    }

    @Test
    void theFormWithoutAStateAsksForTheDefaultOne() {
        assertTrue(new ByState().hasTileEntity());
        assertFalse(new HandsOn().hasTileEntity());
        assertTrue(Blocks.CHEST.hasTileEntity());
        assertFalse(Blocks.STONE.hasTileEntity());
    }

    /** A profile without an id carries one of zeros today, where it had none. */
    @Test
    void anOwnerWithoutAnIdIsWrittenWithoutOne() {
        var named = NBTUtil.writeGameProfile(new NBTTagCompound(), new GameProfile(new UUID(0, 0), "Ann"));
        assertEquals("Ann", named.getString("Name"));
        assertFalse(named.hasKey("Id"));
        assertEquals(new UUID(5, 6).toString(), NBTUtil.writeGameProfile(new NBTTagCompound(), new GameProfile(new UUID(5, 6), "Ann")).getString("Id"));
    }

}
