package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.MinedOnClient;
import org.kylebeep.legacyconnector.core.RayPassed;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import testmod1710.Asked1710;

/** What the mixins ask for the game's code: rays and broken blocks of 1.7.10 mods. */
class AskedByTheGame1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);

    private static RegistryAsItWas blocks;

    @AfterAll
    static void close() throws Exception {
        if (blocks != null) blocks.restore();
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
    }

    @Test
    void aRayAsksTheBlock() {
        var ghost = LegacyBlockAdapter.create(new Asked1710.Ghost()).block().defaultBlockState();
        assertTrue(RayPassed.passed(ghost, false));
        assertFalse(RayPassed.passed(ghost, true));
        assertFalse(RayPassed.passed(LegacyBlockAdapter.create(new Asked1710.Plain()).block().defaultBlockState(), false));
    }

    /** BlockDynamicLiquid.func_149807_p named the portals' material, which does not block movement. */
    @Test
    void waterStopsAtAPortalOfAMod() {
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(LegacyBlockAdapter.create(new Asked1710.Portal()).block().defaultBlockState()));
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.refuses(LegacyBlockAdapter.create(new Asked1710.Plain()).block().defaultBlockState()));
    }

    @Test
    void theClientTellsTheItemAfterTheBlockWent() throws Exception {
        var registry = RegistryAsItWas.open(BuiltInRegistries.ITEM);
        var breaker = new Asked1710.Breaker();
        LegacyItemAdapter host;
        try {
            host = new LegacyItemAdapter(breaker, 0, new net.minecraft.world.item.Item.Properties());
            breaker.mcc$variants.put(0, host);
        } finally {
            registry.restore();
        }
        var stone = Blocks.STONE.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, stone)).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Holder.direct(host), 1));
        MinedOnClient.tell(MinedOnClient.When.BEFORE_REMOVAL, player, false, level, AT, stone);
        MinedOnClient.tell(MinedOnClient.When.AFTER_REMOVAL, player, true, level, AT, stone);
        assertEquals(List.of(), breaker.asked);
        MinedOnClient.tell(MinedOnClient.When.AFTER_REMOVAL, player, false, level, AT, stone);
        assertEquals(List.of("destroyed"), breaker.asked);
        assertTrue(player.getMainHandItem().isEmpty(), "used up");
    }
}
