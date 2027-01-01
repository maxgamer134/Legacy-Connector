package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.common.brewing.IBrewingRecipe;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import org.kylebeep.legacyconnector.core.data.CompatComponents;
import org.kylebeep.legacyconnector.core.pack.GeneratedTranslations;
import org.slf4j.LoggerFactory;

/**
 * 1.7.10 brewing in the modern brewing stand. 1.7.10 potions are a 15-bit value that ingredients change through their
 * {@code Item.getPotionEffect} expression ({@link PotionHelper#applyIngredient}); the effects follow from the value and
 * {@code PotionHelper.potionRequirements}, where mods add their own potions. One brewing recipe runs that: a modern potion
 * becomes its 1.7.10 value, a mod ingredient (or any ingredient on a potion made this way) changes it as in 1.7.10, and the
 * result is the vanilla potion with those effects or, for mod effects, a potion that keeps its 1.7.10 value. Vanilla
 * ingredients on vanilla potions stay with the modern mixes.
 */
public final class Brewing1710 {
    /** Where older versions of the layer kept the value of a potion the game has none like. */
    private static final String TAG = "legacyconnector:potion";
    private static final int SPLASH = 16384;
    /** Set by every ingredient that gives an effect; gunpowder takes it away again when it makes the potion a splash potion ({@code +14&13-13}). */
    private static final int DRINKABLE = 8192;
    /** Brewed 1.7.10 values of the vanilla potions (without the splash bit). */
    private static final Map<Integer, Holder<Potion>> VANILLA = new HashMap<>();
    private static final Map<Holder<Potion>, Integer> VALUE = new HashMap<>();
    private static boolean listening;

    private Brewing1710() {}

    private static void put(int value, Holder<Potion> potion) {
        VANILLA.put(value, potion);
        VALUE.putIfAbsent(potion, value);
    }

    static {
        put(0, Potions.WATER);
        put(16, Potions.AWKWARD);
        put(32, Potions.THICK);
        put(8192, Potions.MUNDANE);
        put(64, Potions.MUNDANE);
        put(8193, Potions.REGENERATION);
        put(8257, Potions.LONG_REGENERATION);
        put(8225, Potions.STRONG_REGENERATION);
        put(8194, Potions.SWIFTNESS);
        put(8258, Potions.LONG_SWIFTNESS);
        put(8226, Potions.STRONG_SWIFTNESS);
        put(8195, Potions.FIRE_RESISTANCE);
        put(8259, Potions.LONG_FIRE_RESISTANCE);
        put(8196, Potions.POISON);
        put(8260, Potions.LONG_POISON);
        put(8228, Potions.STRONG_POISON);
        put(8197, Potions.HEALING);
        put(8229, Potions.STRONG_HEALING);
        put(8198, Potions.NIGHT_VISION);
        put(8262, Potions.LONG_NIGHT_VISION);
        put(8200, Potions.WEAKNESS);
        put(8264, Potions.LONG_WEAKNESS);
        put(8201, Potions.STRENGTH);
        put(8265, Potions.LONG_STRENGTH);
        put(8233, Potions.STRONG_STRENGTH);
        put(8202, Potions.SLOWNESS);
        put(8266, Potions.LONG_SLOWNESS);
        put(8204, Potions.HARMING);
        put(8236, Potions.STRONG_HARMING);
        put(8205, Potions.WATER_BREATHING);
        put(8269, Potions.LONG_WATER_BREATHING);
        put(8206, Potions.INVISIBILITY);
        put(8270, Potions.LONG_INVISIBILITY);
    }

    /** Installed once 1.7.10 mods are loaded (the event fires on every server start and data reload). */
    public static synchronized void ensureListener() {
        if (listening) return;
        listening = true;
        GeneratedTranslations.put("en_us", "legacyconnector.potion_of", "Potion of %s");
        GeneratedTranslations.put("en_us", "legacyconnector.splash_potion_of", "Splash Potion of %s");
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(RegisterBrewingRecipesEvent.class, e -> e.getBuilder().addRecipe(new LegacyBrewing()));
    }

    /**
     * What 1.7.10 called a potion after its first effect ({@code potion.<effect>.postfix}), by the effect's number: the game's own name where it still has a
     * potion of that effect, else the English text of 1.7.10.
     */
    private static final String[] NAMES = {null, "swiftness", "slowness", "Haste", "Dullness", "strength", "healing", "harming", "leaping", "Nausea", "regeneration",
            "Resistance", "fire_resistance", "water_breathing", "invisibility", "Blindness", "night_vision", "Hunger", "weakness", "poison", "Decay", "Health Boost",
            "Absorption", "Saturation"};

    private static Component name(int effect, Holder<MobEffect> modern, boolean splash) {
        String name = effect > 0 && effect < NAMES.length ? NAMES[effect] : null;
        if (name != null && Character.isLowerCase(name.charAt(0))) return Component.translatable((splash ? "item.minecraft.splash_potion" : "item.minecraft.potion") + ".effect." + name);
        return Component.translatable(splash ? "legacyconnector.splash_potion_of" : "legacyconnector.potion_of", name != null ? name : modern.value().getDisplayName());
    }

    /** The damage a potion with effects of its own had, or -1: the bottle a mod put {@code CustomPotionEffects} on. */
    static int damageOf(ItemStack stack) {
        int value = valueOf(stack);
        if (value >= 0) return value;
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null || contents.potion().isEmpty() || contents.customEffects().isEmpty()) return -1;
        ItemStack bottle = new ItemStack(stack.getItem());
        bottle.set(DataComponents.POTION_CONTENTS, new PotionContents(contents.potion().get()));
        return valueOf(bottle);
    }

    /**
     * Gives a potion {@code CustomPotionEffects}. In 1.7.10 they were all it did, whatever its damage said (since 1.9 they come on top of the bottle's own
     * effect); the damage still gave the liquid its colour, and the first effect the name. A water bottle stays one by name.
     */
    static void customEffects(ItemStack stack, List<MobEffectInstance> effects) {
        int value = damageOf(stack);
        if (value < 0) {
            PotionContents old = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(old.potion(), old.customColor(), effects));
            return;
        }
        Optional<Integer> colour = Optional.of(0xFF000000 | PotionHelper.func_77915_a(value, false));
        if (value == 0) {
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.of(Potions.WATER), colour, effects));
            return;
        }
        boolean splash = stack.is(Items.SPLASH_POTION);
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), colour, effects));
        stack.set(CompatComponents.legacyMeta(), value);
        int first = effects.isEmpty() ? -1 : PotionBridge.idOf(effects.get(0).getEffect());
        stack.set(DataComponents.ITEM_NAME, effects.isEmpty() ? Component.translatable(splash ? "item.minecraft.splash_potion" : "item.minecraft.potion")
                : name(first, effects.get(0).getEffect(), splash));
    }

    /** Takes a potion's {@code CustomPotionEffects} away: it is what its damage says again. */
    static void withoutCustomEffects(ItemStack stack) {
        int value = damageOf(stack);
        PotionContents old = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        if (value < 0) {
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(old.potion(), old.customColor(), List.of()));
            return;
        }
        ItemStack plain = stackOf(value);
        for (var type : List.of(DataComponents.POTION_CONTENTS, DataComponents.ITEM_NAME, CompatComponents.legacyMeta())) copy(plain, stack, type);
    }

    private static <T> void copy(ItemStack from, ItemStack to, net.minecraft.core.component.DataComponentType<T> type) {
        T value = from.get(type);
        if (value == null) to.remove(type);
        else to.set(type, value);
    }

    /** The 1.7.10 value of a modern potion stack, or -1. */
    static int valueOf(ItemStack stack) {
        boolean splash = stack.is(Items.SPLASH_POTION);
        if (!splash && !stack.is(Items.POTION)) return -1;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        // read in place (copyTag copied the whole tag to read one number; this runs for every potion stack's tag check)
        if (data != null && data.contains(TAG)) return data.getUnsafe().getInt(TAG);
        Integer kept = stack.get(CompatComponents.legacyMeta());
        if (kept != null && kept != Short.MAX_VALUE) return kept;
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null || contents.potion().isEmpty() || !contents.customEffects().isEmpty()) return -1;
        Integer value = VALUE.get(contents.potion().get());
        return value == null ? -1 : splash ? value & ~DRINKABLE | SPLASH : value;
    }

    /** Effects of a 1.7.10 value as comparable text (id, amplifier, duration), or null for none. */
    private static String signature(int value) {
        List<?> effects = PotionHelper.getPotionEffects(value, false);
        if (effects == null || effects.isEmpty()) return null;
        List<String> parts = new ArrayList<>();
        for (Object o : effects) {
            PotionEffect e = (PotionEffect) o;
            parts.add(e.getPotionID() + ":" + e.getAmplifier() + ":" + e.getDuration());
        }
        parts.sort(null);
        return String.join(",", parts);
    }

    /** The modern stack for a 1.7.10 value. */
    public static ItemStack stackOf(int value) {
        boolean splash = (value & SPLASH) != 0;
        int plain = value & ~SPLASH;
        ItemStack stack = new ItemStack(splash ? Items.SPLASH_POTION : Items.POTION);
        // no splash water in 1.7.10: a splash potion without any other bit was brewed from the mundane one
        Holder<Potion> vanilla = value == SPLASH ? Potions.MUNDANE : VANILLA.get(plain);
        // only needed when the value is not a vanilla potion itself (it reads every potion's requirements)
        String signature = vanilla == null ? signature(plain) : null;
        if (vanilla == null) {
            for (var e : VANILLA.entrySet()) {
                if (java.util.Objects.equals(signature, signature(e.getKey())) && (signature != null || (e.getKey() & 63) == (plain & 63))) {
                    vanilla = e.getValue();
                    break;
                }
            }
        }
        if (vanilla == null && signature == null) {
            int base = plain & 63;
            vanilla = plain == 0 ? Potions.WATER : base == 16 ? Potions.AWKWARD : base == 32 ? Potions.THICK : Potions.MUNDANE;
        }
        if (vanilla != null) {
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(vanilla));
            return stack;
        }
        List<MobEffectInstance> effects = new ArrayList<>();
        Component name = null;
        for (Object o : PotionHelper.getPotionEffects(value, false)) {
            PotionEffect e = (PotionEffect) o;
            Holder<MobEffect> effect = PotionBridge.effectOrNull(e.getPotionID());
            if (effect == null) continue;
            effects.add(new MobEffectInstance(effect, org.kylebeep.legacyconnector.core.EndlessEffects.toModern(e.getDuration()), e.getAmplifier()));
            if (name == null) name = name(e.getPotionID(), effect, splash);
        }
        if (effects.isEmpty()) {
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.MUNDANE));
            return stack;
        }
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(0xFF000000 | PotionHelper.func_77915_a(value, false)), effects));
        stack.set(CompatComponents.legacyMeta(), value); // not in the custom data: that is the mod's tag, which it can replace
        stack.set(DataComponents.ITEM_NAME, name);
        return stack;
    }

    /** The potion with another damage value, as {@code setItemDamage} left it: its tag stays, and with it its name and the effects of its own. */
    static ItemStack withValue(ItemStack stack, int value) {
        List<MobEffectInstance> own = hasCustomEffects(stack) ? stack.get(DataComponents.POTION_CONTENTS).customEffects() : List.of();
        ItemStack bottle = stackOf(value), out = stack.transmuteCopy(bottle.getItem(), stack.getCount());
        CustomData data = out.get(DataComponents.CUSTOM_DATA);
        if (data != null && data.contains(TAG)) CustomData.update(DataComponents.CUSTOM_DATA, out, tag -> tag.remove(TAG));
        for (var type : List.of(DataComponents.POTION_CONTENTS, DataComponents.ITEM_NAME, CompatComponents.legacyMeta())) copy(bottle, out, type);
        if (!own.isEmpty()) customEffects(out, own);
        return out;
    }

    /**
     * Whether 1.7.10's brewing stand changed a potion of one damage into the other ({@code TileEntityBrewingStand.canBrew} and {@code brewPotions}): the
     * effects must change and not go away (nothing is needed of a water bottle), or the potion becomes one to throw. Effects a stack has of its own do not count.
     */
    static boolean brews(int from, int to) {
        if (from == to) return false;
        String before = signature(from), after = signature(to);
        if (before == null ? from <= 0 || after != null : after != null && !before.equals(after)) return true;
        return (from & SPLASH) == 0 && (to & SPLASH) != 0;
    }

    /** Whether the potion has effects of its own ({@code CustomPotionEffects}) and not only those of its damage. */
    private static boolean hasCustomEffects(ItemStack stack) {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        return contents != null && !contents.customEffects().isEmpty() && !ComponentCarrier.expressedByDamage(stack, contents);
    }

    /** What the brewing stand makes of a potion with an ingredient, or the empty stack when it leaves it (or leaves it to the game). */
    static ItemStack brew(ItemStack input, ItemStack ingredient) {
        return LegacyBrewing.brewed(input, ingredient);
    }

    private static final class LegacyBrewing implements IBrewingRecipe {
        @Override
        public boolean isInput(ItemStack input) {
            return damageOf(input) >= 0;
        }

        @Override
        public boolean isIngredient(ItemStack ingredient) {
            if (ingredient.isEmpty() || BuiltInRegistries.ITEM.getKey(ingredient.getItem()).getNamespace().equals("minecraft")) return false;
            return expression(ingredient) != null;
        }

        /** The ingredient's 1.7.10 effect expression, or null. */
        private static String expression(ItemStack ingredient) {
            // the pufferfish was a subtype of 1.7.10's fish item, which answered by metadata
            if (ingredient.is(Items.PUFFERFISH)) return PotionHelper.field_151423_m;
            try {
                var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(ingredient);
                Item item = view == null ? null : view.getItem();
                return item != null && item.isPotionIngredient(view) ? item.getPotionEffect(view) : null;
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        }

        @Override
        public ItemStack getOutput(ItemStack input, ItemStack ingredient) {
            return brewed(input, ingredient);
        }

        static ItemStack brewed(ItemStack input, ItemStack ingredient) {
            if (ingredient.isEmpty()) return ItemStack.EMPTY;
            boolean modIngredient = !BuiltInRegistries.ITEM.getKey(ingredient.getItem()).getNamespace().equals("minecraft");
            CustomData data = input.get(DataComponents.CUSTOM_DATA);
            boolean legacyPotion = data != null && data.contains(TAG) || input.has(CompatComponents.legacyMeta()) || hasCustomEffects(input);
            if (!modIngredient && !legacyPotion) return ItemStack.EMPTY; // vanilla on vanilla: the modern mixes
            int from = damageOf(input);
            String expression = expression(ingredient);
            if (from < 0 || expression == null) return ItemStack.EMPTY;
            try {
                int to = PotionHelper.applyIngredient(from, expression);
                return brews(from, to) ? withValue(input, to) : ItemStack.EMPTY;
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/Brewing").warn("Legacy brewing failed for {} on {}: {}", ingredient, input, e.toString());
                return ItemStack.EMPTY;
            }
        }
    }
}
