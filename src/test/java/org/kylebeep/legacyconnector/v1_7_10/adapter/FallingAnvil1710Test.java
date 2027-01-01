package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockAnvil;
import legacyconnector.v1_7_10.net.minecraft.block.BlockFalling;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122;

/** 1.7.10's BlockAnvil: func_149829_a makes the falling block hurt what it meets, func_149828_a plays effect 1022 where it lands. */
class FallingAnvil1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    private static RegistryAsItWas blocks;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
    }

    @AfterAll
    static void close() throws Exception {
        if (blocks != null) blocks.restore();
    }

    static class Anvil extends BlockAnvil {}

    static class Gravel extends BlockFalling {
        Gravel() {
            super(Material.sand);
        }
    }

    private static boolean hurts(Block legacy) throws Exception {
        legacy.mcc$modern = LegacyBlockAdapter.create(legacy).block();
        var level = BlocksLevel.of(Map.of(AT, ((LegacyBlockAdapter) legacy.mcc$modern).defaultBlockState())).withWorldData().withServer().writable();
        legacy.updateTick(World.mcc$wrap(level), 3, 70, 5, new Random(0));
        assertEquals(1, level.added.size());
        return ModernAccess1122.fallingHurts(assertInstanceOf(FallingBlockEntity.class, level.added.get(0)));
    }

    @Test
    void aModsAnvilHurtsWhatItFallsOn() throws Exception {
        assertTrue(hurts(new Anvil()));
        assertFalse(hurts(new Gravel()));
    }

    /** Notes the effects it is told to play. */
    private static final class Listening extends World {
        final List<Integer> effects = new ArrayList<>();

        Listening(LevelAccessor level) {
            super(level);
        }

        @Override
        public void playAuxSFXAtEntity(EntityPlayer player, int type, int x, int y, int z, int data) {
            effects.add(type);
        }
    }

    @Test
    void itsLandingIsHeard() throws Exception {
        var world = new Listening(BlocksLevel.of(Map.of()).withWorldData().withServer());
        new Anvil().playSoundWhenFallen(world, 3, 70, 5, 0);
        assertEquals(List.of(1022), world.effects);
    }
}
