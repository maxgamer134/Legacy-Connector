package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.Host1122;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost;

/**
 * "Is this water?" for the entities of the game and all living things, as 1.7.10 answered it: by the block's material, whatever mod made it
 * ({@code Entity.handleWaterMovement}, {@code isInsideOfMaterial}). The answer goes into the game's own look for fluids, so whoever asks
 * {@code isInWater} or for the eyes gets it: swimming mobs, breath, fire, falls, splashes, mobs that water hurts. What moves the entity in it stays the old
 * motion ({@link #travel}, {@code LegacyBlockCore.thingInWater}). A mod's own thing that is not alive asks by itself ({@code ModWater1710}).
 */
public final class MaterialWater1710 {
    private MaterialWater1710() {}

    /** handleWaterMovement: the box without 0.4 at its bottom and top, and 0.001 all around. */
    public static final double INSET = 0.4000000059604645D + 0.001D;

    /** Whether a block of a mod is of the water material at all; without one nothing is looked for. */
    private static volatile boolean any;

    public static void hosts(Block block) {
        if (!any && block != null && block.getMaterial() == Material.water) any = true;
    }

    public static boolean any() {
        return any;
    }

    /** The mod's block of the water material in a state, or null. One that holds the game's water (a plant) is the game's to find. */
    private static Block water(BlockState state) {
        return state.getBlock() instanceof LegacyBlockAdapter a && a.legacy() instanceof Block block && block.getMaterial() == Material.water
                && state.getFluidState().isEmpty() ? block : null;
    }

    /** Whether a mob's path finds water in this block. */
    public static boolean isWater(BlockState state) {
        return any && water(state) != null;
    }

    /** How much of its block the water fills. */
    private static double filled(Block block, World world, BlockPos pos) {
        if (!(block instanceof IFluidBlock fluid)) return 1.0D;
        try {
            return fluid.getFilledPercentage(world, pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            return 1.0D;
        }
    }

    /** Items and orbs had a {@code handleWaterMovement} of their own: the flow took them along, and that was all water did to them. */
    public static boolean onlyPushed(Entity entity) {
        return entity instanceof net.minecraft.world.entity.item.ItemEntity || entity instanceof net.minecraft.world.entity.ExperienceOrb;
    }

    /** Primed TNT, falling blocks and carts looked for no liquid: their update does not go through {@code Entity.onUpdate}. */
    public static boolean neverLooks(Entity entity) {
        return entity instanceof net.minecraft.world.entity.item.PrimedTnt || entity instanceof net.minecraft.world.entity.item.FallingBlockEntity
                || entity instanceof net.minecraft.world.entity.vehicle.AbstractMinecart;
    }

    /** How deep the entity stands in a mod's water, 0 when it is in none; {@code carry}: the water also pushes it along by its flow. */
    public static double depth(Entity entity, boolean carry) {
        // a boat takes the current between its last move and its lift (LegacyBlockCore.thingInWater)
        if (carry && entity instanceof net.minecraft.world.entity.vehicle.Boat boat && BoatWater1710.moves(boat)) carry = false;
        return look(entity, carry);
    }

    /** What the water's flow adds to the entity's motion in a tick, without the look for how deep it is. */
    public static void carry(Entity entity) {
        look(entity, true);
    }

    private static double look(Entity entity, boolean carry) {
        if (!any || entity instanceof LegacyHost && !(entity instanceof LivingEntity) || neverLooks(entity) || entity.touchingUnloadedChunk()) return 0.0D;
        AABB box = entity.getBoundingBox();
        // items and orbs looked in their whole box; one lower than 0.8 turns inside out for the others, and is out of the water at some heights
        boolean whole = onlyPushed(entity);
        double side = whole ? 0.0D : 0.001D, ends = whole ? 0.0D : INSET;
        int x1 = Mth.floor(box.minX + side), x2 = Mth.floor(box.maxX - side + 1.0D), y1 = Mth.floor(box.minY + ends), y2 = Mth.floor(box.maxY - ends + 1.0D);
        int z1 = Mth.floor(box.minZ + side), z2 = Mth.floor(box.maxZ - side + 1.0D);
        Level level = entity.level();
        var at = new BlockPos.MutableBlockPos();
        World world = null;
        Vec3 flow = null;
        double deep = 0.0D;
        for (int x = x1; x < x2; x++) {
            for (int y = y1; y < y2; y++) {
                for (int z = z1; z < z2; z++) {
                    Block block = water(level.getBlockState(at.set(x, y, z)));
                    if (block == null) continue;
                    if (world == null) {
                        world = World.mcc$wrap(level);
                        flow = Vec3.createVectorHelper(0, 0, 0);
                    }
                    // the block counted, not its surface: whoever is in it is deep enough to swim (LegacySwim.wet, Entity.getFluidJumpThreshold)
                    deep = Math.max(deep, Math.max(y + Math.abs(filled(block, world, at)) - box.minY, INSET));
                    if (!carry) continue;
                    try {
                        block.velocityToAddToEntity(world, x, y, z, EntityBridge.wrap(entity), flow);
                    } catch (RuntimeException | LinkageError ignored) {
                        // a block without a flow
                    }
                }
            }
        }
        if (flow != null && flow.lengthVector() > 0.0D && entity.isPushedByFluid()) {
            flow = flow.normalize();
            entity.setDeltaMovement(entity.getDeltaMovement().add(flow.xCoord * 0.014D, flow.yCoord * 0.014D, flow.zCoord * 0.014D));
        }
        return deep;
    }

    /** {@code isInsideOfMaterial}: the eyes are in a mod's water, below its surface (a gas hangs from the top of its block). */
    public static boolean eyesIn(Entity entity) {
        if (!any || onlyPushed(entity)) return false;
        double eyes = entity.getEyeY();
        BlockPos at = BlockPos.containing(entity.getX(), eyes, entity.getZ());
        if (!entity.level().hasChunkAt(at)) return false;
        Block block = water(entity.level().getBlockState(at));
        if (block == null) return false;
        double filled = filled(block, World.mcc$wrap(entity.level()), at);
        return filled < 0.0D ? eyes > at.getY() + 1.0D + filled : eyes < at.getY() + filled;
    }

    /**
     * {@code EntityLivingBase.moveEntityWithHeading} in water: a push of 0.02 (0.04 for a mob with the new tasks), the move, 0.8 of the motion, a fall of
     * 0.02, and 0.3 up at an edge that is free. A hosted mob brings the double push itself. In {@code lava} the push is always 0.02 and 0.5 stays; 1.12.2
     * moved there alike.
     */
    public static void travel(LivingEntity living, net.minecraft.world.phys.Vec3 input, boolean lava) {
        double from = living.getY();
        living.moveRelative(!lava && living instanceof Mob && !(living instanceof LegacyHost) && !(living instanceof Host1122) ? 0.04F : 0.02F, input);
        living.move(MoverType.SELF, living.getDeltaMovement());
        var v = living.getDeltaMovement().scale(lava ? 0.5D : 0.800000011920929D);
        if (living.getGravity() != 0.0D) v = v.add(0.0D, -0.02D, 0.0D);
        if (living.horizontalCollision && free(living, v.x, v.y + 0.6000000238418579D - living.getY() + from, v.z)) v = new net.minecraft.world.phys.Vec3(v.x, 0.30000001192092896D, v.z);
        living.setDeltaMovement(v);
    }

    /** {@code isOffsetPositionInLiquid}, which in spite of its name says that there is neither a block nor a liquid. */
    static boolean free(Entity entity, double x, double y, double z) {
        AABB box = entity.getBoundingBox().move(x, y, z);
        Level level = entity.level();
        if (!level.noCollision(entity, box) || level.containsAnyLiquid(box)) return false;
        for (BlockPos at : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
            if (level.getBlockState(at).getBlock() instanceof LegacyBlockAdapter a && a.legacy() instanceof Block block && block.getMaterial().isLiquid()) return false;
        }
        return true;
    }

    /** What a fishing hook finds in a block: the old mods' hooks bit in every block of the water material, those of 1.12.2 too. */
    public static FluidState fished(BlockState state, FluidState found) {
        if (found.isEmpty()) return BoatWater1710.seen(state, found);
        if (found.is(net.minecraft.tags.FluidTags.WATER) || !FluidBridge1122.isWaterType(found.getFluidType())) return found;
        return found.isSource() ? Fluids.WATER.getSource(false) : Fluids.FLOWING_WATER.getFlowing(Mth.clamp(found.getAmount(), 1, 7), false);
    }
}
