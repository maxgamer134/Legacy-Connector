package org.kylebeep.legacyconnector.v1_12_2.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What an old mod's item finds where its player looks: within Forge's 5 blocks in every game mode, or the reach a mod gave. */
class ItemTrace1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private BlocksLevel level;
    private EntityPlayer player;

    /** A player who looks along z with a wall whose face is {@code z - 0.3} blocks before his eyes. */
    private void wallAt(int z, GameType mode) throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of(new BlockPos(0, 65, z), Blocks.STONE.defaultBlockState())).withWorldData();
        var modern = AServerPlayer.of(level, mode);
        Allocated.set(modern, LivingEntity.class, "attributes", new AttributeMap(Player.createAttributes().build()));
        // the half block the game gives a creative player
        if (mode == GameType.CREATIVE) modern.getAttribute(Attributes.BLOCK_INTERACTION_RANGE).addTransientModifier(
                new AttributeModifier(ResourceLocation.withDefaultNamespace("creative_mode_block_range"), 0.5, AttributeModifier.Operation.ADD_VALUE));
        modern.setPos(0.5, 64.0, 0.3);
        modern.setXRot(0.0F);
        modern.setYRot(0.0F);
        modern.setYHeadRot(0.0F);
        player = (EntityPlayer) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(modern);
    }

    private Integer found() {
        var hit = new Item().rayTrace(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level), player, false);
        return hit == null ? null : hit.getBlockPos().getZ();
    }

    @Test
    void fiveBlocksInEveryGameMode() throws ReflectiveOperationException {
        for (var mode : new GameType[] {GameType.SURVIVAL, GameType.CREATIVE}) {
            wallAt(4, mode);
            assertEquals(4, found(), mode + ", 3.7 blocks away");
            wallAt(5, mode);
            assertEquals(5, found(), mode + ", 4.7 blocks away");
            wallAt(6, mode);
            assertNull(found(), mode + ", 5.7 blocks away");
        }
    }

    @Test
    void asFarAsAModSaid() throws ReflectiveOperationException {
        wallAt(8, GameType.SURVIVAL);
        assertNull(found(), "7.7 blocks away");
        player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).setBaseValue(8.0);
        assertEquals(8, found());
        wallAt(9, GameType.SURVIVAL);
        player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).setBaseValue(8.0);
        assertNull(found(), "8.7 blocks away");
    }
}
