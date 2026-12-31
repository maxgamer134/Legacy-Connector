package org.kylebeep.legacyconnector.v1_7_10.entity;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * The water of 1.7.10 mods. Such a block holds no fluid of the modern game, which therefore never finds it; 1.7.10 went by the material
 * ({@code Entity.handleWaterMovement}, {@code World.handleMaterialAcceleration}). A mod's own entity ({@link LegacyHost}) is in water by this answer and does
 * the rest itself: 0.8 of the motion is left to an arrow, a thrown thing and a fireball, a mob swims. What the water does to players and to the game's own
 * entities, which ask nothing here, stands in {@code LegacyBlockCore.liquidMotion}; dropped items are looked after once a tick ({@link ModLava1710#itemTick}).
 */
public final class ModWater1710 {
    private ModWater1710() {}

    /** Whether a mod's block of the water and of the lava material was made at all: without one nothing is looked for. */
    private static volatile boolean water;
    static volatile boolean lava;

    /** A block that holds no fluid of the modern game was made. */
    public static void known(Block legacy) {
        if (legacy.getMaterial() == Material.water) water = true;
        else if (legacy.getMaterial() == Material.lava) lava = true;
    }

    static boolean any() {
        return water || lava;
    }

    public static void register(IEventBus game) {
        game.addListener(EventPriority.HIGHEST, ModWater1710::breathes);
        game.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) -> {
            if (e.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity item) ModLava1710.itemTick(item);
        });
    }

    /** Whether the entity touches a mod's water, by the box {@code handleWaterMovement} looked in. */
    public static boolean touches(Entity legacy) {
        return water && !Double.isNaN(top(legacy, Material.water, null));
    }

    /** As {@link #touches}; the water also carries the entity along by its flow, that of all the cells it touches together. */
    public static boolean carries(Entity legacy) {
        if (!water) return false;
        var flow = Vec3.createVectorHelper(0, 0, 0);
        if (Double.isNaN(top(legacy, Material.water, flow))) return false;
        if (flow.lengthVector() > 0 && legacy.mcc$entity.isPushedByFluid()) {
            flow = flow.normalize();
            legacy.mcc$entity.setDeltaMovement(legacy.mcc$entity.getDeltaMovement().add(flow.xCoord * 0.014D, flow.yCoord * 0.014D, flow.zCoord * 0.014D));
        }
        return true;
    }

    /** How far the mod's water the entity touches reaches above its feet (a cell counted as a whole), NaN for none. */
    public static double deep(Entity legacy) {
        double top = water ? top(legacy, Material.water, null) : Double.NaN;
        return Double.isNaN(top) ? top : top - legacy.mcc$entity.getY();
    }

    private static AxisAlignedBB waterBox(Entity legacy) {
        AxisAlignedBB box = Entity.mcc$get$boundingBox(legacy);
        // items and orbs looked in their whole box. For the others a box lower than 0.8 turns inside out here, so that a small thing is out of the water at some
        // heights of its cell: the original's arithmetic
        if (onlyPushed(legacy)) return box;
        return box.expand(0.0D, -0.4000000059604645D, 0.0D).contract(0.001D, 0.001D, 0.001D);
    }

    /** Items and orbs had a {@code handleWaterMovement} of their own: the flow took them along, and that was all water did to them. */
    public static boolean onlyPushed(Entity legacy) {
        return legacy instanceof EntityItem || legacy instanceof EntityXPOrb;
    }

    /** The top of the highest cell of a mod's liquid the entity touches, NaN for none; {@code flow} takes up what each cell gives. */
    static double top(Entity legacy, Material material, Vec3 flow) {
        if (legacy == null || legacy.mcc$entity == null) return Double.NaN;
        World world = Entity.mcc$get$worldObj(legacy);
        if (world == null) return Double.NaN;
        AxisAlignedBB box = material == Material.water ? waterBox(legacy)
                : Entity.mcc$get$boundingBox(legacy).expand(-0.10000000149011612D, -0.4000000059604645D, -0.10000000149011612D); // handleLavaMovement
        int x1 = Mth.floor(box.minX), x2 = Mth.floor(box.maxX + 1.0D), y1 = Mth.floor(box.minY), y2 = Mth.floor(box.maxY + 1.0D);
        int z1 = Mth.floor(box.minZ), z2 = Mth.floor(box.maxZ + 1.0D);
        double top = Double.NaN;
        if (y1 >= y2 || !world.checkChunksExist(x1, y1, z1, x2, y2, z2)) return top;
        var level = legacy.mcc$entity.level();
        var at = new BlockPos.MutableBlockPos();
        for (int x = x1; x < x2; x++) {
            for (int y = y1; y < y2; y++) {
                for (int z = z1; z < z2; z++) {
                    Block block = liquid(level.getBlockState(at.set(x, y, z)), material);
                    if (block == null) continue;
                    if (!(top >= y + 1)) top = y + 1;
                    if (flow == null) continue;
                    try {
                        block.velocityToAddToEntity(world, x, y, z, legacy, flow);
                    } catch (RuntimeException | LinkageError ignored) {
                        // a block without a flow
                    }
                }
            }
        }
        return top;
    }

    /** The mod's block of that liquid material, null for every other. A plant of the water material holds the game's water, which the game finds. */
    static Block liquid(BlockState state, Material material) {
        return state.getBlock() instanceof LegacyBlockAdapter a && a.legacy() instanceof Block block && block.getMaterial() == material && state.getFluidState().isEmpty()
                ? block : null;
    }

    /** {@code World.isAnyLiquid} for the liquids of mods; the game's own are its {@code containsAnyLiquid}. */
    public static boolean anyLiquid(Level level, AABB box) {
        if (!water && !lava) return false;
        for (var at : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
            var state = level.getBlockState(at);
            if (liquid(state, Material.water) != null || liquid(state, Material.lava) != null) return true;
        }
        return false;
    }

    /**
     * {@code EntityLivingBase.onEntityUpdate}: who has his eyes in water loses air, whatever mod made the water, and leaves what he rides. The game asks the
     * fluid at the eyes and finds none.
     */
    static void breathes(LivingBreatheEvent event) {
        if (!water) return;
        var entity = event.getEntity();
        var eyes = BlockPos.containing(entity.getX(), entity.getEyeY(), entity.getZ());
        if (liquid(entity.level().getBlockState(eyes), Material.water) == null || !entity.isAlive()) return;
        var view = EntityBridge.wrap(entity);
        if (view == null || !view.isInsideOfMaterial(Material.water)) return;
        var type = NeoForgeMod.WATER_TYPE.value();
        boolean safe = !entity.canDrownInFluidType(type) || MobEffectUtil.hasWaterBreathing(entity) || entity instanceof Player p && p.getAbilities().invulnerable;
        event.setCanBreathe(safe);
        if (safe) event.setRefillAirAmount(0);
        var vehicle = entity.getVehicle();
        if (!entity.level().isClientSide && vehicle != null && !vehicle.canBeRiddenUnderFluidType(type, entity)) entity.stopRiding();
    }

    /** The bubbles an arrow, a thrown thing and a fireball left behind them in water. */
    public static void bubbles(Entity legacy) {
        World world = Entity.mcc$get$worldObj(legacy);
        if (!world.isRemote) return;
        double vx = Entity.mcc$get$motionX(legacy), vy = Entity.mcc$get$motionY(legacy), vz = Entity.mcc$get$motionZ(legacy);
        double x = Entity.mcc$get$posX(legacy) - vx * 0.25D, y = Entity.mcc$get$posY(legacy) - vy * 0.25D, z = Entity.mcc$get$posZ(legacy) - vz * 0.25D;
        for (int i = 0; i < 4; i++) world.spawnParticle("bubble", x, y, z, vx, vy, vz);
    }
}
