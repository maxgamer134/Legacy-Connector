package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 36 hooks a 1.16 mod overrides that NeoForge 1.21.1 never calls and that a bridge method cannot carry (they moved into item abilities, the tree
 * placers' tag checks or the client extensions). The migration marks a mod class that overrides one with the matching interface below
 * ({@code mark:} rows of forward/1.16.5/mc-bridges.tsv); the layer asks the interface where 1.21.1 decides the same thing: the shield checks of a
 * living entity and a player ({@code mixin/mixinextras/LegacyShield1165Mixin}), the tree placers ({@code mixin/TreeReplace1165Mixin}) and the client
 * extensions of the block or effect ({@code v1_16_5/migrate/Client1165}). Every other class is untouched.
 */
public final class Hooks1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");

    private Hooks1165() {}

    /** {@code Item.isShield(stack, entity)}: whether the stack is a shield (axes disable it, it takes the blocked damage, it blocks). */
    /**
     * A block's Forge 36 {@code canCreatureSpawn(state, world, pos, placementType, entityType)}: Forge asked it in the on-ground spawn check about the
     * block under the mob, where vanilla asks the state's spawn predicate ({@code LegacyBlockSpawnRuleMixin}).
     */
    public interface CreatureSpawn {
        boolean canCreatureSpawn(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level,
                net.minecraft.core.BlockPos pos, net.minecraft.world.entity.SpawnPlacementType placement, net.minecraft.world.entity.EntityType<?> type);
    }

    public interface Shield {
        boolean isShield(ItemStack stack, LivingEntity entity);
    }

    /** {@code Block.hasTileEntity(state)}: whether this state of the block has a block entity; 1.21.1 decides it for the whole block ({@code EntityBlock}). */
    public interface StateTile {
        boolean hasTileEntity(BlockState state);

        /** Whether the block, still the same one, has changed to a state without a block entity: Forge 36 took the block entity away then. */
        static boolean lost(BlockState now) {
            return now.getBlock() instanceof StateTile && !now.hasBlockEntity();
        }
    }

    /** {@code Block.canBeReplacedByLeaves(state, world, pos)}: whether a growing tree may put its leaves (and, in 1.16, its trunk) here. */
    public interface LeavesReplaceable {
        boolean canBeReplacedByLeaves(BlockState state, LevelReader level, BlockPos pos);
    }

    /** {@code Block.canBeReplacedByLogs(state, world, pos)}: whether a growing tree may put a log here. */
    public interface LogsReplaceable {
        boolean canBeReplacedByLogs(BlockState state, LevelReader level, BlockPos pos);
    }

    /** {@code Block.addHitEffects(state, world, hit, manager)}: true when the block drew its own hit particles. Client. */
    public interface HitEffects {
        boolean addHitEffects(BlockState state, net.minecraft.world.level.Level level, net.minecraft.world.phys.HitResult hit,
                net.minecraft.client.particle.ParticleEngine engine);
    }

    /** {@code Block.addDestroyEffects(state, world, pos, manager)}: true when the block drew its own break particles. Client. */
    public interface DestroyEffects {
        boolean addDestroyEffects(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.client.particle.ParticleEngine engine);
    }

    /** {@code Block.getFogColor(state, world, pos, entity, original, partialTicks)}: the fog colour inside the block. Client. */
    public interface FogColor {
        net.minecraft.world.phys.Vec3 getFogColor(BlockState state, LevelReader level, BlockPos pos, net.minecraft.world.entity.Entity entity,
                net.minecraft.world.phys.Vec3 original, float partialTick);
    }

    /** {@code Effect.shouldRender(instance)}: listed in the inventory. */
    public interface EffectVisible {
        boolean shouldRender(net.minecraft.world.effect.MobEffectInstance instance);
    }

    /** {@code Effect.shouldRenderHUD(instance)}: shown at the top right of the screen. */
    public interface EffectHudVisible {
        boolean shouldRenderHUD(net.minecraft.world.effect.MobEffectInstance instance);
    }

    /** {@code Effect.shouldRenderInvText(instance)}: the name and time written next to the icon in the inventory. */
    public interface EffectText {
        boolean shouldRenderInvText(net.minecraft.world.effect.MobEffectInstance instance);
    }

    /**
     * {@code Entity.remove()} (Forge 36: {@code remove(false)}): what the entity does when it is killed or discarded. 1.21.1 calls
     * {@code remove(RemovalReason)} there, which the migration answers with {@link Entities1165#remove(Object, net.minecraft.world.entity.Entity.RemovalReason)}.
     */
    public interface Remove {
        void remove();
    }

    /** {@code Entity.remove(keepData)} (Forge 36): the method {@code remove()} called, with {@code false}. */
    public interface RemoveKeep {
        void remove(boolean keepData);
    }

    /**
     * {@code Block.getToolModifiedState(state, world, pos, player, stack, toolType)} (Forge 36): the state an axe, shovel or hoe makes of the block. NeoForge
     * asks {@code getToolModifiedState(state, context, ability, simulate)}, which {@link Harvest1165#toolModifiedByOverride} answers with it.
     */
    public interface ToolModified {
        BlockState getToolModifiedState(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
                ItemStack stack, ToolType1165 toolType);
    }

    /**
     * The 1.21.1 method {@code name} as the super class of the topmost class of {@code type}'s hierarchy that implements one of {@code markers} declares or
     * inherits it, unbound (an {@code invokespecial} from that class): the game's own answer without the 1.16 overrides, for a {@code self:} row whose
     * question the overrides do not take (calling the method virtually would land in the bridge again). Null when no class of the hierarchy is marked.
     */
    public static java.lang.invoke.MethodHandle aboveOverrides(Class<?> type, String name, java.lang.invoke.MethodType methodType, Class<?>... markers) {
        Class<?> top = null;
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Class<?> i : c.getInterfaces()) for (Class<?> m : markers) if (i == m) top = c;
        }
        if (top == null) return null;
        try {
            Hooks1165.class.getModule().addReads(top.getModule());
            return java.lang.invoke.MethodHandles.privateLookupIn(top, java.lang.invoke.MethodHandles.lookup()).findSpecial(top.getSuperclass(), name, methodType, top);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(name + methodType + " above the 1.16 overrides of " + type.getName(), e);
        }
    }

    // ---- shields ------------------------------------------------------------------------------------------------------------------------------

    /**
     * The shield answer of a stack whose item overrides {@code isShield}, for {@code ability} (null when the ability is not the shield's or the item
     * does not override it: the caller keeps NeoForge's own answer). 1.16 blocked with any item whose use animation is BLOCK; 1.21.1 also wants the
     * {@code SHIELD_BLOCK} ability, which only {@code ShieldItem} has, so a 1.16 shield that is not one blocked nothing.
     */
    public static Boolean shieldAbility(ItemStack stack, ItemAbility ability, LivingEntity entity) {
        if (ability != ItemAbilities.SHIELD_BLOCK || stack.isEmpty() || !(stack.getItem() instanceof Shield shield)) return null;
        try {
            return shield.isShield(stack, entity);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("isShield of {} failed", stack.getItem(), e);
            return null;
        }
    }

    /**
     * Whether such an item blocks while it is used ({@code isBlocking}): up to 1.16 the use animation alone decided, {@code isShield} was only asked about
     * the damage. Asked here as 1.21.1 asks, an {@code isShield} that looks at {@code isBlocking} called itself until the stack ran out.
     */
    public static Boolean shieldBlocks(ItemStack stack, ItemAbility ability) {
        if (ability != ItemAbilities.SHIELD_BLOCK || stack.isEmpty() || !(stack.getItem() instanceof Shield)) return null;
        return stack.getUseAnimation() == net.minecraft.world.item.UseAnim.BLOCK;
    }

    /** Forge 36's default {@code isShield}: the vanilla shield only (a {@code super.isShield(...)} of an override). */
    public static boolean isShieldDefault(net.minecraft.world.item.Item item, ItemStack stack, LivingEntity entity) {
        return stack.is(Items.SHIELD);
    }

    // ---- trees --------------------------------------------------------------------------------------------------------------------------------

    /** The leaves answer of the block at {@code pos} when it overrides {@code canBeReplacedByLeaves} (null: the 1.21.1 check stands). */
    public static Boolean leavesReplaceable(LevelSimulatedReader level, BlockPos pos) {
        if (!(level instanceof LevelReader reader)) return null;
        BlockState state = reader.getBlockState(pos);
        if (!(state.getBlock() instanceof LeavesReplaceable r)) return null;
        try {
            return r.canBeReplacedByLeaves(state, reader, pos);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("canBeReplacedByLeaves of {} failed", state, e);
            return null;
        }
    }

    /** The log answer of the block at {@code pos} when it overrides {@code canBeReplacedByLogs} (null: the 1.21.1 check stands). */
    public static Boolean logsReplaceable(LevelSimulatedReader level, BlockPos pos) {
        if (!(level instanceof LevelReader reader)) return null;
        BlockState state = reader.getBlockState(pos);
        if (!(state.getBlock() instanceof LogsReplaceable r)) return null;
        try {
            return r.canBeReplacedByLogs(state, reader, pos);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("canBeReplacedByLogs of {} failed", state, e);
            return null;
        }
    }

    /** {@code effect.shouldRenderInvText(instance)}: the effect's own 1.16 override, else shown. */
    public static boolean shouldRenderInvText(net.minecraft.world.effect.MobEffect effect, net.minecraft.world.effect.MobEffectInstance instance) {
        return !(effect instanceof EffectText own) || own.shouldRenderInvText(instance);
    }

    // ---- defaults of the super calls inside an override (forward/1.16.5/mc-calls.tsv, @special rows) ------------------------------------------

    /** Forge 36's {@code IForgeEffect} visibility defaults: shown. */
    public static boolean effectShownDefault(net.minecraft.world.effect.MobEffect effect, net.minecraft.world.effect.MobEffectInstance instance) {
        return true;
    }

    /** Forge 36's client block hook defaults: the vanilla particles are drawn. */
    public static boolean noOwnHitEffects(net.minecraft.world.level.block.Block block, BlockState state, net.minecraft.world.level.Level level,
            net.minecraft.world.phys.HitResult hit, net.minecraft.client.particle.ParticleEngine engine) {
        return false;
    }

    public static boolean noOwnDestroyEffects(net.minecraft.world.level.block.Block block, BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
            net.minecraft.client.particle.ParticleEngine engine) {
        return false;
    }

    /** Forge 36's default fog colour of a block: the colour the game had already chosen. */
    public static net.minecraft.world.phys.Vec3 fogColorDefault(net.minecraft.world.level.block.Block block, BlockState state, LevelReader level, BlockPos pos,
            net.minecraft.world.entity.Entity entity, net.minecraft.world.phys.Vec3 original, float partialTick) {
        return original;
    }

    // ---- TemptGoal.shouldFollowItem (1.16; 1.17 tests its item predicate directly)

    /** A goal class of a 1.16 mod that overrides {@code shouldFollowItem}: 1.21.1's {@code shouldFollow} asks it ({@code mixin/TemptGoal1165Mixin}). */
    public interface TemptFollow {
        boolean shouldFollowItem(net.minecraft.world.item.ItemStack stack);
    }

    private static final java.lang.reflect.Field TEMPT_ITEMS = temptItems();

    private static java.lang.reflect.Field temptItems() {
        try {
            java.lang.reflect.Field f = net.minecraft.world.entity.ai.goal.TemptGoal.class.getDeclaredField("items");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** {@code super.shouldFollowItem(stack)}: the goal's item predicate, as 1.16's default. */
    @SuppressWarnings("unchecked")
    public static boolean temptDefault(net.minecraft.world.entity.ai.goal.TemptGoal goal, net.minecraft.world.item.ItemStack stack) {
        try {
            Object items = TEMPT_ITEMS == null ? null : TEMPT_ITEMS.get(goal);
            return items instanceof java.util.function.Predicate<?> p && ((java.util.function.Predicate<net.minecraft.world.item.ItemStack>) p).test(stack);
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    /** {@code goal.shouldFollowItem(stack)}: the goal's own override, else the default. */
    public static boolean shouldFollowItem(net.minecraft.world.entity.ai.goal.TemptGoal goal, net.minecraft.world.item.ItemStack stack) {
        return goal instanceof TemptFollow f ? f.shouldFollowItem(stack) : temptDefault(goal, stack);
    }
}
