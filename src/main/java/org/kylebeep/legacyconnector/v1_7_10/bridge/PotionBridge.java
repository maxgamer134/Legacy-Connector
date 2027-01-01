package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.BaseAttributeMap;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Legacy numeric potion ids <-> modern mob effects. Mod potions become modern effects driven by the legacy class. */
public final class PotionBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Potions");
    private static final java.util.List<Holder<MobEffect>> BY_ID = java.util.Arrays.asList(
            null, MobEffects.MOVEMENT_SPEED, MobEffects.MOVEMENT_SLOWDOWN, MobEffects.DIG_SPEED, MobEffects.DIG_SLOWDOWN, MobEffects.DAMAGE_BOOST,
            MobEffects.HEAL, MobEffects.HARM, MobEffects.JUMP, MobEffects.CONFUSION, MobEffects.REGENERATION, MobEffects.DAMAGE_RESISTANCE,
            MobEffects.FIRE_RESISTANCE, MobEffects.WATER_BREATHING, MobEffects.INVISIBILITY, MobEffects.BLINDNESS, MobEffects.NIGHT_VISION,
            MobEffects.HUNGER, MobEffects.WEAKNESS, MobEffects.POISON, MobEffects.WITHER, MobEffects.HEALTH_BOOST, MobEffects.ABSORPTION,
            MobEffects.SATURATION);
    private static final Map<Integer, Holder<MobEffect>> CUSTOM = new ConcurrentHashMap<>();

    private PotionBridge() {}

    /**
     * The 1.7.10 id of a modern effect, giving one no 1.7.10 mod made (another legacy version's mod potion that 1.7.10 code is handed, e.g. a
     * 1.12.2 add-on's brew of a 1.7.10 mod) a stand-in potion ({@link Potion#mcc$standIn}) bound to that same effect.
     */
    public static int standInId(Holder<MobEffect> effect) {
        int id = idOf(effect);
        if (id >= 0) return id;
        synchronized (CUSTOM) {
            id = idOf(effect);
            if (id >= 0) return id;
            Potion p = Potion.mcc$standIn(effect.value());
            synchronized (PENDING) {
                PENDING.remove(p.id); // its effect exists: nothing to register
            }
            CUSTOM.put(p.id, effect);
            return p.id;
        }
    }

    public static boolean isVanilla(int id) {
        return id > 0 && id < BY_ID.size();
    }

    /** A mod potion constructed but not registered yet (it waits for its name), with the mod that constructed it. */
    private record Pending(Potion potion, String namespace, String legacyModId) {}

    private static final Map<Integer, Pending> PENDING = new java.util.LinkedHashMap<>();

    /**
     * Called from the legacy Potion constructor for every non-vanilla id. The effect is registered once the potion has its name
     * ({@link #named}, the {@code setPotionName} a mod chains right after the constructor), so its id is readable ({@code
     * rotarycraft:frozen_solid}); a potion asked for before (by id) or never named in its mod's phase registers by number.
     */
    public static void registerLegacy(Potion potion) {
        LegacyModContainer1710 owner = LegacyModContainer1710.active();
        synchronized (PENDING) {
            PENDING.put(potion.id, new Pending(potion, owner == null ? "legacyconnector" : owner.record().modernId,
                    owner == null ? null : owner.record().contentId));
        }
    }

    /** The potion got its name (setPotionName): register it now. */
    public static void named(Potion potion) {
        if (!isVanilla(potion.id)) ensure(potion.id);
    }

    /** Registers every potion still waiting for a name (after each mod's lifecycle phase, before the registries freeze). */
    public static void flush() {
        java.util.List<Integer> ids;
        synchronized (PENDING) {
            ids = new java.util.ArrayList<>(PENDING.keySet());
        }
        org.kylebeep.legacyconnector.core.LoadSteps.each(ids, "the potion with the number", id -> null, PotionBridge::ensure);
    }

    private static void ensure(int potionId) {
        Pending p;
        synchronized (PENDING) {
            p = PENDING.remove(potionId);
        }
        if (p != null) register(p);
    }

    private static void register(Pending p) {
        Potion potion = p.potion();
        var kind = org.kylebeep.legacyconnector.core.NameMappings.Kind.EFFECT;
        // <mod>:legacy_potion_<id>, the id earlier versions used: the alias of every other id, so saved effects keep resolving
        ResourceLocation numbered = ResourceLocation.fromNamespaceAndPath(p.namespace(), "legacy_potion_" + potion.id);
        ResourceLocation id;
        if (org.kylebeep.legacyconnector.core.NameMappings.name(kind, p.legacyModId(), p.namespace(), potion.id) != null) {
            // a mapping list names it (effects.names)
            id = org.kylebeep.legacyconnector.core.NameMappings.mapped(kind, numbered, p.legacyModId(), potion.id);
        } else {
            ResourceLocation readable = readableId(p.namespace(), potion);
            id = readable != null && !BuiltInRegistries.MOB_EFFECT.containsKey(readable) ? readable : numbered;
            org.kylebeep.legacyconnector.core.NameMappings.record(kind, p.namespace(), potion.id, id, id == numbered ? "derived" : "name");
        }
        try {
            MobEffect effect = LegacyRegistrar.register(BuiltInRegistries.MOB_EFFECT, id, new LegacyMobEffect(potion));
            BlockBridge.aliasRenamed(BuiltInRegistries.MOB_EFFECT, numbered, id);
            CUSTOM.put(potion.id, BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect));
        } catch (RuntimeException e) {
            LOG.warn("Could not register legacy potion {} ({}) as a modern effect: {}", potion.id, potion.getClass().getName(), e.toString());
        }
    }

    /**
     * The id a mod potion's own name gives it: the 1.8-style name's path, else its name key without {@code potion.}, in snake case
     * ({@code potion.warpWard} -> {@code <mod>:warp_ward}); null when it has none or it is a vanilla key ({@code potion.saturation}).
     */
    static ResourceLocation readableId(String namespace, Potion potion) {
        var named = potion.mcc$getResourceName();
        String raw = named != null ? named.getResourcePath() : potion.getName();
        if (raw == null || raw.isBlank()) return null;
        if (named == null && VANILLA_KEYS.contains(raw)) return null;
        String path = org.kylebeep.legacyconnector.core.NameMappings.readablePath(raw, "potion.");
        if (path != null && path.startsWith("legacy_potion_")) path = null;
        return path == null ? null : ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    /** The 1.7.10 vanilla potions' name keys: a mod potion reusing one is named by number (its own effect is not the vanilla one). */
    private static final java.util.Set<String> VANILLA_KEYS = java.util.Set.of("potion.moveSpeed", "potion.moveSlowdown", "potion.digSpeed",
            "potion.digSlowDown", "potion.damageBoost", "potion.heal", "potion.harm", "potion.jump", "potion.confusion", "potion.regeneration",
            "potion.resistance", "potion.fireResistance", "potion.waterBreathing", "potion.invisibility", "potion.blindness", "potion.nightVision",
            "potion.hunger", "potion.weakness", "potion.poison", "potion.wither", "potion.healthBoost", "potion.absorption", "potion.saturation");

    public static Holder<MobEffect> effect(int id) {
        if (isVanilla(id)) return BY_ID.get(id);
        ensure(id);
        Holder<MobEffect> h = CUSTOM.get(id);
        if (h == null) throw new IllegalArgumentException("Unknown legacy potion id " + id);
        return h;
    }

    public static Holder<MobEffect> effectOrNull(int id) {
        if (isVanilla(id)) return BY_ID.get(id);
        ensure(id);
        return CUSTOM.get(id);
    }

    /** The modern effects of mod potions (the client draws their icons, see LegacyEffectIcons). */
    public static java.util.List<MobEffect> legacyEffects() {
        flush();
        java.util.List<MobEffect> out = new java.util.ArrayList<>();
        for (Holder<MobEffect> h : CUSTOM.values()) out.add(h.value());
        return out;
    }

    /** The legacy potion behind a modern effect of a mod potion, or null. */
    public static Potion legacyOf(MobEffect effect) {
        return effect instanceof LegacyMobEffect l ? l.potion : null;
    }

    /** The modern effect of a vanilla potion whose 1.7.10 status icon had this index, or null. */
    public static Holder<MobEffect> vanillaWithIcon(int iconIndex) {
        for (int i = 1; i < BY_ID.size(); i++) {
            Potion p = Potion.potionTypes[i];
            if (p != null && p.getStatusIconIndex() == iconIndex) return BY_ID.get(i);
        }
        return null;
    }

    /** Legacy id of a modern effect, or -1. */
    public static int idOf(Holder<MobEffect> effect) {
        for (int i = 1; i < BY_ID.size(); i++) if (BY_ID.get(i).equals(effect)) return i;
        flush();
        for (var e : CUSTOM.entrySet()) if (e.getValue().equals(effect)) return e.getKey();
        return -1;
    }

    public static boolean isActive(LivingEntity entity, int id) {
        Holder<MobEffect> h = effectOrNull(id);
        return h != null && entity.hasEffect(h);
    }

    public static void remove(LivingEntity entity, int id) {
        Holder<MobEffect> h = effectOrNull(id);
        if (h != null) entity.removeEffect(h);
    }

    /** A mod potion's attribute modifier on a vanilla attribute, applied by its modern effect while active (amount x (amplifier + 1)). */
    public static void addModifier(Potion potion, legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.IAttribute attribute,
            legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier modifier) {
        ensure(potion.id);
        Holder<MobEffect> effect = CUSTOM.get(potion.id);
        var target = legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.mcc$modern(attribute);
        if (effect == null || target == null) return;
        var op = switch (modifier.getOperation()) {
            case 1 -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            case 2 -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            default -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
        };
        ResourceLocation key = ResourceLocation.fromNamespaceAndPath("legacyconnector", "potion_" + potion.id + "_" + modifier.getID());
        try {
            effect.value().addAttributeModifier(target, key, modifier.getAmount(), op);
        } catch (RuntimeException e) {
            LOG.debug("Could not add attribute modifier of legacy potion {}", potion, e);
        }
    }

    /**
     * Whose attribute map is whose: the modern effect is told only the map, a 1.7.10 potion the entity. NeoForge posts
     * {@code MobEffectEvent.Added}, {@code Expired} and {@code Remove} with the entity just before the game changes the attributes.
     */
    private static final Map<AttributeMap, Owner> OWNERS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * The entity, and the amplifier each potion's changes on it have: the game takes an effect off the entity before it asks for the removal of its changes.
     * Written when the changes go on (a weaker dose that is refused changes nothing), and before an expiry or removal (an effect read from a save).
     */
    private record Owner(java.lang.ref.WeakReference<LivingEntity> entity, Map<MobEffect, Integer> amplifiers) {}

    private static boolean listening;

    private static synchronized void listen() {
        if (listening) return;
        listening = true;
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, (MobEffectEvent.Added e) -> own(e.getEntity(), e.getEffectInstance(), false));
        bus.addListener(EventPriority.LOWEST, (MobEffectEvent.Expired e) -> own(e.getEntity(), e.getEffectInstance(), true));
        bus.addListener(EventPriority.LOWEST, (MobEffectEvent.Remove e) -> own(e.getEntity(), e.getEffectInstance(), true));
    }

    private static void own(LivingEntity entity, net.minecraft.world.effect.MobEffectInstance instance, boolean leaving) {
        if (entity != null && instance != null && instance.getEffect().value() instanceof LegacyMobEffect) {
            record(entity.getAttributes(), entity, instance, leaving);
        }
    }

    static void record(AttributeMap attributes, LivingEntity entity, net.minecraft.world.effect.MobEffectInstance instance, boolean leaving) {
        Owner owner = OWNERS.computeIfAbsent(attributes,
                map -> new Owner(new java.lang.ref.WeakReference<>(entity), new java.util.concurrent.ConcurrentHashMap<>()));
        if (leaving) owner.amplifiers().put(instance.getEffect().value(), instance.getAmplifier());
    }

    /** The amplifier the removal of the effect's changes is told; 0 when none was seen. */
    static int amplifierAtRemoval(AttributeMap attributes, MobEffect effect) {
        Owner owner = OWNERS.get(attributes);
        return owner == null ? 0 : owner.amplifiers().getOrDefault(effect, 0);
    }

    private static LivingEntity owner(AttributeMap map) {
        Owner owner = OWNERS.get(map);
        return owner == null ? null : owner.entity().get();
    }

    /** A legacy mod potion as a modern effect: ticking defers to the legacy isReady/performEffect. */
    static final class LegacyMobEffect extends MobEffect implements org.kylebeep.legacyconnector.core.EndlessEffects.OldPotion {
        private final Potion potion;

        /** The potion applies or removes its attribute changes itself (overrides 1.7.10's methods for them). */
        private final boolean ownAttributes;

        /** The potion has its own instant effect ({@code affectEntity}). */
        private final boolean ownInstant;

        LegacyMobEffect(Potion potion) {
            super(potion.isBadEffect() ? MobEffectCategory.HARMFUL : MobEffectCategory.BENEFICIAL, potion.getLiquidColor());
            this.potion = potion;
            Class<?> cls = potion.getClass();
            this.ownAttributes = LegacyHosts.overrides(cls, "applyAttributesModifiersToEntity", EntityLivingBase.class, BaseAttributeMap.class, int.class)
                    || LegacyHosts.overrides(cls, "removeAttributesModifiersFromEntity", EntityLivingBase.class, BaseAttributeMap.class, int.class);
            this.ownInstant = LegacyHosts.overrides(cls, "affectEntity", EntityLivingBase.class, EntityLivingBase.class, int.class, double.class);
            if (ownAttributes) listen();
        }

        /**
         * 1.7.10's {@code EntityPotion} handed instant effects to {@code affectEntity} (thrower, target); drinking ran {@code performEffect},
         * which is the game's default here.
         */
        @Override
        public void applyInstantenousEffect(net.minecraft.world.entity.Entity source, net.minecraft.world.entity.Entity indirect, LivingEntity entity,
                int amplifier, double health) {
            if (!ownInstant || source == entity) {
                super.applyInstantenousEffect(source, indirect, entity, amplifier, health);
                return;
            }
            try {
                if (!(EntityBridge.wrap(entity) instanceof EntityLivingBase target)) return;
                var thrower = EntityBridge.wrap(indirect != null ? indirect : source) instanceof EntityLivingBase living ? living : null;
                potion.affectEntity(thrower, target, amplifier, health);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Legacy potion {} failed", potion, e);
            }
        }

        /**
         * 1.7.10's {@code applyAttributesModifiersToEntity}. The changes the potion registered are this effect's own modifiers; a potion that
         * overrides the method (or its removal) applies them itself, as in 1.7.10 where nothing else did.
         */
        @Override
        public void addAttributeModifiers(AttributeMap map, int amplifier) {
            if (!ownAttributes) {
                super.addAttributeModifiers(map, amplifier);
                return;
            }
            try {
                if (!(EntityBridge.wrap(owner(map)) instanceof EntityLivingBase target)) return;
                OWNERS.get(map).amplifiers().put(this, amplifier);
                potion.applyAttributesModifiersToEntity(target, target.getAttributeMap(), amplifier);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Legacy potion {} failed", potion, e);
            }
        }

        /** 1.7.10's {@code removeAttributesModifiersFromEntity}, with the amplifier the effect had. */
        @Override
        public void removeAttributeModifiers(AttributeMap map) {
            if (!ownAttributes) {
                super.removeAttributeModifiers(map);
                return;
            }
            try {
                if (!(EntityBridge.wrap(owner(map)) instanceof EntityLivingBase target)) return;
                potion.removeAttributesModifiersFromEntity(target, target.getAttributeMap(), amplifierAtRemoval(map, this));
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Legacy potion {} failed", potion, e);
            }
        }

        /** Asked each time, as 1.7.10 did: a potion may cycle its colour. */
        @Override
        public int getColor() {
            try {
                return potion.getLiquidColor();
            } catch (RuntimeException | LinkageError e) {
                return super.getColor();
            }
        }

        /** The 1.7.10 name key ({@code potion.<name>}, from the mod's lang), set after the potion was constructed. */
        @Override
        public String getDescriptionId() {
            String name = potion.getName();
            return name == null || name.isEmpty() ? super.getDescriptionId() : name;
        }

        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            try {
                return potion.isReady(duration, amplifier);
            } catch (RuntimeException e) {
                return false;
            }
        }

        @Override
        public boolean applyEffectTick(LivingEntity entity, int amplifier) {
            if (removedEarlier(entity)) return true;
            try {
                if (EntityBridge.wrap(entity) instanceof EntityLivingBase living) potion.performEffect(living, amplifier);
            } catch (RuntimeException e) {
                LOG.debug("Legacy potion {} failed", potion, e);
            }
            return true;
        }

        /** Removed entities, with the game time of the tick they were first seen removed. */
        private static final java.util.Map<LivingEntity, Long> REMOVED = new com.google.common.collect.MapMaker().weakKeys().makeMap(); // identity: Entity.equals compares ids (client and server twins)

        /**
         * 1.7.10 stopped updating an entity once it was dead ({@code isDead}, set by {@code setDead} at the end of the death animation or
         * by a mod removing it), so its potions stopped too; only the tick it died in still ran them. A dead player on the modern death
         * screen keeps ticking its effects (AbyssalCraft's plague raised a zombie from the corpse every few ticks).
         */
        private static boolean removedEarlier(LivingEntity entity) {
            // only the dead: a player is removed for a moment while it changes dimension
            if (!entity.isRemoved() || !entity.isDeadOrDying()) return false;
            long now = entity.level().getGameTime();
            Long first = REMOVED.putIfAbsent(entity, now);
            return first != null && first != now;
        }

        @Override
        public boolean isInstantenous() {
            return potion.isInstant();
        }
    }
}
