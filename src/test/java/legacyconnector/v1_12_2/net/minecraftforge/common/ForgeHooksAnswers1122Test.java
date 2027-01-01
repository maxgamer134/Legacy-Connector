package legacyconnector.v1_12_2.net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.MapWorld1122;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Three of Forge's hooks: eyes under a fluid, trampled farmland and a right click a handler takes over. */
public class ForgeHooksAnswers1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    private static final class Someone extends EntityPlayer {
        float eyes;
        boolean tramples;

        Someone() {
            super(null, null);
        }

        @Override public float getEyeHeight() {
            return eyes;
        }

        @Override public boolean canTrample(World world, Block block, BlockPos pos, float fallDistance) {
            return tramples;
        }
    }

    /** The liquid reaches up to 1 - (height percent - 1/9) of its block; other blocks count as full. */
    @Test
    void theEyesAreInsideBelowTheFluidsSurface() throws Exception {
        var pos = new BlockPos(0, 10, 0);
        var water = MapWorld1122.empty().put(pos, Blocks.WATER.getDefaultState().withProperty(BlockLiquid.LEVEL, 7));
        var player = new Someone();
        Allocated.set(player, Entity.class, "mcc$local_world", water);
        Entity.mcc$set$posY(player, 10.0D);

        player.eyes = 0.1F;
        assertTrue(ForgeHooks.isInsideOfMaterial(Material.WATER, player, pos));
        player.eyes = 0.5F;
        assertFalse(ForgeHooks.isInsideOfMaterial(Material.WATER, player, pos));

        Allocated.set(player, Entity.class, "mcc$local_world", MapWorld1122.empty().put(pos, Blocks.STONE.getDefaultState()));
        assertTrue(ForgeHooks.isInsideOfMaterial(Material.WATER, player, pos));
    }

    public static final class Keeper {
        boolean cancel;
        float fall;

        @SubscribeEvent
        public void on(BlockEvent.FarmlandTrampleEvent event) {
            fall = event.getFallDistance();
            if (cancel) event.setCanceled(true);
        }
    }

    /** Only an entity that can trample is asked about; a handler that cancels keeps the farmland. */
    @Test
    void farmlandIsTrampledUnlessAHandlerCancels() {
        var player = new Someone();
        var keeper = new Keeper();
        var state = Blocks.DIRT.getDefaultState();
        MinecraftForge.EVENT_BUS.register(keeper);
        try {
            assertFalse(ForgeHooks.onFarmlandTrample(null, BlockPos.ORIGIN, state, 1.5F, player));
            assertEquals(0.0F, keeper.fall, "not posted for an entity that cannot trample");
            player.tramples = true;
            assertTrue(ForgeHooks.onFarmlandTrample(null, BlockPos.ORIGIN, state, 1.5F, player));
            assertEquals(1.5F, keeper.fall);
            keeper.cancel = true;
            assertFalse(ForgeHooks.onFarmlandTrample(null, BlockPos.ORIGIN, state, 1.5F, player));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(keeper);
        }
    }

    public static final class Clicker {
        boolean cancel;

        @SubscribeEvent
        public void on(PlayerInteractEvent.RightClickItem event) {
            event.setCancellationResult(EnumActionResult.SUCCESS);
            if (cancel) event.setCanceled(true);
        }
    }

    /** The handler's result when it cancels the click; else null and the click goes on. */
    @Test
    void aCancelledRightClickAnswersTheHandlersResult() {
        var player = new Someone();
        var clicker = new Clicker();
        MinecraftForge.EVENT_BUS.register(clicker);
        try {
            assertNull(ForgeHooks.onItemRightClick(player, EnumHand.MAIN_HAND));
            clicker.cancel = true;
            assertEquals(EnumActionResult.SUCCESS, ForgeHooks.onItemRightClick(player, EnumHand.MAIN_HAND));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(clicker);
        }
    }
}
