package org.kylepitcock.legacyconnector.v1_12_2.entity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import org.kylepitcock.legacyconnector.core.Ids;
import org.kylepitcock.legacyconnector.core.registry.LegacyRegistrar;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.slf4j.LoggerFactory;

/**
 * Mods' 1.12.2 potions as modern mob effects. Each potion a mod registers gets a {@link LegacyEffect}: the modern game ticks it and calls
 * the legacy {@code isReady}/{@code performEffect}, instant ones {@code affectEntity}, and applies the attribute modifiers the potion
 * registered. (Before, mod potions had no modern effect: adding one to an entity did nothing.)
 */
public final class Effects1122 {
    private static final Map<Potion, Holder<MobEffect>> EFFECTS = new ConcurrentHashMap<>();

    private Effects1122() {}

    /** A potion was registered: makes and registers its modern effect (vanilla potions are the modern ones already). */
    public static void register(Potion potion) {
        if (potion == null || potion.getRegistryName() == null || EFFECTS.containsKey(potion)) return;
        var name = potion.getRegistryName();
        if ("minecraft".equals(name.getNamespace())) return;
        try {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Ids.modernModId(name.getNamespace()), Ids.normalizePath(name.getPath()).replace('/', '_'));
            LegacyEffect effect = new LegacyEffect(potion);
            if (effect.ownAttributes) listen();
            for (var e : potion.getAttributeModifierMap().entrySet()) {
                var attribute = e.getKey().mcc$modern();
                if (attribute == null) continue;
                var mod = e.getValue();
                var operation = switch (mod.getOperation()) {
                    case 1 -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
                    case 2 -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
                    default -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
                };
                effect.addAttributeModifier(attribute, ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "_" + mod.getID().toString().toLowerCase(java.util.Locale.ROOT)),
                        mod.getAmount(), operation);
            }
            MobEffect registered = LegacyRegistrar.register(BuiltInRegistries.MOB_EFFECT, id, effect);
            BuiltInRegistries.MOB_EFFECT.getHolder(BuiltInRegistries.MOB_EFFECT.getKey(registered)).ifPresent(h -> EFFECTS.put(potion, h));
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Potions").warn("Potion {} could not become a modern effect: {}", name, e.toString());
        }
    }

    /**
     * A registry override (Forge 1.12's ForgeRegistry): {@code replacement} was registered under the name of {@code original}. The modern
     * effect made for the original now runs the replacement; potions holding the original object still answer the same effect.
     */
    public static void adoptOverride(Potion original, Potion replacement) {
        var log = LoggerFactory.getLogger("LegacyConnector/Potions");
        Holder<MobEffect> holder = EFFECTS.get(original);
        if (holder == null || !(holder.value() instanceof LegacyEffect effect)) {
            log.info("Registry override: potion {} replaces {} under {}; the first had no modern effect, so it is registered as a new one",
                    replacement.getClass().getName(), original.getClass().getName(), replacement.getRegistryName());
            register(replacement);
            return;
        }
        effect.rebind(replacement);
        EFFECTS.put(replacement, holder);
        log.info("Registry override: {} now runs {} in place of {}", holder.unwrapKey().map(k -> k.location().toString()).orElse("?"),
                replacement.getClass().getName(), original.getClass().getName());
        if (original.isBadEffect() != replacement.isBadEffect() || original.isBeneficial() != replacement.isBeneficial()
                || original.getLiquidColor() != replacement.getLiquidColor() || !original.getAttributeModifierMap().equals(replacement.getAttributeModifierMap())) {
            log.warn("Registry override of potion {}: the modern effect was made for {}, so its category, colour and attribute modifiers stay the first's",
                    replacement.getRegistryName(), original.getClass().getName());
        }
    }

    /** A modern effect object (never registered) that runs {@code potion}: a swapped vanilla effect forwards its ticks to it. */
    public static MobEffect runner(Potion potion) {
        return new LegacyEffect(potion);
    }

    /** The modern effect of a mod potion, or null. */
    public static Holder<MobEffect> holder(Potion potion) {
        return potion == null ? null : EFFECTS.get(potion);
    }

    /** The modern effects made for mod potions (their client icons are drawn by EffectIcons1122). */
    public static java.util.List<MobEffect> all() {
        java.util.List<MobEffect> out = new java.util.ArrayList<>();
        for (Holder<MobEffect> h : EFFECTS.values()) out.add(h.value());
        return out;
    }

    /** The legacy potion of a modern effect made here, or null. */
    public static Potion legacy(MobEffect effect) {
        return effect instanceof LegacyEffect l ? l.potion : null;
    }

    /**
     * Whose attribute map is whose: the modern effect is told only the map when its attribute changes are added or removed, a 1.12 potion
     * the entity. NeoForge posts {@code MobEffectEvent.Added}, {@code Expired} and {@code Remove} with the entity just before the game
     * adds or removes an effect's changes, so those record the owner (weakly: the map belongs to the entity).
     */
    private static final java.util.Map<net.minecraft.world.entity.ai.attributes.AttributeMap, java.lang.ref.WeakReference<net.minecraft.world.entity.LivingEntity>> OWNERS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** Registers the listeners that record the owners of attribute maps (once, with the first legacy potion). */
    private static void listen() {
        if (listening) return;
        listening = true;
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.MobEffectEvent.Added e) -> own(e.getEntity(), e.getEffectInstance()));
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.MobEffectEvent.Expired e) -> own(e.getEntity(), e.getEffectInstance()));
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.MobEffectEvent.Remove e) -> own(e.getEntity(), e.getEffectInstance()));
    }

    private static boolean listening;

    private static void own(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.effect.MobEffectInstance instance) {
        if (entity == null || instance == null || !(instance.getEffect().value() instanceof LegacyEffect)) return;
        OWNERS.put(entity.getAttributes(), new java.lang.ref.WeakReference<>(entity));
    }

    static net.minecraft.world.entity.LivingEntity owner(net.minecraft.world.entity.ai.attributes.AttributeMap map) {
        var ref = OWNERS.get(map);
        return ref == null ? null : ref.get();
    }

    /** A modern effect that runs a legacy potion. */
    public static final class LegacyEffect extends MobEffect {
        /** Volatile: a registry override rebinds it ({@link #rebind}). */
        volatile Potion potion;

        /** The potion applies or removes its attribute changes itself (overrides 1.12's methods for them). */
        volatile boolean ownAttributes;

        /** A registry override put another potion under this effect's name: this effect now runs it. */
        void rebind(Potion replacement) {
            this.ownAttributes = ownsAttributes(replacement.getClass());
            this.potion = replacement;
            if (ownAttributes) listen();
        }

        LegacyEffect(Potion potion) {
            super(potion.isBadEffect() ? MobEffectCategory.HARMFUL : potion.isBeneficial() ? MobEffectCategory.BENEFICIAL : MobEffectCategory.NEUTRAL,
                    potion.getLiquidColor());
            this.potion = potion;
            this.ownAttributes = ownsAttributes(potion.getClass());
        }

        static boolean ownsAttributes(Class<?> cls) {
            return Hosts1122.overrides(cls, "applyAttributesModifiersToEntity", EntityLivingBase.class,
                    legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AbstractAttributeMap.class, int.class)
                    || Hosts1122.overrides(cls, "removeAttributesModifiersFromEntity", EntityLivingBase.class,
                    legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AbstractAttributeMap.class, int.class);
        }

        private static EntityLivingBase view(net.minecraft.world.entity.LivingEntity entity) {
            if (entity == null) return null;
            return EntityBridge1122.wrap(entity) instanceof EntityLivingBase l ? l : null;
        }

        @Override
        public boolean applyEffectTick(net.minecraft.world.entity.LivingEntity entity, int amplifier) {
            EntityLivingBase target = view(entity);
            if (target == null) return true;
            try {
                potion.performEffect(target, amplifier);
            } catch (RuntimeException | LinkageError e) {
                Hosts1122.failed(potion.getClass(), "performEffect", e);
            }
            return true;
        }

        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            try {
                return potion.isReady(duration, amplifier);
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }

        @Override
        public void applyInstantenousEffect(net.minecraft.world.entity.Entity source, net.minecraft.world.entity.Entity indirect,
                net.minecraft.world.entity.LivingEntity entity, int amplifier, double health) {
            EntityLivingBase target = view(entity);
            if (target == null) return;
            try {
                potion.affectEntity(EntityBridge1122.wrap(source), EntityBridge1122.wrap(indirect), target, amplifier, health);
            } catch (RuntimeException | LinkageError e) {
                Hosts1122.failed(potion.getClass(), "affectEntity", e);
            }
        }

        @Override
        public boolean isInstantenous() {
            return potion.isInstant();
        }

        /**
         * 1.12's applyAttributesModifiersToEntity. The changes the potion registered are this effect's own modifiers; a potion that
         * overrides the method (or its removal) applies them itself, as in 1.12 where nothing else did.
         */
        @Override
        public void addAttributeModifiers(net.minecraft.world.entity.ai.attributes.AttributeMap map, int amplifier) {
            if (!ownAttributes) {
                super.addAttributeModifiers(map, amplifier);
                return;
            }
            EntityLivingBase target = view(owner(map));
            if (target == null) return;
            try {
                potion.applyAttributesModifiersToEntity(target, target.getAttributeMap(), amplifier);
            } catch (RuntimeException | LinkageError e) {
                Hosts1122.failed(potion.getClass(), "applyAttributesModifiersToEntity", e);
            }
        }

        /** 1.12's removeAttributesModifiersFromEntity, with the amplifier the effect had. */
        @Override
        public void removeAttributeModifiers(net.minecraft.world.entity.ai.attributes.AttributeMap map) {
            if (!ownAttributes) {
                super.removeAttributeModifiers(map);
                return;
            }
            var owner = owner(map);
            EntityLivingBase target = view(owner);
            if (target == null) return;
            var holder = holder(potion);
            var active = holder == null ? null : owner.getEffect(holder);
            try {
                potion.removeAttributesModifiersFromEntity(target, target.getAttributeMap(), active == null ? 0 : active.getAmplifier());
            } catch (RuntimeException | LinkageError e) {
                Hosts1122.failed(potion.getClass(), "removeAttributesModifiersFromEntity", e);
            }
        }

        @Override
        public String getDescriptionId() {
            String name = potion.getName();
            return name == null || name.isEmpty() ? super.getDescriptionId() : name;
        }
    }
}
