package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.IMob;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.12.2 entity entries as modern entity types. Each entry a mod registers ({@code EntityRegistry.registerModEntity}, an
 * {@code EntityEntryBuilder}, or an {@code EntityEntry} in {@code RegistryEvent.Register<EntityEntry>}) gets an {@link EntityType}
 * whose factory creates a host ({@link EntityHost1122}, {@link MobHost1122} or {@link MonsterHost1122}, chosen from the legacy class
 * hierarchy) that constructs the legacy object through the entry's factory or its {@code (World)} constructor.
 *
 * <p>The host is bound to the legacy object before the legacy constructor runs (legacy constructors call entityInit, setSize,
 * applyEntityAttributes and add AI tasks). Legacy objects mods construct themselves ({@code new EntityFoo(world)}) are adopted: a host
 * is created for them on the spot.</p>
 */
public final class Hosts1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Entities");
    private static final java.util.Set<Class<?>> ABSTRACT_REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public enum Kind {
        ENTITY, MOB, MONSTER,
        /** A horse ({@code AbstractHorse}): its rider's inventory key opens its window ({@link HorseHost1122}). */
        HORSE,
        /** A non-living projectile ({@code IProjectile}, fireballs): hosted by a modern Projectile ({@link ProjectileHost1122}). */
        PROJECTILE,
        /** A mod's subclass of the item entity: hosted by a modern ItemEntity ({@link ItemHost1122}), which hoppers and other mods look for. */
        ITEM;

        /** Living kinds get attributes, spawn rules and eggs. */
        public boolean living() {
            return this == MOB || this == MONSTER || this == HORSE;
        }
    }

    /** {@code translationKey}: the legacy entity name key ("entity.thaumcraft.Firebat.name"). */
    public record Info(Class<?> legacyClass, ResourceLocation id, EntityType<?> type, Kind kind, String translationKey, String fallbackName,
            java.util.function.Function<World, ? extends Entity> factory) {}

    private static final Map<Class<?>, Info> BY_CLASS = new ConcurrentHashMap<>();
    private static final Map<EntityType<?>, Info> BY_TYPE = new ConcurrentHashMap<>();
    private static final Map<Kind, EntityType<?>> FALLBACK = new ConcurrentHashMap<>();
    private static final ThreadLocal<Host1122> BINDING = new ThreadLocal<>();
    private static final Set<Class<?>> FAILED = ConcurrentHashMap.newKeySet();
    private static final Set<Class<?>> NBT_FAILED = ConcurrentHashMap.newKeySet();

    private Hosts1122() {}

    private static final ClassValue<boolean[]> SAVE_OVERRIDES = new ClassValue<>() {
        @Override
        protected boolean[] computeValue(Class<?> type) {
            return new boolean[] {overridden(type, "writeToNBTOptional"), overridden(type, "writeToNBTAtomically")};
        }

        private boolean overridden(Class<?> type, String name) {
            try {
                var m = Declared.publicMethod(type, name, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound.class);
                return !m.getDeclaringClass().getName().startsWith("legacyconnector.");
            } catch (ReflectiveOperationException | LinkageError e) {
                return false;
            }
        }
    };

    /**
     * Whether the legacy entity wants to be saved: 1.12 saved an entity in its chunk when {@code writeToNBTOptional} returned true and as a
     * passenger when {@code writeToNBTAtomically} did (the mods that never save an entity, a multipart dummy among them, return false).
     * Only a legacy class that overrides the method is asked (with a scratch tag); the shim's own answer is the modern one.
     */
    static boolean legacyKeeps(Host1122 host, boolean asPassenger) {
        var legacy = host.mcc$legacy();
        if (legacy == null || !SAVE_OVERRIDES.get(legacy.getClass())[asPassenger ? 1 : 0]) return true;
        try {
            var scratch = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            return asPassenger ? legacy.writeToNBTAtomically(scratch) : legacy.writeToNBTOptional(scratch);
        } catch (RuntimeException | LinkageError e) {
            nbtFailure(host.mcc$self(), "asking whether to save", e);
            return true;
        }
    }

    static void nbtFailure(net.minecraft.world.entity.Entity host, String what, Throwable e) {
        if (NBT_FAILED.add(host.getClass())) {
            LOG.warn("A 1.12.2 entity threw while {} its NBT ({}); its saved data may be incomplete: {}", what, host.getType().getDescriptionId(), e.toString());
        }
    }

    // ------------------------------------------------------------------ registration

    /** An entity entry was registered: makes its modern type (mod entries only; vanilla entries are views). */
    public static synchronized Info register(EntityEntry entry) {
        if (entry == null || entry.getRegistryName() == null) return null;
        String ns = entry.getRegistryName().getNamespace();
        Class<?> cls = entry.getEntityClass();
        if (cls == null) return null;
        // the game's own mobs are views; a mod's class under one of their names is hosted like any other, or its mobs would not be saved
        if (cls.getName().startsWith("legacyconnector.") && "minecraft".equals(ns)
                && org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.isVanillaEntity(entry.getRegistryName().getPath())) return null;
        Info existing = BY_CLASS.get(cls);
        if (existing != null) return existing;
        if (!Entity.class.isAssignableFrom(cls) || EntityPlayer.class.isAssignableFrom(cls)) {
            LOG.warn("Not registering {} ({}): not a 1.12.2 entity class", entry.getRegistryName(), cls.getName());
            return null;
        }
        if (LegacyRegistrar.refuses(BuiltInRegistries.ENTITY_TYPE)) {
            // Forge 1.12 took entries until every mod had its FMLLoadCompleteEvent, then threw this
            if (org.kylebeep.legacyconnector.core.LegacyLifecycle.loadingDone()) {
                throw new IllegalStateException("The object " + entry + " (name " + entry.getRegistryName() + ") is being added too late.");
            }
            LegacyRegistrar.lateEntity(cls, UnitIds1122.modernModId(ns), entry.getRegistryName().toString());
            return null;
        }
        registerFallbacks();
        Kind kind = kindOf(cls);
        String path = entry.getRegistryName().getPath();
        String modernPath = Ids.normalizePath(path).replace('/', '_');
        // (a namespace of its own stays as it is written: the language keys have it so)
        if ("minecraft".equals(ns)) ns = org.kylebeep.legacyconnector.v1_12_2.bridge.GameNamed1122.owner(ns,
                legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId());
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(UnitIds1122.modernModId(ns), modernPath);
        String second = modernPath + "_" + Integer.toHexString(cls.getName().hashCode()); // the name while another entity has the first
        if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
            id = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), second);
        }
        EntityType.Builder<?> builder = builder(kind, categoryOf(cls))
                .clientTrackingRange(org.kylebeep.legacyconnector.core.host.TrackingRange.chunks(entry.trackingRange))
                .updateInterval(Math.max(1, entry.updateFrequency))
                .setShouldReceiveVelocityUpdates(entry.sendsVelocityUpdates);
        if (kindOf(cls) != Kind.ENTITY && isFireImmune(cls)) builder.fireImmune();
        EntityType<?> type = builder.build(id.toString());
        String name = entry.getName() == null ? path : entry.getName();
        // FML prefixed the translation key with the mod id: "entity.<modid>.<name>.name". Mods building their entries with
        // EntityEntryBuilder name them "<modid>.<name>" themselves (Scape and Run: Parasites' "srparasites.ada_longarms"), and 1.12
        // used that name as it is: prefixing it again gave "entity.srparasites.srparasites.ada_longarms.name", which no lang file has
        // A name that already carries a namespace ("mymod:fooBar", whose lang has entity.mymod:fooBar.name) is used as it is too.
        boolean own = name.startsWith(ns + ".") || name.indexOf(':') > 0;
        String key = own ? "entity." + name + ".name" : "entity." + ns + "." + name + ".name";
        // the modern type's description id (entity.mymod.foo_bar: vanilla code, other mods' screens) shows the same text, unless it is one text for many
        String plain = "entity." + name + ".name", prefixed = "entity." + ns + "." + name + ".name";
        // built from the id, never asked of the type: EntityType caches its description id on first use from its registry key, and the type
        // is not registered yet here (it would keep the defaulted registry's fallback, entity.minecraft.pig, for good)
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.entityType(net.minecraft.Util.makeDescriptionId("entity", id), ns, kind.living(),
                () -> java.util.List.of(key, plain, prefixed), org.kylebeep.legacyconnector.core.NameMappings.readableName(name));
        Info info = new Info(cls, id, type, kind, key, name, entry.mcc$factory);
        // indexed before the registry callbacks so the type's factory can already resolve its class
        BY_CLASS.put(cls, info);
        BY_TYPE.put(type, info);
        boolean taken = false;
        try {
            LegacyRegistrar.register(BuiltInRegistries.ENTITY_TYPE, id, type);
            taken = BuiltInRegistries.ENTITY_TYPE.getResourceKey(type).isPresent();
        } finally {
            if (!taken) { // a type the game does not know is saved under the registry's default name: minecraft:pig
                BY_CLASS.remove(cls, info);
                BY_TYPE.remove(type, info);
            }
        }
        if (!taken) {
            LegacyRegistrar.lateEntity(cls, id.getNamespace(), entry.getRegistryName().toString());
            return null;
        }
        // a world saved while a newer version of the mod had the first name (UnitIds1122)
        org.kylebeep.legacyconnector.core.MissingContent.alias(BuiltInRegistries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Ids.modernModId(ns), second), id);
        String regName = entry.getRegistryName().getNamespace() + ":" + entry.getRegistryName().getPath();
        EGG_TARGETS.put(regName, new Object[] {id, type, kind});
        registerSpawnEgg(entry.getEgg() != null ? entry.getEgg() : legacyconnector.v1_12_2.net.minecraft.entity.EntityList.ENTITY_EGGS.get(entry.getRegistryName()),
                id, type, kind);
        return info;
    }

    /**
     * The modern type hosting the entity a world saved under {@code name}: {@code modid:name} since 1.11, {@code modid.name} before; null when no
     * installed mod registered it.
     */
    public static ResourceLocation hostedType(String name) {
        Object[] target = EGG_TARGETS.get(name);
        String wanted = name.indexOf(':') < 0 ? name.replaceFirst("\\.", ":") : name;
        if (target == null) {
            for (var e : EGG_TARGETS.entrySet()) if (e.getKey().equalsIgnoreCase(wanted)) target = e.getValue();
        }
        return target == null ? null : (ResourceLocation) target[0];
    }

    /**
     * A registry override (Forge 1.12's ForgeRegistry): {@code replacement} was registered under the name of {@code original}. The modern
     * entity type made for the original now creates the replacement's class, when both are hosted by the same kind of modern entity;
     * otherwise the replacement gets a type of its own and the first one keeps creating the original's class (the registry and legacy lookups
     * answer the replacement).
     */
    public static synchronized void adoptOverride(EntityEntry original, EntityEntry replacement) {
        Class<?> oc = original.getEntityClass(), rc = replacement.getEntityClass();
        Info info = oc == null ? null : BY_CLASS.get(oc);
        if (info == null) {
            LOG.info("Registry override: entity {} replaces {} under {}; the first had no modern type, so it is registered as a new one",
                    rc == null ? "?" : rc.getName(), oc == null ? "?" : oc.getName(), replacement.getRegistryName());
            register(replacement);
            return;
        }
        if ("minecraft".equals(replacement.getRegistryName().getNamespace())) {
            // two mods that name their mobs without their id: the later one has the name, the first keeps its type and goes on working
            LOG.info("Entity {} is registered twice: the name is {} now, {} stays {}", replacement.getRegistryName(), rc == null ? "?" : rc.getName(), oc.getName(), info.id());
            register(replacement);
            return;
        }
        if (rc == null || !Entity.class.isAssignableFrom(rc) || EntityPlayer.class.isAssignableFrom(rc)) {
            LOG.warn("Registry override of entity {}: {} is no 1.12.2 entity class; the modern type keeps creating {}", replacement.getRegistryName(),
                    rc == null ? "null" : rc.getName(), oc.getName());
            return;
        }
        Kind kind = kindOf(rc);
        if (kind != info.kind()) {
            Info own = register(replacement);
            LOG.info("Registry override of entity {}: the modern type {} was made for a {} entity and keeps creating {}; {} is a {} one and has the type {}",
                    replacement.getRegistryName(), info.id(), info.kind(), oc.getName(), rc.getName(), kind, own == null ? "no" : own.id());
            return;
        }
        Info next = new Info(rc, info.id(), info.type(), kind, info.translationKey(), info.fallbackName(), replacement.mcc$factory);
        BY_TYPE.put(info.type(), next);
        BY_CLASS.putIfAbsent(rc, next);
        LOG.info("Registry override: {} now creates {} in place of {}", info.id(), rc.getName(), oc.getName());
    }

    /** Registered entries by their legacy registry name: {id, type, kind}, for eggs a mod adds to {@code EntityList.ENTITY_EGGS} after registering the entity. */
    private static final Map<String, Object[]> EGG_TARGETS = new ConcurrentHashMap<>();

    /** A mod put an egg into {@code EntityList.ENTITY_EGGS} directly (Galacticraft does, after {@code registerModEntity}). */
    public static void eggAdded(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name, legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo egg) {
        if (name == null || egg == null) return;
        Object[] t = EGG_TARGETS.get(name.getNamespace() + ":" + name.getPath());
        if (t == null) return; // the entity registers later: register() reads the map
        registerSpawnEgg(egg, (ResourceLocation) t[0], (EntityType<?>) t[1], (Kind) t[2]);
    }

    private static final Set<ResourceLocation> EGG_ITEMS = ConcurrentHashMap.newKeySet();

    /** The ids of the spawn egg items made for entries that registered egg colours (their models are generated). */
    public static Set<ResourceLocation> spawnEggIds() {
        return Set.copyOf(EGG_ITEMS);
    }

    /**
     * An entry registered with egg colours ({@code registerModEntity(..., eggPrimary, eggSecondary)}, {@code EntityEntryBuilder.egg}) has a spawn egg:
     * the modern spawn egg item of its type, so creative mode lists it and pick-block on the entity gives it.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerSpawnEgg(legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo egg, ResourceLocation id, EntityType<?> type, Kind kind) {
        if (egg == null || !kind.living()) return;
        try {
            ResourceLocation eggId = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "_spawn_egg");
            if (BuiltInRegistries.ITEM.containsKey(eggId)) return;
            // named as 1.12's one spawn egg item was: "Spawn <entity name>" (the mod's own translation of the entity), not an item key no lang file has
            var item = new net.neoforged.neoforge.common.DeferredSpawnEggItem(() -> (EntityType) type, egg.primaryColor, egg.secondaryColor,
                    org.kylebeep.legacyconnector.core.host.HostProperties.item()) {
                @Override
                public net.minecraft.network.chat.Component getName(net.minecraft.world.item.ItemStack stack) {
                    var entity = displayName(type);
                    return net.minecraft.network.chat.Component.translatable("legacyconnector.spawn_egg", entity != null ? entity : type.getDescription());
                }
            };
            LegacyRegistrar.register(BuiltInRegistries.ITEM, eggId, item);
            org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.computed(net.minecraft.Util.makeDescriptionId("item", eggId),
                    () -> item.getName(net.minecraft.world.item.ItemStack.EMPTY).getString());
            EGG_ITEMS.add(eggId);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not make the spawn egg of {}: {}", id, e.toString());
        }
    }

    /** Every mob its mod gave no egg gets one no tab lists ({@link org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs#registerMissing}). */
    public static void registerMissingEggs() {
        org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs.registerMissing(
                all().stream().filter(i -> i.kind().living()).map(Info::type).toList(), Hosts1122::displayName);
    }

    private static boolean isFireImmune(Class<?> cls) {
        return false;
    }

    /** Untracked types for 1.12.2 entity classes no mod registered (not saved with the world). */
    public static synchronized void registerFallbacks() {
        if (!FALLBACK.isEmpty()) return;
        for (Kind kind : Kind.values()) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy1122_" + kind.name().toLowerCase(java.util.Locale.ROOT));
            EntityType<?> type = builder(kind, kind == Kind.MONSTER ? MobCategory.MONSTER : MobCategory.MISC)
                    .noSave().clientTrackingRange(8).updateInterval(kind == Kind.ENTITY || kind == Kind.ITEM ? 10 : 3).build(id.toString());
            FALLBACK.put(kind, type);
            LegacyRegistrar.register(BuiltInRegistries.ENTITY_TYPE, id, type);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static EntityType.Builder<?> builder(Kind kind, MobCategory category) {
        return switch (kind) {
            case PROJECTILE -> EntityType.Builder.<ProjectileHost1122>of((t, l) -> new ProjectileHost1122((EntityType) t, l, null), category).sized(0.25F, 0.25F);
            case ENTITY -> EntityType.Builder.<EntityHost1122>of((t, l) -> new EntityHost1122((EntityType) t, l, null), category).sized(0.6F, 1.8F);
            case ITEM -> EntityType.Builder.<ItemHost1122>of((t, l) -> new ItemHost1122((EntityType) t, l, null), category).sized(0.25F, 0.25F);
            case MOB -> EntityType.Builder.<MobHost1122>of((t, l) -> new MobHost1122((EntityType) t, l, null), category).sized(0.6F, 1.8F);
            case HORSE -> EntityType.Builder.<HorseHost1122>of((t, l) -> new HorseHost1122((EntityType) t, l, null), category).sized(0.6F, 1.8F);
            case MONSTER -> EntityType.Builder.<MonsterHost1122>of((t, l) -> new MonsterHost1122((EntityType) t, l, null), category).sized(0.6F, 1.8F);
        };
    }

    /** Projectiles of 1.12.2: arrows, throwables and every other {@code IProjectile}, and fireballs (which do not implement it). */
    static boolean isProjectile(Class<?> cls) {
        return legacyconnector.v1_12_2.net.minecraft.entity.IProjectile.class.isAssignableFrom(cls)
                || legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFireball.class.isAssignableFrom(cls);
    }

    public static Kind kindOf(Class<?> cls) {
        if (!EntityLivingBase.class.isAssignableFrom(cls)) {
            if (legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class.isAssignableFrom(cls)) return Kind.ITEM;
            return isProjectile(cls) ? Kind.PROJECTILE : Kind.ENTITY;
        }
        if (IMob.class.isAssignableFrom(cls)) return Kind.MONSTER;
        return legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse.class.isAssignableFrom(cls) ? Kind.HORSE : Kind.MOB;
    }

    /** Spawn category from the legacy hierarchy (by simple name: several of these classes are only synthesized). */
    static MobCategory categoryOf(Class<?> cls) {
        if (IMob.class.isAssignableFrom(cls)) return MobCategory.MONSTER;
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            switch (c.getSimpleName()) {
                case "EntityWaterMob", "EntitySquid" -> {
                    return MobCategory.WATER_CREATURE;
                }
                case "EntityAmbientCreature", "EntityBat" -> {
                    return MobCategory.AMBIENT;
                }
                case "EntityAnimal", "EntityAgeable", "EntityTameable" -> {
                    return MobCategory.CREATURE;
                }
                default -> {
                }
            }
        }
        return MobCategory.MISC;
    }

    /**
     * Display name of a legacy entity type: the mod's own translation of its name. 1.12 translated it where the name was made (the
     * server's language for death messages); here it stays a translation of the legacy key, so each client shows its own language, with
     * the server's translation (or the plain registry name) as the fallback.
     */
    public static net.minecraft.network.chat.Component displayName(EntityType<?> type) {
        Info i = BY_TYPE.get(type);
        if (i == null) return null;
        String key = i.translationKey();
        String translated = legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal(key);
        if (translated.equals(key) && !key.equals("entity." + i.fallbackName() + ".name")) {
            // 1.12.2 named the key after the registered name alone ("entity.<name>.name": Galacticraft's boss bars showed the raw name); the modid-prefixed key is the older form
            String plain = "entity." + i.fallbackName() + ".name";
            String t2 = legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal(plain);
            if (!t2.equals(plain)) return net.minecraft.network.chat.Component.translatableWithFallback(plain, t2);
        }
        return net.minecraft.network.chat.Component.translatableWithFallback(key, translated.equals(key)
                ? org.kylebeep.legacyconnector.core.NameMappings.readableName(i.fallbackName()) : translated);
    }

    public static Info info(EntityType<?> type) {
        return BY_TYPE.get(type);
    }

    /** The registration of exactly this class (null for unregistered subclasses of a registered class). */
    public static Info info(Class<?> cls) {
        return BY_CLASS.get(cls);
    }

    public static Collection<Info> all() {
        return List.copyOf(BY_CLASS.values());
    }

    public static Collection<EntityType<?>> allTypes() {
        List<EntityType<?>> out = new java.util.ArrayList<>(FALLBACK.values());
        for (Info i : BY_CLASS.values()) out.add(i.type());
        return out;
    }

    // ------------------------------------------------------------------ construction and binding

    /** Called by the legacy Entity constructor: the host being constructed for it, if any (read once). */
    public static Host1122 takeBinding() {
        Host1122 h = BINDING.get();
        if (h != null) BINDING.remove();
        return h;
    }

    /** Constructs the legacy object for a host through its entry's factory or its {@code (World)} constructor. */
    static Entity construct(Class<?> cls, Host1122 host, Level level) {
        Host1122 previous = BINDING.get();
        BINDING.set(host);
        try {
            World world = WorldBridge1122.wrap(level);
            Info info = BY_CLASS.get(cls);
            if (info != null && info.factory() != null) {
                Entity made = info.factory().apply(world);
                if (made != null && made.getClass() == cls) return made;
                if (made != null) {
                    // a factory making another class: that object took the binding; use it only when it is bound to this host
                    return made.mcc$entity == host ? made : null;
                }
            }
            if (java.lang.reflect.Modifier.isAbstract(cls.getModifiers())) {
                // a mod registered its abstract base class (1.12 accepted that; making one failed there too)
                if (ABSTRACT_REPORTED.add(cls)) LOG.warn("1.12.2 entity {} is an abstract class: none can be made", cls.getName());
                return null;
            }
            Constructor<?> c = Declared.constructor(cls, World.class);
            c.setAccessible(true);
            return (Entity) c.newInstance(world);
        } catch (InvocationTargetException e) {
            failed(cls, "construction", e.getCause());
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed(cls, "construction", e);
            return null;
        } finally {
            if (previous != null) BINDING.set(previous);
            else BINDING.remove();
        }
    }

    /**
     * A host for a legacy object a mod constructed itself; null when the world is not a real level. The host is made on the level object, as
     * vanilla makes an entity during generation (on the region's level, added through the region): a mod constructing an entity in its
     * structure or chunk generation reads no blocks through it here.
     */
    public static Host1122 adopt(Entity legacy, World world) {
        Level level = world == null ? null : world.mcc$levelObject();
        if (level == null || isParticle(legacy.getClass())) return null;
        Info info = info(legacy.getClass());
        Kind kind = info != null ? info.kind() : kindOf(legacy.getClass());
        EntityType<?> type = info != null ? info.type() : FALLBACK.get(kind);
        if (type == null) return null;
        return create(type, kind, level, legacy);
    }

    /** Legacy particles are client-side effects, never world entities (checked by name: a client class). */
    private static boolean isParticle(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().endsWith(".net.minecraft.client.particle.Particle")) return true;
        }
        return false;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Host1122 create(EntityType<?> type, Kind kind, Level level, Entity legacy) {
        return switch (kind) {
            case ENTITY -> new EntityHost1122((EntityType) type, level, legacy);
            case PROJECTILE -> new ProjectileHost1122((EntityType) type, level, legacy);
            case ITEM -> new ItemHost1122((EntityType) type, level, legacy);
            case MOB -> new MobHost1122((EntityType) type, level, legacy);
            case HORSE -> new HorseHost1122((EntityType) type, level, legacy);
            case MONSTER -> new MonsterHost1122((EntityType) type, level, legacy);
        };
    }

    /** Legacy class for a host's type (null for the fallback types: the class comes with the spawn data). */
    static Class<?> classFor(EntityType<?> type) {
        Info i = BY_TYPE.get(type);
        return i == null ? null : i.legacyClass();
    }

    public static boolean isFallback(EntityType<?> type) {
        return FALLBACK.containsValue(type);
    }

    static Class<?> loadLegacyClass(String name) {
        for (ClassLoader loader : new ClassLoader[] {Thread.currentThread().getContextClassLoader(), Entity.class.getClassLoader()}) {
            try {
                Class<?> c = Class.forName(name, false, loader);
                return Entity.class.isAssignableFrom(c) ? c : null;
            } catch (ClassNotFoundException | LinkageError e) {
                // next loader
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ overrides

    private static final Map<Class<?>, Map<String, Boolean>> OVERRIDES = new ConcurrentHashMap<>();

    /** The /kill command on something that is no living entity; false when there is no legacy entity or its code failed. */
    static boolean killCommand(Entity legacy) {
        if (legacy == null) return false;
        try {
            legacy.onKillCommand();
            return true;
        } catch (RuntimeException | LinkageError t) {
            failed(legacy.getClass(), "onKillCommand", t);
            return false;
        }
    }

    /** {@code setDead()} of an entity the modern game removes; a failure does not stop the removal. */
    static void setDead(Entity legacy) {
        try {
            legacy.setDead();
        } catch (RuntimeException | LinkageError t) {
            failed(legacy.getClass(), "setDead", t);
        }
    }

    /**
     * Whether a mod class (not the shim's own legacy classes) declares the method somewhere between itself and the shim: hosts only
     * hand a hook to the legacy object when a mod changed it, and keep the vanilla behaviour otherwise.
     */
    public static boolean overrides(Class<?> cls, String name, Class<?>... params) {
        // perf.hookOverrideCache: asked every tick for some hooks; answered without building a key or a lambda
        if (org.kylebeep.legacyconnector.core.perf.Perf.HOOK_OVERRIDE_CACHE) return OVERRIDE_CACHE.get(cls, name, params, LEGACY_SCAN);
        String key = params.length == 0 ? name : name + java.util.Arrays.toString(params);
        return OVERRIDES.computeIfAbsent(cls, c -> new ConcurrentHashMap<>()).computeIfAbsent(key, k -> scanOverrides(cls, name, params));
    }

    /** The classes whose methods the modern base of a host does already; what the old game's classes below them declare is behaviour of that mob. */
    private static final Set<Class<?>> COMMON_BASES = Set.of(Entity.class, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class,
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature.class,
            legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable.class);
    private static final org.kylebeep.legacyconnector.core.perf.OverrideCache ASKED_CACHE = new org.kylebeep.legacyconnector.core.perf.OverrideCache();
    private static final org.kylebeep.legacyconnector.core.perf.OverrideCache.Scan ASKED_SCAN = (cls, name, params) ->
            scanOverrides(cls, name, params) || org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyOverrideLookup1122.declaredBelow(cls, COMMON_BASES, name, params);

    /**
     * Whether the mob answers this itself: a mod's class declares the method, or the old game's class it extends does (a spider's
     * {@code isOnLadder}, a cave spider's bite, an enderman's {@code setAttackTarget}), which the host's modern base knows nothing of.
     */
    public static boolean answers(Class<?> cls, String name, Class<?>... params) {
        return ASKED_CACHE.get(cls, name, params, ASKED_SCAN);
    }

    private static final org.kylebeep.legacyconnector.core.perf.OverrideCache OVERRIDE_CACHE = new org.kylebeep.legacyconnector.core.perf.OverrideCache();
    private static final org.kylebeep.legacyconnector.core.perf.OverrideCache.Scan LEGACY_SCAN = Hosts1122::scanOverrides;

    private static boolean scanOverrides(Class<?> cls, String name, Class<?>[] params) {
        // Method reflection resolves every declared signature, including unrelated client-only types.
        // Resolve just the requested callback on the loaded class instead.
        return org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyOverrideLookup1122
                .overridesBeforeConnectorBase(cls, name, params);
    }

    // ------------------------------------------------------------------ failures

    public static boolean failed(Class<?> cls, String what, Throwable t) {
        if (FAILED.add(cls)) {
            LOG.error("1.12.2 entity {} failed during {}", cls.getName(), what, t);
            return true;
        }
        return false;
    }

    public static boolean hasFailed(Class<?> cls) {
        return FAILED.contains(cls);
    }

    private static final Set<String> LOGGED_TICK_FAILURES = ConcurrentHashMap.newKeySet();

    /** Consecutive failing server ticks after which an entity is removed (it would otherwise be stuck broken). */
    static final int MAX_FAILED_TICKS = 200;

    /**
     * A legacy entity threw while ticking. Logged once per class, side and exception type; never removes anything on the client, and
     * on the server only removes an entity that keeps failing.
     *
     * @return true when the entity should be removed
     */
    static boolean tickFailed(net.minecraft.world.entity.Entity host, Class<?> cls, Throwable t, int consecutive) {
        boolean client = host.level().isClientSide();
        org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 entity tick on the " + (client ? "client" : "server"), cls, t);
        if (LOGGED_TICK_FAILURES.add(cls.getName() + (client ? "@client:" : "@server:") + t.getClass().getName())) {
            LOG.error("1.12.2 entity {} failed while ticking on the {} (logged once)", cls.getName(), client ? "client" : "server", t);
        }
        if (!client && consecutive >= MAX_FAILED_TICKS) {
            LOG.warn("Removing {} at {}: it failed {} ticks in a row", cls.getName(), host.blockPosition().toShortString(), consecutive);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ spawn placements

    /**
     * Spawn rules of legacy mobs: where the mod's placement says ({@link SpawnPlaces1122}), on a solid block when that is the ground (1.7.10/1.12
     * mobs checked light and the block below in getCanSpawnHere). Without a placement NeoForge lets them spawn anywhere, inside blocks and in the air.
     */
    public static void onSpawnPlacements(net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent event) {
        for (EntityType<?> type : allTypes()) {
            Info i = BY_TYPE.get(type);
            if (i == null || !i.kind().living()) continue;
            boolean monster = i.kind() == Kind.MONSTER;
            @SuppressWarnings({"unchecked", "rawtypes"})
            EntityType<? extends net.minecraft.world.entity.Mob> mobType = (EntityType) type;
            Class<?> cls = i.legacyClass();
            event.register(mobType, SpawnPlaces1122.of(cls), net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (t, level, reason, pos, random) -> (!monster || level.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL)
                            && (!SpawnPlaces1122.onGround(cls) || net.minecraft.world.entity.Mob.checkMobSpawnRules(t, level, reason, pos, random))
                            && (reason != net.minecraft.world.entity.MobSpawnType.NATURAL || SpawnPlaces1122.belowOwnCap(t, level)),
                    net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation.REPLACE);
        }
    }

    // ------------------------------------------------------------------ attributes

    public static void onAttributeCreation(EntityAttributeCreationEvent event) {
        AttributeSupplier supplier = Monster.createMonsterAttributes()
                .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE)
                .add(Attributes.JUMP_STRENGTH)
                .add(Attributes.FLYING_SPEED, 0.4)
                .add(Attributes.FOLLOW_RANGE, 16.0)
                .add(Attributes.ATTACK_KNOCKBACK)
                .add(Attributes.LUCK)
                .add(Attributes.ARMOR_TOUGHNESS)
                .build();
        for (EntityType<?> type : allTypes()) {
            Info i = BY_TYPE.get(type);
            Kind kind = i != null ? i.kind() : FALLBACK.entrySet().stream().filter(e -> e.getValue() == type).map(Map.Entry::getKey).findFirst().orElse(Kind.ENTITY);
            if (!kind.living()) continue;
            @SuppressWarnings("unchecked")
            EntityType<? extends net.minecraft.world.entity.LivingEntity> living = (EntityType<? extends net.minecraft.world.entity.LivingEntity>) type;
            event.put(living, supplier);
        }
    }

    /** The hit boxes of a multi-part entity; a part the mod puts into the level as an entity of its own is left to it. */
    static java.util.List<org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Face> parts(legacyconnector.v1_12_2.net.minecraft.entity.Entity owner) {
        java.util.List<org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Face> out = new java.util.ArrayList<>();
        for (var part : owner.mcc$boundParts()) {
            out.add(new org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Face() {
                @Override
                public Object legacy() {
                    return part;
                }

                @Override
                public net.minecraft.world.phys.AABB box() {
                    var box = part.getEntityBoundingBox();
                    return box == null ? null : box.mcc$modern();
                }

                @Override
                public boolean stands() {
                    return part.mcc$entity == null || !part.mcc$entity.isAddedToLevel();
                }

                @Override
                public boolean pickable() {
                    return part.canBeCollidedWith();
                }

                @Override
                public float border() {
                    return part.getCollisionBorderSize();
                }

                @Override
                public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
                    return part.attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(source), amount);
                }

                @Override
                public net.minecraft.world.InteractionResult interact(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
                    return HookState1122.interact(part, player, hand, player.level().isClientSide());
                }

                @Override
                public net.minecraft.world.InteractionResult interactAt(net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.Vec3 at,
                        net.minecraft.world.InteractionHand hand) {
                    return HookState1122.interactAt(part, player, at, hand);
                }

                @Override
                public void place(net.minecraft.world.entity.Entity rider) {
                    part.updatePassenger(org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(rider));
                }
            });
        }
        return out;
    }
}
