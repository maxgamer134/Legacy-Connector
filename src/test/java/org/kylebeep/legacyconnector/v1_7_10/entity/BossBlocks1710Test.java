package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class BossBlocks1710Test {
    public static class Dragon extends EntityDragon {
        public Dragon(World world) { super(world); }
    }

    public static class Wither extends EntityWither {
        public Wither(World world) { super(world); }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** Block.canEntityDestroy asked for the class: a mod's own dragon and wither leave what the game's left. */
    @Test
    void bothBossesLeaveBedrock() throws ReflectiveOperationException {
        Entity dragon = HostedMob1710.of(Dragon.class), wither = HostedMob1710.of(Wither.class);
        for (Block block : new Block[] {Blocks.bedrock, Blocks.obsidian, Blocks.end_stone}) assertFalse(block.canEntityDestroy(null, 0, 0, 0, dragon), block.getUnlocalizedName());
        for (Block block : new Block[] {Blocks.stone, Blocks.iron_bars, Blocks.command_block, Blocks.end_portal}) assertTrue(block.canEntityDestroy(null, 0, 0, 0, dragon), block.getUnlocalizedName());
        for (Block block : new Block[] {Blocks.bedrock, Blocks.end_portal, Blocks.end_portal_frame, Blocks.command_block}) assertFalse(block.canEntityDestroy(null, 0, 0, 0, wither), block.getUnlocalizedName());
        for (Block block : new Block[] {Blocks.obsidian, Blocks.end_stone, Blocks.iron_bars}) assertTrue(block.canEntityDestroy(null, 0, 0, 0, wither), block.getUnlocalizedName());
    }
}
