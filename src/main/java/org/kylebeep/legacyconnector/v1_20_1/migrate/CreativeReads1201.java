package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Hooks at the game's reads of {@code Abilities.instabuild} and at the {@code shrink} behind them, where 1.21.1 calls {@code stack.consume(n, entity)} or
 * {@code hasInfiniteMaterials()} (loader {@code CreativeReads1201}, {@code creative-reads.tsv}). The game asked players only.
 */
public final class CreativeReads1201 {
    private CreativeReads1201() {}

    /** The old read was not reached: no player uses the thing. */
    public static boolean noPlayer(LivingEntity entity) {
        return !(entity instanceof Player);
    }

    public static boolean noPlayer(Player player) {
        return player == null;
    }

    /** The entity whose method it is, {@code instanceof Player} as the game asked. */
    public static boolean player(Object self) {
        return self instanceof Player;
    }

    public static boolean byPlayer(LivingEntity entity) {
        return entity instanceof Player;
    }

    public static boolean placer(net.minecraft.world.item.context.BlockPlaceContext context) {
        return context.getPlayer() != null;
    }

    /** The old shrink was not reached: the player keeps what they use. */
    public static boolean spared(LivingEntity entity) {
        return entity != null && entity.hasInfiniteMaterials();
    }

    public static Abilities abilities(LivingEntity entity) {
        return ((Player) entity).getAbilities();
    }

    public static Abilities abilities(Player player) {
        return player.getAbilities();
    }

    public static boolean creative(LivingEntity entity) {
        return entity instanceof Player player && player.getAbilities().instabuild;
    }

    /** The old read itself, for a hook at a consume that wraps it. */
    public static Operation<Boolean> read(Operation<Void> consume) {
        return args -> ((Abilities) args[0]).instabuild;
    }

    public static Operation<Boolean> asked(Operation<Boolean> original, Player player) {
        return args -> args[0] == player.getAbilities() ? original.call(player) : ((Abilities) args[0]).instabuild;
    }

    public static Operation<Boolean> asked(Operation<Boolean> original, LivingEntity entity) {
        return args -> entity instanceof Player player && args[0] == player.getAbilities() ? original.call(entity) : ((Abilities) args[0]).instabuild;
    }

    /** {@code if (!answer) stack.shrink(count)}. */
    public static void take(boolean answer, ItemStack stack, int count, LivingEntity entity) {
        if (!answer) stack.shrink(count);
    }

    /** The same through the wrapped consume where it would do that, so that other hooks of it run. */
    public static void take(boolean answer, ItemStack stack, int count, LivingEntity entity, Operation<Void> consume) {
        if (!(entity instanceof Player) || answer == entity.hasInfiniteMaterials()) consume.call(stack, count, entity);
        else if (!answer) stack.shrink(count);
    }

    /** {@code if (!answer) stack.shrink(1); return stack.isEmpty() ? left : stack}, or the game's own way where that says the same. */
    public static ItemStack filled(boolean answer, ItemStack stack, Player player, ItemStack left, boolean once) {
        return answer == player.hasInfiniteMaterials() ? net.minecraft.world.item.ItemUtils.createFilledResult(stack, player, left, once) : used(answer, stack, left);
    }

    /** The same through the wrapped call, so that other hooks of it run. */
    public static ItemStack filled(boolean answer, ItemStack stack, Player player, ItemStack left, boolean once, Operation<ItemStack> original) {
        return answer == player.hasInfiniteMaterials() ? original.call(stack, player, left, once) : used(answer, stack, left);
    }

    private static ItemStack used(boolean answer, ItemStack stack, ItemStack left) {
        if (!answer) stack.shrink(1);
        return stack.isEmpty() ? left : stack;
    }

    /** {@code stack.shrink(count)} as the wrapped consume does it. */
    public static Operation<Void> shrink(Operation<Void> consume, LivingEntity entity) {
        return args -> consume.call(args[0], args[1], entity);
    }
}
