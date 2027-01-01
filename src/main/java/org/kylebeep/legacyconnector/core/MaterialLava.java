package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.Host1122;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost;

/**
 * "Is this lava?" as 1.7.10 and 1.12.2 answered it: by the block's material, whatever mod made it ({@code Entity.handleLavaMovement} / {@code isInLava},
 * {@code World.isMaterialInBB}). The answer goes into the game's own look for fluids ({@code EntityModsWater1710Mixin}): whoever is in it burns, falls half as
 * far, swims up and is found by those who ask {@code isInLava}. A living thing moves in it by the old motion ({@link MaterialWater1710#travel}). A block that
 * holds the game's own fluid, or one of a modern mod, is left to the game.
 */
public final class MaterialLava {
    private MaterialLava() {}

    /** Whether a mod has a block of the lava material at all; without one nothing is looked for. */
    private static volatile boolean any;

    public static void known() {
        any = true;
    }

    public static void register(IEventBus game) {
        game.addListener((EntityTickEvent.Post e) -> {
            if (any && e.getEntity() instanceof ItemEntity item) itemTick(item);
        });
    }

    /** A 1.7.10 or 1.12.2 mod's block of the lava material. */
    public static boolean isLava(BlockState state) {
        if (!any || !FluidProof.lava(state)) return false;
        var fluid = state.getFluidState();
        return fluid.isEmpty() || FluidBridge1122.isHostedType(fluid.getFluidType());
    }

    /** How deep the entity stands in a mod's lava, 0 when it is in none. The block counted, not its surface; its flow carried nobody. */
    public static double depth(Entity entity) {
        if (!any || MaterialWater1710.neverLooks(entity) || entity.touchingUnloadedChunk()) return 0.0D;
        AABB box = entity.getBoundingBox();
        double side = 0.10000000149011612D, ends = 0.4000000059604645D;
        int x1 = Mth.floor(box.minX + side), x2 = Mth.floor(box.maxX - side + 1.0D), y1 = Mth.floor(box.minY + ends), y2 = Mth.floor(box.maxY - ends + 1.0D);
        int z1 = Mth.floor(box.minZ + side), z2 = Mth.floor(box.maxZ - side + 1.0D);
        var at = new BlockPos.MutableBlockPos();
        for (int y = y2 - 1; y >= y1; y--) {
            for (int x = x1; x < x2; x++) {
                for (int z = z1; z < z2; z++) {
                    if (isLava(entity.level().getBlockState(at.set(x, y, z)))) return Math.max(y + 1.0D - box.minY, MaterialWater1710.INSET);
                }
            }
        }
        return 0.0D;
    }

    /**
     * {@code EntityItem.onUpdate}: a dropped item of the game is thrown up by the lava its position is in ({@link LavaHop}); a mod's own does it itself. The
     * position was the middle of its box in 1.7.10 (yOffset = height / 2) and is its feet since.
     */
    public static void itemTick(ItemEntity item) {
        if (item.isRemoved() || item instanceof LegacyHost || item instanceof Host1122) return;
        double middle = item.getBbHeight() / 2.0D;
        if (thrown(item, middle, true) || thrown(item, 0.0D, false)) LavaHop.hop(item);
    }

    private static boolean thrown(ItemEntity item, double up, boolean of1710) {
        if (!LavaHop.looks(item, up)) return false;
        var state = item.level().getBlockState(BlockPos.containing(item.getX(), item.getY() + up, item.getZ()));
        return state.getBlock() instanceof LegacyBlockAdapter == of1710 && isLava(state);
    }
}
