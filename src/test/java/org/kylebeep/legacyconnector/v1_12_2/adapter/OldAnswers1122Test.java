package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.ItemTool;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.OldAnswers1122;

/** When a 1.12.2 block hears of a walker and of a player who breaks it, and a tool's own answer about what it takes. */
class OldAnswers1122Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindForgeCaps1122();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static OldAnswers1122.Listener listener(String name) {
        var legacy = new OldAnswers1122.Listener();
        legacy.setRegistryName(new ResourceLocation("oldanswers", name));
        legacy.mcc$modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        return legacy;
    }

    @Test
    void onlyAWalkerIsReported() throws Exception {
        var legacy = listener("floor");
        var state = ((net.minecraft.world.level.block.Block) legacy.mcc$modern).defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.getAbilities().flying = true;
        state.getBlock().stepOn(level, AT, state, player);
        assertEquals(List.of(), legacy.told, "canTriggerWalking() was no");
        player.getAbilities().flying = false;
        state.getBlock().stepOn(level, AT, state, player);
        assertEquals(List.of("walked"), legacy.told);
    }

    @Test
    void whatTheGameSaysNoForWalksOnNoBlock() throws Exception {
        assertEquals(false, org.kylebeep.legacyconnector.core.entity.Footsteps.walks(host(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySilverfish.class)));
        assertEquals(true, org.kylebeep.legacyconnector.core.entity.Footsteps.walks(host(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie.class)));
    }

    private static net.minecraft.world.entity.Entity host(Class<?> legacy) throws Exception {
        var host = Allocated.of(org.kylebeep.legacyconnector.v1_12_2.entity.MobHost1122.class);
        Allocated.set(host, org.kylebeep.legacyconnector.v1_12_2.entity.MobHost1122.class, "legacy", Allocated.of(legacy));
        return host;
    }

    @Test
    void theHarvestIsToldWithTheRemoval() throws Exception {
        var legacy = listener("crop");
        var state = ((net.minecraft.world.level.block.Block) legacy.mcc$modern).defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withWorldData().writable().withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        state.getBlock().playerWillDestroy(level, AT, state, player);
        assertEquals(List.of(), legacy.told, "the tool comes first (Item.onBlockDestroyed)");
        state.getBlock().onDestroyedByPlayer(state, level, AT, player, true, Fluids.EMPTY.defaultFluidState());
        assertEquals(List.of("harvested"), legacy.told);
    }

    @Test
    void aToolsOwnAnswerCounts() {
        var rock = new Block(Material.ROCK).getDefaultState();
        var cloth = new Block(Material.CLOTH).getDefaultState();
        var own = new OldAnswers1122.ClothPick();
        assertEquals(false, ItemTool.mcc$ownHarvest(own, ItemStack.EMPTY, rock));
        assertEquals(true, ItemTool.mcc$ownHarvest(own, ItemStack.EMPTY, cloth));
        assertNull(ItemTool.mcc$ownHarvest(new OldAnswers1122.Pick(), ItemStack.EMPTY, rock), "a tool that says nothing itself keeps the layer's answer");
    }
}
