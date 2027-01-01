package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.kylebeep.legacyconnector.core.swap.ClassSwaps;
import org.kylebeep.legacyconnector.util.OwnMethods;

/**
 * Getters of 1.12.2's own blocks, items, entities and providers that a coremod changed. The change is on the shim class ({@code CoremodInPlaceSwaps}, {@code CoremodMethodEnds}), where
 * legacy callers meet it, but the modern game reads its own numbers and never asks the shim: at these places it does, and only for a class whose getter a
 * coremod changed. Which getters those are is known from the loader's list when this class is made, so a game without such a coremod tests one constant.
 */
public final class CoremodGetters1122 {
    private static final String VERSION = "1.12.2";
    private static final String SHIM = "legacyconnector.v1_12_2.";

    /** EntityLivingBase.getJumpUpwardsMotion (and a mob's own). */
    public static final Getter JUMP = getter("net/minecraft/entity/", "getJumpUpwardsMotion/0");
    /** Item.getItemEnchantability: the item's, and Forge's with the stack, which asks the first. */
    public static final Getter ENCHANTABILITY = getter("net/minecraft/item/", "getItemEnchantability/0");
    public static final Getter ENCHANTABILITY_STACK = getter("net/minecraft/item/", "getItemEnchantability/1");
    /** WorldProvider.getMoonPhase. */
    public static final Getter MOON = getter("net/minecraft/world/WorldProvider", "getMoonPhase/1");
    /** How many a block drops: the plain number, the one with Fortune and Forge's with the state, each asking the one before. */
    static final Getter QUANTITY = getter("net/minecraft/block/", "quantityDropped/1");
    static final Getter QUANTITY_BONUS = getter("net/minecraft/block/", "quantityDroppedWithBonus/2");
    static final Getter QUANTITY_STATE = getter("net/minecraft/block/", "quantityDropped/3");

    /** Forge's ItemArrow.isInfinite: whether a shot keeps the arrow. */
    public static final Getter ARROW = getter("net/minecraft/item/ItemArrow", "isInfinite/3");

    private CoremodGetters1122() {}

    static Getter getter(String prefix, String method) {
        return new Getter(prefix, method, ClassSwaps.changedClasses(VERSION), c -> ClassSwaps.changed(VERSION, c));
    }

    /** One getter and the shim classes on which a coremod changed it. */
    public static final class Getter {
        private final String name;
        private final int arity;
        private final Set<String> changed = new HashSet<>();
        private final boolean any;
        private final ClassValue<Boolean> answers = new ClassValue<>() {
            @Override
            protected Boolean computeValue(Class<?> type) {
                return find(type);
            }
        };

        /** {@code methods}: the changed methods ({@code name/arity}) of a class ({@code net/minecraft/...}). */
        Getter(String prefix, String method, Iterable<String> classes, Function<String, Set<String>> methods) {
            int slash = method.indexOf('/');
            this.name = method.substring(0, slash);
            this.arity = Integer.parseInt(method.substring(slash + 1));
            for (String c : classes) if (c.startsWith(prefix) && methods.apply(c).contains(method)) changed.add(SHIM + c.replace('/', '.'));
            this.any = !changed.isEmpty();
        }

        /** Whether a coremod changed this getter on any class (fixed from the start). */
        public boolean any() {
            return any;
        }

        /** Whether an object of this class answers with a coremod's version of the getter: the nearest class that has it is one the coremod changed. */
        public boolean of(Class<?> type) {
            return any && answers.get(type);
        }

        /** Whether a class below {@code base} brings a getter of its own that no coremod changed: such an object does not run {@code base}'s. */
        boolean ownBelow(Class<?> type, Class<?> base) {
            for (Class<?> c = type; c != null && c != base; c = c.getSuperclass()) {
                if (changed.contains(c.getName())) return false;
                if (OwnMethods.declaresAny(c, this::is)) return true;
            }
            return false;
        }

        private boolean is(OwnMethods.Sig m) {
            return !m.isStatic() && m.name().equals(name) && m.count() == arity;
        }

        private boolean find(Class<?> type) {
            Predicate<OwnMethods.Sig> own = this::is;
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                if (changed.contains(c.getName())) return true;
                if (OwnMethods.declaresAny(c, own)) return false;
            }
            return false;
        }
    }

    /** LivingEntity.getJumpPower: the changed speed in place of 1.12.2's 0.42; attributes, the block's factor and Jump Boost stay the game's. */
    public static float jumpPower(LivingEntity entity, float multiplier, float blockFactor, float power) {
        if (!(EntityBridge1122.wrap(entity) instanceof EntityLivingBase legacy) || !JUMP.of(legacy.getClass())) return power;
        return jumpPower(legacy.mcc$jumpUpwardsMotion(), multiplier, blockFactor, power);
    }

    static float jumpPower(float speed, float multiplier, float blockFactor, float power) {
        return speed == 0.42F ? power : power + (speed - 0.42F) * multiplier * blockFactor;
    }

    /** Whether a coremod changed the enchantability of any of the game's items. */
    public static boolean enchantabilityChanged() {
        return ENCHANTABILITY.any() || ENCHANTABILITY_STACK.any();
    }

    /** ItemStack.getEnchantmentValue, where the game rolls enchantments: the changed number of one of its own items. */
    public static int enchantability(ItemStack stack, int value) {
        if (stack.isEmpty()) return value;
        var legacy = Stacks1122.view(stack);
        Item item = legacy == null ? null : legacy.getItem();
        if (item == null || !ENCHANTABILITY.of(item.getClass()) && !ENCHANTABILITY_STACK.of(item.getClass())) return value;
        return item.getItemEnchantability(legacy);
    }

    /** Whether a coremod changed how many of itself a block of this class drops. */
    static boolean quantityChanged(Class<?> block) {
        return QUANTITY_STATE.of(block) || plainQuantityChanged(block);
    }

    /**
     * Whether Forge's number with the state, which asks the plain ones, comes to one a coremod changed: the table's number of the game's block does not stand
     * then. A block with such a method of its own (snow layers) never asks them.
     */
    public static boolean plainQuantityChanged(Class<?> block) {
        return (QUANTITY.of(block) || QUANTITY_BONUS.of(block)) && !QUANTITY_STATE.ownBelow(block, Block.class);
    }

    /** Listens for the places that are an event of the modern game; nothing without a changed getter. */
    static void register(net.neoforged.bus.api.IEventBus gameBus) {
        // first of all listeners: what the other mods do to the drops stands
        if (QUANTITY.any() || QUANTITY_BONUS.any() || QUANTITY_STATE.any()) {
            gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, BlockDropsEvent.class, CoremodGetters1122::onDrops);
        }
    }

    /** One of the game's blocks broke: as many of the item 1.12.2 names for it drop as the changed number says. Silk Touch and shears take the block itself. */
    static void onDrops(BlockDropsEvent event) {
        // a mod's block runs its own legacy drop code, which asks the changed getter already
        if (!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(event.getState().getBlock()).getNamespace().equals("minecraft")) return;
        IBlockState state = StatesBridge1122.toLegacy(event.getState());
        Block block = state == null ? null : state.getBlock();
        if (block == null || !quantityChanged(block.getClass())) return;
        ItemStack tool = event.getTool();
        if (tool.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHEARS_DIG)) return;
        var enchantments = event.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        if (tool.getEnchantmentLevel(enchantments.getOrThrow(Enchantments.SILK_TOUCH)) > 0) return;
        int fortune = tool.getEnchantmentLevel(enchantments.getOrThrow(Enchantments.FORTUNE));
        Random random = new Random(event.getLevel().getRandom().nextLong());
        Item item = block.getItemDropped(state, random, fortune);
        if (item == null) return;
        ItemStack one = Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item, 1, block.damageDropped(state)));
        if (one.isEmpty()) return;
        int count = Math.max(0, block.quantityDropped(state, fortune, random));
        event.getDrops().removeIf(e -> e.getItem().is(one.getItem()));
        var pos = event.getPos();
        for (; count > 0; count -= one.getMaxStackSize()) {
            var drop = new ItemEntity(event.getLevel(), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, one.copyWithCount(Math.min(count, one.getMaxStackSize())));
            drop.setDefaultPickUpDelay();
            event.getDrops().add(drop);
        }
    }
}
