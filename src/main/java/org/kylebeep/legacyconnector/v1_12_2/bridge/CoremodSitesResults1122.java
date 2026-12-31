package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Places of Minecraft 1.12.2's code where coremods change what a method answers, replayed at the 1.21 place: the enchantment levels of a stack
 * (NeoForge's {@link GetEnchantmentLevelEvent}, which every level the game asks for goes through), the brightness of the sun, the drag in water, both ends
 * of the elytra update, and a potion effect that started or changed ({@link MobEffectEvent.Added}). A no-op unless the loader listed a hook for the key.
 * Nothing here knows a mod.
 */
public final class CoremodSitesResults1122 {
    private CoremodSitesResults1122() {}

    private static final String MC = "net/minecraft/";
    private static final String HELPER = MC + "enchantment/EnchantmentHelper.";
    private static final String LIVING_BASE = MC + "entity/EntityLivingBase.";
    private static final Class<?> STACK = ItemStack.class;
    private static final Class<?> WORLD = World.class;
    private static final Class<?> LIVING = EntityLivingBase.class;

    /** EnchantmentHelper.getEnchantmentLevel, the answer. Values: the level, the enchantment, the stack. */
    public static final Site ENCHANTMENT_LEVEL = CoremodSites.site("enchantment level of a stack", new Class<?>[] {int.class, Enchantment.class, STACK},
            HELPER + "func_77506_a(Lnet/minecraft/enchantment/Enchantment;Lnet/minecraft/item/ItemStack;)I#tail").returns(int.class);
    /** The same method, first thing. Values: the enchantment, the stack. */
    public static final Site ENCHANTMENT_LEVEL_START = CoremodSites.site("enchantment level of a stack (start)", new Class<?>[] {Enchantment.class, STACK},
            HELPER + "func_77506_a(Lnet/minecraft/enchantment/Enchantment;Lnet/minecraft/item/ItemStack;)I#head").returns(void.class);
    private static final boolean LEVEL_LISTED = ENCHANTMENT_LEVEL.listed() || ENCHANTMENT_LEVEL_START.listed();

    /** Whether a coremod hooks how the level of an enchantment is asked. */
    public static boolean levelListed() {
        return LEVEL_LISTED;
    }

    private static boolean levelActive() {
        return LEVEL_LISTED && (ENCHANTMENT_LEVEL.active() || ENCHANTMENT_LEVEL_START.active());
    }

    /** EnchantmentHelper.getEnchantments, the answer. Values: the map, the stack. */
    public static final Site ENCHANTMENT_MAP = CoremodSites.site("enchantments of a stack", new Class<?>[] {Map.class, STACK},
            HELPER + "func_82781_a(Lnet/minecraft/item/ItemStack;)Ljava/util/Map;#tail").returns(Map.class);
    /** Forge's World.getSunBrightnessFactor, the answer (how dark the sky light counts). Values: the factor, the world. */
    public static final Site SUN_FACTOR = CoremodSites.site("sun brightness factor", new Class<?>[] {float.class, WORLD},
            MC + "world/World.getSunBrightnessFactor(F)F#tail").returns(float.class);
    /** Forge's World.getSunBrightnessBody, the answer (client). Values: the brightness, the world. */
    public static final Site SUN_BODY = CoremodSites.site("sun brightness (client)", new Class<?>[] {float.class, WORLD},
            MC + "world/World.getSunBrightnessBody(F)F#tail").returns(float.class);
    /** EntityLivingBase.getWaterSlowDown, the answer. Values: the share of the speed kept, the entity. */
    public static final Site WATER_SLOW_DOWN = CoremodSites.site("drag in water", new Class<?>[] {float.class, LIVING},
            LIVING_BASE + "func_189749_co()F#tail").returns(float.class);
    /** EntityLivingBase.updateElytra, first thing and at its end. Value: the entity. */
    public static final Site ELYTRA_START = CoremodSites.site("elytra update (start)", new Class<?>[] {LIVING}, LIVING_BASE + "func_184616_r()V#after:aload 0").returns(void.class);
    public static final Site ELYTRA_END = CoremodSites.site("elytra update (end)", new Class<?>[] {LIVING}, LIVING_BASE + "func_184616_r()V#tail").returns(void.class);
    /** EntityLivingBase.addPotionEffect, an effect the entity did not have. Values: the entity, the effect. */
    public static final Site EFFECT_NEW = CoremodSites.site("potion effect started", new Class<?>[] {LIVING, PotionEffect.class},
            LIVING_BASE + "func_70690_d(Lnet/minecraft/potion/PotionEffect;)V#after:invokevirtual net/minecraft/entity/EntityLivingBase.func_70670_a(Lnet/minecraft/potion/PotionEffect;)V")
            .returns(void.class);
    /** The same method, an effect it had. Values: the entity, the added effect, the entity's own effect with the added one combined into it. */
    public static final Site EFFECT_CHANGED = CoremodSites.site("potion effect changed", new Class<?>[] {LIVING, PotionEffect.class, PotionEffect.class},
            LIVING_BASE + "func_70690_d(Lnet/minecraft/potion/PotionEffect;)V#tail").returns(void.class);

    /** Wiring of the places that are an event of the modern game (called from {@link CoremodSitesMore1122#register}). */
    static void register(net.neoforged.bus.api.IEventBus gameBus) {
        if (LEVEL_LISTED || ENCHANTMENT_MAP.listed()) gameBus.addListener(CoremodSitesResults1122::levels);
        if (EFFECT_NEW.listed() || EFFECT_CHANGED.listed()) gameBus.addListener(CoremodSitesResults1122::effectAdded);
    }

    /**
     * Set while the hooks answer. A hook that asks for a level itself would come back here, and so would a modern mod that looks up enchantments to say
     * whether a stack can be damaged (Pastel's "indestructible"), which the conversion to a legacy stack asks.
     */
    private static final ThreadLocal<Boolean> ASKING = new ThreadLocal<>();

    private static Enchantment legacy(Holder<net.minecraft.world.item.enchantment.Enchantment> holder) {
        ResourceLocation id = holder.unwrapKey().map(ResourceKey::location).orElse(null);
        return Enchantments1122.byId(id);
    }

    static void levels(GetEnchantmentLevelEvent event) {
        if (ASKING.get() != null || event.getStack().isEmpty()) return;
        ASKING.set(Boolean.TRUE); // before the stack is converted, not only around the hooks
        try {
            answer(event);
        } finally {
            ASKING.remove();
        }
    }

    private static void answer(GetEnchantmentLevelEvent event) {
        var target = event.getTargetEnchant();
        if (target != null) {
            if (!levelActive()) return;
            Enchantment enchantment = legacy(target);
            if (enchantment == null) return;
            int level = event.getEnchantments().getLevel(target);
            ItemStack stack = stackForEnchantments(event);
            if (stack == null) return;
            int now = hookedLevel(level, enchantment, stack);
            if (now != level) event.getEnchantments().set(target, Math.max(0, now));
            return;
        }
        if (!ENCHANTMENT_MAP.listed() || !ENCHANTMENT_MAP.active()) return;
        Map<Enchantment, Integer> before = new LinkedHashMap<>();
        for (var holder : event.getEnchantments().keySet()) {
            Enchantment enchantment = legacy(holder);
            if (enchantment != null) before.put(enchantment, event.getEnchantments().getLevel(holder));
        }
        ItemStack stack = stackForEnchantments(event);
        if (stack == null) return;
        Map<Enchantment, Integer> after = hookedMap(new LinkedHashMap<>(before), stack);
        if (after.equals(before)) return;
        for (Enchantment enchantment : before.keySet()) if (!after.containsKey(enchantment)) set(event, enchantment, 0);
        after.forEach((enchantment, level) -> {
            if (enchantment != null && level != null && !level.equals(before.get(enchantment))) set(event, enchantment, Math.max(0, level));
        });
    }

    private static ItemStack stackForEnchantments(GetEnchantmentLevelEvent event) {
        var stack = event.getStack();
        try {
            return Stacks1122.fromModern(stack);
        } catch (RuntimeException | LinkageError error) {
            return LegacyCall.failed("1.12.2 enchantment hook stack conversion", stack.getItem(), error, null);
        }
    }

    private static void set(GetEnchantmentLevelEvent event, Enchantment enchantment, int level) {
        ResourceLocation id = Enchantments1122.idOf(enchantment);
        if (id == null) return;
        event.getLookup().get(ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, id)).ifPresent(holder -> event.getEnchantments().set(holder, level));
    }

    /** The shim's EnchantmentHelper.getEnchantmentLevel: the level after the hooks. */
    public static int legacyLevel(int level, Enchantment enchantment, ItemStack stack) {
        if (ASKING.get() != null || !levelActive()) return level;
        ASKING.set(Boolean.TRUE);
        try {
            return hookedLevel(level, enchantment, stack);
        } finally {
            ASKING.remove();
        }
    }

    private static int hookedLevel(int level, Enchantment enchantment, ItemStack stack) {
        if (ENCHANTMENT_LEVEL_START.listed() && ENCHANTMENT_LEVEL_START.active()) ENCHANTMENT_LEVEL_START.fire(enchantment, stack);
        if (!ENCHANTMENT_LEVEL.listed() || !ENCHANTMENT_LEVEL.active()) return level;
        return ENCHANTMENT_LEVEL.modify(0, level, enchantment, stack) instanceof Number n ? n.intValue() : level;
    }

    /** The shim's EnchantmentHelper.getEnchantments: the map after the hooks. */
    public static Map<Enchantment, Integer> legacyMap(Map<Enchantment, Integer> map, ItemStack stack) {
        if (ASKING.get() != null || !ENCHANTMENT_MAP.listed() || !ENCHANTMENT_MAP.active()) return map;
        ASKING.set(Boolean.TRUE);
        try {
            return hookedMap(map, stack);
        } finally {
            ASKING.remove();
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<Enchantment, Integer> hookedMap(Map<Enchantment, Integer> map, ItemStack stack) {
        return ENCHANTMENT_MAP.modify(0, map, stack) instanceof Map<?, ?> m ? (Map<Enchantment, Integer>) m : map;
    }

    private static void effectAdded(MobEffectEvent.Added event) {
        MobEffectInstance old = event.getOldEffectInstance(), added = event.getEffectInstance();
        Site site = old == null ? EFFECT_NEW : EFFECT_CHANGED;
        if (added == null || !site.listed() || !site.active() || !(EntityBridge1122.wrap(event.getEntity()) instanceof EntityLivingBase living)) return;
        PotionEffect effect = PotionEffect.mcc$fromModern(added);
        if (effect == null) return;
        if (old == null) {
            site.fire(living, effect);
            return;
        }
        MobEffectInstance combined = new MobEffectInstance(old);
        combined.update(added);
        site.fire(living, effect, PotionEffect.mcc$fromModern(combined));
    }

    /** {@code Level.updateSkyBrightness}: how much the sky light is darkened (0 to 11) after the hooks. */
    public static int skyDarken(Level level, int darken) {
        if (!SUN_FACTOR.active()) return darken;
        float factor = 1.0F - darken / 11.0F;
        float now = SUN_FACTOR.modify(0, factor, WorldBridge1122.wrap(level)) instanceof Number n ? n.floatValue() : factor;
        return now == factor ? darken : Math.clamp((int) ((1.0F - now) * 11.0F), 0, 11);
    }

    /** {@code ClientLevel.getSkyDarken}: the brightness after the hooks. */
    public static float sunBody(Level level, float brightness) {
        return SUN_BODY.active() && SUN_BODY.modify(0, brightness, WorldBridge1122.wrap(level)) instanceof Number n ? n.floatValue() : brightness;
    }

    /** {@code LivingEntity.getWaterSlowDown}: the answer after the hooks. */
    public static float waterSlowDown(LivingEntity entity, float value) {
        if (!WATER_SLOW_DOWN.active() || !(EntityBridge1122.wrap(entity) instanceof EntityLivingBase living)) return value;
        return WATER_SLOW_DOWN.modify(0, value, living) instanceof Number n ? n.floatValue() : value;
    }
}
