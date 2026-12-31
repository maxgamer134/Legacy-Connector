package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/** Methods of a legacy mod's own classes that the game or Forge asked up to 1.20.1 and 1.21.1 no longer does: they are asked again at the same places. */
public final class OldAnswers1201 {
    private OldAnswers1201() {}

    /** The method a class of a mod hosted in place declares, found once per class. */
    private static final class Asked extends ClassValue<Optional<OwnMethods1201.Own>> {
        private final String name;
        private final Class<?> returns;
        private final Class<?>[] params;

        Asked(String name, Class<?> returns, Class<?>... params) {
            this.name = name;
            this.returns = returns;
            this.params = params;
        }

        @Override
        protected Optional<OwnMethods1201.Own> computeValue(Class<?> type) {
            OwnMethods1201.Own own = OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, this.name, this.returns, this.params);
            return own != null && DamageRules1201.inPlace(LegacyCallers.writtenFor(own.owner())) ? Optional.of(own) : Optional.empty();
        }

        @Nullable
        OwnMethods1201.Own of(Object receiver) {
            return get(receiver.getClass()).orElse(null);
        }
    }

    /** Made on first use: this class may be loaded before the mixins are in place, and these name classes of the game. */
    private static final class Asks {
        static final Asked SET_BY_PLAYER = new Asked("setByPlayer", void.class, ItemStack.class);
        static final Asked SET_BY_PLAYER_NEW = new Asked("setByPlayer", void.class, ItemStack.class, ItemStack.class);
        static final Asked REPAIR_RATIO = new Asked("getXpRepairRatio", float.class, ItemStack.class);
        static final Asked USE = new Asked("use", net.minecraft.world.InteractionResultHolder.class, Level.class, Player.class, InteractionHand.class);
        static final Asked FLAMMABLE = new Asked("isFlammable", boolean.class, BlockState.class, BlockGetter.class, BlockPos.class, Direction.class);
        static final Asked REACH = new Asked("getMeleeAttackRangeSqr", double.class, LivingEntity.class);
        static final Asked DISTANCE = new Asked("getPerceivedTargetDistanceSquareForMeleeAttack", double.class, LivingEntity.class);
        static final Asked IN_LIQUID = new Asked("isInLiquid", boolean.class);
    }

    /**
     * {@code Slot.tryRemove} told the slot with {@code setByPlayer(EMPTY)} that a player took the last item; 1.21.1 calls the form with the old stack too,
     * which reaches only {@code set}. True when the slot's own old form was called.
     */
    public static boolean emptiedByPlayer(Slot slot, ItemStack now) {
        OwnMethods1201.Own own = Asks.SET_BY_PLAYER.of(slot);
        if (own == null || Asks.SET_BY_PLAYER_NEW.of(slot) != null) return false;
        OwnMethods1201.invoke(own.handle(), slot, now);
        return true;
    }

    /** Whether the item answers how much an experience point repairs itself, in the measure of up to 1.20.1 (2 was usual; 1.21.1: 1, doubled by Mending). */
    public static boolean oldRepairRatio(ItemStack stack) {
        return Asks.REPAIR_RATIO.of(stack.getItem()) != null;
    }

    /** What an orb of {@code value} keeps after repairing: up to 1.20.1 two points cost one, whatever ratio the item had ({@code left}: 1.21.1's answer). */
    public static int xpLeft(ItemStack stack, int value, int repaired, int left) {
        return oldRepairRatio(stack) ? value - repaired / 2 : left;
    }

    /** {@code stack.getXpRepairRatio()} read by a mod of up to 1.20.1. */
    public static float repairRatio(ItemStack stack) {
        return oldRepairRatio(stack) ? stack.getXpRepairRatio() : stack.getXpRepairRatio() * 2.0F;
    }

    /** {@code item.getXpRepairRatio(stack)} read by a mod of up to 1.20.1. */
    public static float repairRatio(Item item, ItemStack stack) {
        return Asks.REPAIR_RATIO.of(item) != null ? item.getXpRepairRatio(stack) : item.getXpRepairRatio(stack) * 2.0F;
    }

    /** {@code super.getXpRepairRatio(stack)}: Forge's default. */
    public static float superRepairRatio(Item item, ItemStack stack) {
        return 2.0F;
    }

    /** An edible block item that cannot be placed is used through its own {@code use}; 1.21.1 calls {@code Item.use}. Null: it has none. */
    @Nullable
    public static InteractionResult eatenWhenNotPlaced(Item item, Level level, Player player, InteractionHand hand) {
        if (Asks.USE.of(item) == null) return null;
        InteractionResult result = item.use(level, player, hand).getResult();
        return result == InteractionResult.CONSUME ? InteractionResult.CONSUME_PARTIAL : result;
    }

    /** Forge 1.20.1 took a block that lava sets on fire for flammable, unless the block says otherwise itself (before 1.20 only the flammability counted). */
    public static boolean burnsLikeLava(BlockState state) {
        if (!state.ignitedByLava() || Asks.FLAMMABLE.of(state.getBlock()) != null) return false;
        String mod = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace();
        return LegacyCallers.hostedInPlace(mod) && !before120(LegacyCallers.registeredBy(mod));
    }

    /** The note names the older version a jar was written for; 1.20.1's own have none. */
    static boolean before120(String sourceVersion) {
        return !sourceVersion.isEmpty() && !sourceVersion.startsWith("1.20");
    }

    /** The mob's own reach (squared), or null when no class of its mod sets one. */
    @Nullable
    static Double reach(Mob mob, LivingEntity target) {
        OwnMethods1201.Own own = Asks.REACH.of(mob);
        return own == null ? null : (Double) OwnMethods1201.invoke(own.handle(), mob, target);
    }

    /** The distance (squared) the mob itself says its target is away, or null. */
    @Nullable
    static Double distance(Mob mob, LivingEntity target) {
        OwnMethods1201.Own own = Asks.DISTANCE.of(mob);
        return own == null ? null : (Double) OwnMethods1201.invoke(own.handle(), mob, target);
    }

    /** A navigation decided itself whether its mob counts as in a liquid; 1.21.1's ask the mob. */
    public static boolean inLiquid(PathNavigation navigation, Supplier<Boolean> mob) {
        OwnMethods1201.Own own = Asks.IN_LIQUID.of(navigation);
        return own == null ? mob.get() : (Boolean) OwnMethods1201.invoke(own.handle(), navigation);
    }
}
