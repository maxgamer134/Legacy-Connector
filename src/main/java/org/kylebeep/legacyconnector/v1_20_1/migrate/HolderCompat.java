package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Things that were plain objects in 1.20.1 and are {@code Holder}s in 1.21.1 (mob effects, attributes, enchantments, game events), so the old method
 * signatures taking the object keep working. The static fields ({@code MobEffects.POISON}, {@code Attributes.MAX_HEALTH}) are unwrapped by the
 * loader ({@code mc-fields.tsv}); these methods wrap an object back into its registered holder where 1.21.1 wants one.
 */
public final class HolderCompat {
    private HolderCompat() {}

    public static Holder<MobEffect> holder(MobEffect e) {
        return BuiltInRegistries.MOB_EFFECT.wrapAsHolder(e);
    }

    public static Holder<net.minecraft.world.item.alchemy.Potion> holder(net.minecraft.world.item.alchemy.Potion p) {
        return net.minecraft.core.registries.BuiltInRegistries.POTION.wrapAsHolder(p);
    }

    public static Holder<Attribute> holder(Attribute a) {
        Holder<Attribute> registered = BuiltInRegistries.ATTRIBUTE.wrapAsHolder(a);
        if (registered.kind() == Holder.Kind.REFERENCE) return registered;
        Holder<Attribute> early = EarlyAttributes.holder(a);   // a direct holder is found in no entity's attribute map
        return early == null ? registered : early;
    }

    public static Holder<GameEvent> holder(GameEvent g) {
        return BuiltInRegistries.GAME_EVENT.wrapAsHolder(g);
    }

    /** The holder, or null while the data-driven registry is not there (a tags-updated handler of a mod reads enchantment levels while the data packs load: there is no level to read yet). */
    private static Holder<Enchantment> holderOrNull(LegacyEnchantment e) {
        if (e == null) return null;   // an enchantment field of an absent mod: 1.20.1 read level 0 for it
        try {
            return e.holder();
        } catch (IllegalStateException noRegistry) {
            return null;
        }
    }

    /** The live holder of a legacy enchantment, or null (none registered, or no registry yet). */
    public static Holder<Enchantment> holderOrNullOf(LegacyEnchantment e) {
        return holderOrNull(e);
    }

    public static Holder<Enchantment> holder(LegacyEnchantment e) {
        return e.holder();
    }

    /**
     * The registered holder of any registry value, for a call the loader reconnected automatically where 1.21.1 takes a {@code Holder} and the mod passes
     * the value ({@code CallAdapter1201}): the built-in registry that holds it (looked up once per value class), a legacy enchantment's live holder, a
     * holder passed through as it is, else a direct holder (an unregistered value still reaches the method). Null stays null.
     */
    public static Holder<?> holderOf(Object value) {
        if (value == null || value instanceof Holder<?>) return (Holder<?>) value;
        if (value instanceof LegacyEnchantment e) return holderOrNull(e);
        if (value instanceof LegacyArmorMaterial m) return ArmorCompat.lookup(m);
        // biomes are data: the world registry's entry, found by the id a mod registered its code-built biome under (a direct one cannot be saved in a chunk)
        if (value instanceof net.minecraft.world.level.biome.Biome biome) return org.kylebeep.legacyconnector.v1_19_2.migrate.BiomeSources1192.serverHolder(biome);
        net.minecraft.core.Registry<Object> registry = REGISTRY_OF.get(value.getClass());
        if (registry == null) {
            registry = registryHolding(value);
            if (registry != null) REGISTRY_OF.put(value.getClass(), registry);   // values of one class live in one registry
        }
        if (registry != null) {
            var key = registry.getResourceKey(value);
            if (key.isPresent()) return registry.getHolderOrThrow(key.get());
        }
        // a data-driven registry of the current world (wolf variants, banner patterns, trim materials: static registries in 1.20.1, loaded from the data
        // pack in 1.21.1): the holder of the world's own entry, so what the method stores can be saved and sent
        Holder<?> dynamic = dynamicHolder(value);
        if (dynamic != null) return dynamic;
        return Holder.direct(value);
    }

    /** The holder of {@code value} in a data-driven registry of the current registry access, or null (no world, or no registry holds it). */
    @SuppressWarnings("unchecked")
    private static Holder<?> dynamicHolder(Object value) {
        try {
            net.minecraft.core.RegistryAccess access = MigrateContext.registries();
            if (access == null) return null;
            ResourceKey<? extends net.minecraft.core.Registry<?>> known = DYNAMIC_REGISTRY_OF.get(value.getClass());
            if (known != null) {
                var r = access.registry((ResourceKey<? extends net.minecraft.core.Registry<Object>>) known);
                if (r.isPresent()) {
                    var key = r.get().getResourceKey(value);
                    if (key.isPresent()) return r.get().getHolderOrThrow(key.get());
                }
                return null;
            }
            var it = access.registries().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                net.minecraft.core.Registry<Object> reg = (net.minecraft.core.Registry<Object>) entry.value();
                var key = reg.getResourceKey(value);
                if (key.isPresent()) {
                    DYNAMIC_REGISTRY_OF.put(value.getClass(), entry.key());
                    return reg.getHolderOrThrow(key.get());
                }
            }
        } catch (RuntimeException e) {
            // no world yet: the direct holder below
        }
        return null;
    }

    private static final java.util.Map<Class<?>, ResourceKey<? extends net.minecraft.core.Registry<?>>> DYNAMIC_REGISTRY_OF = new java.util.concurrent.ConcurrentHashMap<>();

    private static final java.util.Map<Class<?>, net.minecraft.core.Registry<Object>> REGISTRY_OF = new java.util.concurrent.ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    private static net.minecraft.core.Registry<Object> registryHolding(Object value) {
        for (net.minecraft.core.Registry<?> r : BuiltInRegistries.REGISTRY) {
            if (((net.minecraft.core.Registry<Object>) r).getResourceKey(value).isPresent()) return (net.minecraft.core.Registry<Object>) r;
        }
        return null;
    }

    /** The value of a holder where the mod's code expects the value ({@code CallAdapter1201}); null stays null. */
    public static Object valueOf(Holder<?> holder) {
        return holder == null ? null : holder.value();
    }

    // ------------------------------------------------------------------ mob effects

    public static MobEffectInstance newEffect(MobEffect e, int duration) {
        return new MobEffectInstance(holder(e), duration);
    }

    public static MobEffectInstance newEffect(MobEffect e, int duration, int amplifier) {
        return new MobEffectInstance(holder(e), duration, amplifier);
    }

    public static MobEffectInstance newEffect(MobEffect e, int duration, int amplifier, boolean ambient, boolean visible) {
        return new MobEffectInstance(holder(e), duration, amplifier, ambient, visible);
    }

    public static MobEffectInstance newEffect(MobEffect e, int duration, int amplifier, boolean ambient, boolean visible, boolean showIcon) {
        return new MobEffectInstance(holder(e), duration, amplifier, ambient, visible, showIcon);
    }

    public static MobEffect effectOf(MobEffectInstance i) {
        return i.getEffect().value();
    }

    public static net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket.AttributeSnapshot newAttributeSnapshot(Attribute attribute, double base, java.util.Collection<AttributeModifier> modifiers) {
        return new net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket.AttributeSnapshot(holder(attribute), base, modifiers);
    }

    public static boolean hasEffect(LivingEntity e, MobEffect effect) {
        return e.hasEffect(holder(effect));
    }

    public static MobEffectInstance getEffect(LivingEntity e, MobEffect effect) {
        return e.getEffect(holder(effect));
    }

    public static boolean removeEffect(LivingEntity e, MobEffect effect) {
        return e.removeEffect(holder(effect));
    }

    // ------------------------------------------------------------------ attributes

    /** A 1.20.1 modifier is identified by a UUID and a name; 1.21.1 by a resource location: the UUID keeps it unique. */
    public static ResourceLocation modifierId(UUID uuid) {
        // the two vanilla base modifiers keep the vanilla ids: the tooltip shows them as the green "+x" lines (and "attack damage" of the weapon)
        if (uuid.equals(EntityCompat.baseAttackDamageUuid())) return net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID;
        if (uuid.equals(EntityCompat.baseAttackSpeedUuid())) return net.minecraft.world.item.Item.BASE_ATTACK_SPEED_ID;
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "modifier/" + uuid);
    }

    /** The resource location of a 1.20.1 modifier given as a UUID string (anything that is not a valid path character is replaced). */
    public static ResourceLocation modifierId(String uuid) {
        try {
            return modifierId(UUID.fromString(uuid));
        } catch (IllegalArgumentException notAUuid) {
            // fall through: the string is used as it is
        }
        StringBuilder sb = new StringBuilder();
        for (char c : uuid.toLowerCase(java.util.Locale.ROOT).toCharArray()) sb.append(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.' ? c : '_');
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "modifier/" + sb);
    }

    /** 1.20.1 {@code MobEffect.addAttributeModifier(Attribute, String uuid, double, Operation)}: the attribute is a holder and the id a resource location now. */
    public static net.minecraft.world.effect.MobEffect addEffectModifier(net.minecraft.world.effect.MobEffect effect, Attribute attribute, String uuid,
            double amount, AttributeModifier.Operation op) {
        // 1.20.1 AttackDamageMobEffect ignored the amount: its modifiers were worth multiplier * (amplifier + 1)
        if (effect instanceof LegacyAttackDamageMobEffect a) amount = a.legacyModifierAmount();
        return effect.addAttributeModifier(holder(attribute), modifierId(uuid), amount, op);
    }

    /** The names of the modifiers mods made: 1.21.1's record has none. By the object, and by the id for one that was read back from a save. */
    private static final class ModifierNames {
        static final java.util.Map<AttributeModifier, java.util.function.Supplier<String>> OF = new com.google.common.collect.MapMaker().weakKeys().makeMap();
        static final com.google.common.cache.Cache<ResourceLocation, java.util.function.Supplier<String>> BY_ID =
                com.google.common.cache.CacheBuilder.newBuilder().maximumSize(4096).build();
    }

    private static AttributeModifier named(AttributeModifier m, java.util.function.Supplier<String> name) {
        if (name != null) {
            ModifierNames.OF.put(m, name);
            ModifierNames.BY_ID.put(m.id(), name);
        }
        return m;
    }

    public static AttributeModifier newModifier(UUID id, String name, double amount, AttributeModifier.Operation op) {
        return named(new AttributeModifier(modifierId(id), amount, op), name == null ? null : () -> name);
    }

    public static int stackEnchantmentLevel(ItemStack stack, LegacyEnchantment e) {
        Holder<Enchantment> h = holderOrNull(e);
        return h == null ? 0 : stack.getEnchantmentLevel(h);
    }

    /** Forge's {@code IForgeItemStack.getEnchantmentLevel} called on a receiver typed as the interface (a mixin into ItemStack that implements it). */
    public static int extensionEnchantmentLevel(Object stack, LegacyEnchantment e) {
        return stack instanceof ItemStack s ? stackEnchantmentLevel(s, e) : 0;
    }

    /** Enchantments of a stack as the 1.20.1 map from enchantment to level. */
    public static java.util.Map<LegacyEnchantment, Integer> getEnchantments(ItemStack stack) {
        java.util.Map<LegacyEnchantment, Integer> out = new java.util.LinkedHashMap<>();
        for (var e : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) out.put(LegacyEnchantments.legacy(e.getKey()), e.getIntValue());
        return out;
    }

    /**
     * Mixin value adapter ({@code retOld}, mixin-targets.tsv): 1.21.1's {@code EnchantmentHelper.getEnchantmentsForCrafting} answer ({@code ItemEnchantments})
     * as the 1.20.1 {@code getEnchantments(ItemStack)} map an injection handler reads. Null (an {@code @Inject} at HEAD has no value yet) stays null.
     */
    public static Object enchantmentMapOf(Object enchantments) {
        if (!(enchantments instanceof net.minecraft.world.item.enchantment.ItemEnchantments ie)) return null;
        java.util.Map<LegacyEnchantment, Integer> out = new java.util.LinkedHashMap<>();
        for (var e : ie.entrySet()) out.put(LegacyEnchantments.legacy(e.getKey()), e.getIntValue());
        return out;
    }

    /**
     * Mixin value adapter ({@code retNew}): the map a handler set as the result of 1.20.1's {@code getEnchantments(ItemStack)}, as 1.21.1's
     * {@code ItemEnchantments}. Enchantments without a registered holder are left out, as {@link #setEnchantments} leaves them out.
     */
    public static Object itemEnchantmentsOf(Object map, Object original) {
        if (!(map instanceof java.util.Map<?, ?> m)) return null;
        net.minecraft.world.item.enchantment.ItemEnchantments.Mutable out = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        for (var e : m.entrySet()) {
            if (!(e.getKey() instanceof LegacyEnchantment le) || !(e.getValue() instanceof Number lvl)) continue;
            Holder<Enchantment> h = stackHolder(le);
            if (h != null) out.set(h, lvl.intValue());
        }
        return out.toImmutable();
    }

    public static void setEnchantments(java.util.Map<LegacyEnchantment, Integer> map, ItemStack stack) {
        net.minecraft.world.item.enchantment.ItemEnchantments.Mutable m = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        map.forEach((e, lvl) -> {
            Holder<Enchantment> h = stackHolder(e);
            if (h != null) m.set(h, lvl);
        });
        EnchantmentHelper.setEnchantments(stack, m.toImmutable());
    }

    public static void enchant(ItemStack stack, LegacyEnchantment e, int level) {
        // {@code stack.enchant(null, 0)} was the 1.20.1 way to make an item glint (an empty Enchantments list); 1.21.1 has a component for it
        if (e == null) {
            stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
            return;
        }
        Holder<Enchantment> h = stackHolder(e);
        if (h != null) stack.enchant(h, level);
    }

    private static volatile boolean warnedNoWorld;

    /**
     * The holder to put on a stack. A mod's own enchantment is data-driven in 1.21.1 and has no holder before a world is loaded; a mod that builds an
     * enchanted display stack while it loads (creative tab entries in common setup) got that stack on Forge. The entry is left off the stack then (logged
     * once): throwing stopped the rest of the mod's setup. Stacks built in a world are unaffected.
     */
    private static Holder<Enchantment> stackHolder(LegacyEnchantment e) {
        try {
            return holder(e);
        } catch (IllegalStateException noWorld) {
            if (MigrateContext.registries().registry(net.minecraft.core.registries.Registries.ENCHANTMENT).isPresent()) throw noWorld;
            if (!warnedNoWorld) {
                warnedNoWorld = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("A mod enchanted a stack before any world was loaded; its own enchantments are"
                        + " left off such stacks ({})", noWorld.getMessage());
            }
            return null;
        }
    }

    public static net.minecraft.world.item.enchantment.EnchantmentInstance newEnchantmentInstance(LegacyEnchantment e, int level) {
        try {
            return new net.minecraft.world.item.enchantment.EnchantmentInstance(holder(e), level);
        } catch (IllegalStateException beforeAWorld) {
            // 1.20.1's enchantments were static, so an instance made in a mod's setup (an IMC message) was valid: one by key, bound when read
            ResourceLocation id = e.wrappedId() != null ? e.wrappedId() : LegacyEnchantments.idOf(e);
            if (id == null) throw beforeAWorld;
            return preWorldInstance(new LazyEnchantmentHolder(e, id), level, e.rarity != null ? e.rarity.getWeight() : 1);
        }
    }

    /**
     * An enchantment instance made before a world exists. 1.21.1's constructor reads the weight from the enchantment's data ({@code holder.value()}),
     * which only a loaded world has; the instance is built without it and carries what the constructor would store: the key-only holder, the level
     * and the legacy enchantment's own weight (its 1.20.1 rarity). Readers that need the data reach it through the holder once a world exists.
     */
    static net.minecraft.world.item.enchantment.EnchantmentInstance preWorldInstance(Holder<Enchantment> holder, int level, int weight) {
        try {
            sun.misc.Unsafe u = PreWorld.UNSAFE;
            Class<?> type = net.minecraft.world.item.enchantment.EnchantmentInstance.class;
            var instance = (net.minecraft.world.item.enchantment.EnchantmentInstance) u.allocateInstance(type);
            u.putObject(instance, u.objectFieldOffset(type.getField("enchantment")), holder);
            u.putInt(instance, u.objectFieldOffset(type.getField("level")), level);
            u.putObject(instance, u.objectFieldOffset(net.minecraft.util.random.WeightedEntry.IntrusiveBase.class.getDeclaredField("weight")),
                    net.minecraft.util.random.Weight.of(Math.max(1, weight)));
            return instance;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot build an enchantment instance before a world is loaded", e);
        }
    }

    private static final class PreWorld {
        static final sun.misc.Unsafe UNSAFE;

        static {
            try {
                java.lang.reflect.Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
                f.setAccessible(true);
                UNSAFE = (sun.misc.Unsafe) f.get(null);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    public static AttributeModifier newModifier(String name, double amount, AttributeModifier.Operation op) {
        // 1.20.1 gave it a random id: two items whose modifiers have one name both count
        return newModifier(UUID.randomUUID(), name, amount, op);
    }

    public static AttributeModifier newModifier2(UUID id, java.util.function.Supplier<String> name, double amount, AttributeModifier.Operation op) {
        return named(new AttributeModifier(modifierId(id), amount, op), name);
    }

    public static double amount(AttributeModifier m) {
        return m.amount();
    }

    public static AttributeModifier.Operation operation(AttributeModifier m) {
        return m.operation();
    }

    public static String modifierName(AttributeModifier m) {
        LegacyAttributeModifier1201 source = LegacyAttributeModifier1201.source(m);
        if (source != null) return source.getName();
        java.util.function.Supplier<String> name = ModifierNames.OF.get(m);
        if (name == null) name = ModifierNames.BY_ID.getIfPresent(m.id());
        return name != null ? name.get() : m.id().getPath();
    }

    public static AttributeInstance getAttribute(LivingEntity e, Attribute a) {
        return e.getAttribute(holder(a));
    }

    public static double getAttributeValue(LivingEntity e, Attribute a) {
        return ForgeReach1201.valueWithoutCreative(e, holder(a));
    }

    public static double getAttributeBaseValue(LivingEntity e, Attribute a) {
        return e.getAttributeBaseValue(holder(a));
    }

    public static Attribute attributeOf(AttributeInstance i) {
        return i.getAttribute().value();
    }

    public static AttributeModifier getModifier(AttributeInstance i, UUID id) {
        return i.getModifier(modifierId(id));
    }

    public static boolean hasModifier(AttributeInstance i, AttributeModifier m) {
        return i.hasModifier(m.id());
    }

    public static void removeModifier(AttributeInstance i, UUID id) {
        i.removeModifier(modifierId(id));
    }

    public static void removeModifier(AttributeInstance i, AttributeModifier m) {
        i.removeModifier(m.id());
    }

    public static AttributeSupplier.Builder add(AttributeSupplier.Builder b, Attribute a) {
        Holder<Attribute> holder = holder(a);
        UnregisteredAttributes1201.added(holder);
        // the horse's jump, 0.7 where a mod names no value; it became every mob's in 1.20.5 and starts at 0.42
        return holder.is(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH) ? b.add(holder, OldAttributes1201.HORSE_JUMP) : b.add(holder);
    }

    public static AttributeSupplier.Builder add(AttributeSupplier.Builder b, Attribute a, double value) {
        Holder<Attribute> holder = holder(a);
        UnregisteredAttributes1201.added(holder);
        return b.add(holder, value);
    }

    // ------------------------------------------------------------------ enchantments

    public static int getItemEnchantmentLevel(LegacyEnchantment e, ItemStack stack) {
        Holder<Enchantment> h = holderOrNull(e);
        return h == null ? 0 : EnchantmentHelper.getItemEnchantmentLevel(h, stack);
    }

    public static int getEnchantmentLevel(LegacyEnchantment e, LivingEntity entity) {
        Holder<Enchantment> h = holderOrNull(e);
        return h == null ? 0 : EnchantmentHelper.getEnchantmentLevel(h, entity);
    }

    /** The unwrapped {@code Enchantments.X} (a resource key in 1.21.1, the object in 1.20.1). */
    public static LegacyEnchantment enchantment(ResourceKey<Enchantment> key) {
        java.util.Optional<? extends net.minecraft.core.HolderLookup.RegistryLookup<Enchantment>> lookup;
        try {
            lookup = MigrateContext.provider().lookup(Registries.ENCHANTMENT);
        } catch (RuntimeException noRegistries) {
            lookup = java.util.Optional.empty();
        }
        // before the data-driven registry exists (the data pack contributor asks a mod's compatibility rules): a stand-in that only knows its id
        if (lookup.isEmpty()) return LegacyEnchantment.ofId(key.location());
        return LegacyEnchantments.legacy(lookup.get().getOrThrow(key));
    }

    /** {@code EnchantmentInstance.enchantment} (a holder in 1.21.1). */
    public static LegacyEnchantment legacy(Holder<Enchantment> holder) {
        return LegacyEnchantments.legacy(holder);
    }

    /**
     * {@code BuiltInRegistries.ENCHANTMENT} is a dynamic registry in 1.21.1, and its entries are records the mod's {@code Enchantment} (the stand-in
     * {@link LegacyEnchantment}) cannot be: the reference is a view that asks the real registry of the running world on every call (1.20.1 had it as a static from the
     * start, libraries keep it in a static field while the mod is constructed; SuperMartijn642's Core Lib, Mantle's registry loadables) and hands out the legacy
     * wrappers for the values.
     */
    public static net.minecraft.core.Registry<Enchantment> enchantmentRegistry() {
        net.minecraft.core.Registry<Enchantment> view = lazyView;
        if (view == null) lazyView = view = lazyEnchantmentRegistry();
        return view;
    }

    private static volatile net.minecraft.core.Registry<Enchantment> lazyView;

    /** The ids of vanilla's enchantments (its static keys, readable without a registry). */
    static final java.util.Set<ResourceLocation> VANILLA_ENCHANTMENTS = vanillaEnchantmentIds();

    private static java.util.Set<ResourceLocation> vanillaEnchantmentIds() {
        java.util.Set<ResourceLocation> ids = new java.util.HashSet<>();
        for (java.lang.reflect.Field f : net.minecraft.world.item.enchantment.Enchantments.class.getFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != net.minecraft.resources.ResourceKey.class) continue;
            try {
                ids.add(((net.minecraft.resources.ResourceKey<?>) f.get(null)).location());
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // not a key
            }
        }
        return java.util.Set.copyOf(ids);
    }

    /** Enchantment ids 1.21 renamed (1.20.1 name to 1.21.1 name). */
    private static final java.util.Map<ResourceLocation, ResourceLocation> RENAMED_ENCHANTMENTS = java.util.Map.of(
            ResourceLocation.withDefaultNamespace("sweeping"), ResourceLocation.withDefaultNamespace("sweeping_edge"));

    public static Object renamedEnchantmentId(Object arg) {
        if (arg instanceof ResourceLocation l) {
            ResourceLocation to = RENAMED_ENCHANTMENTS.get(l);
            return to != null ? to : l;
        }
        if (arg instanceof net.minecraft.resources.ResourceKey<?> k && k.registry().equals(Registries.ENCHANTMENT.location())) {
            ResourceLocation to = RENAMED_ENCHANTMENTS.get(k.location());
            return to != null ? net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, to) : k;
        }
        return arg;
    }

    private static ResourceLocation idOf(Object arg) {
        if (arg instanceof ResourceLocation l) return l;
        if (arg instanceof net.minecraft.resources.ResourceKey<?> k) return k.location();
        return null;
    }

    @SuppressWarnings("unchecked")
    private static net.minecraft.core.Registry<Enchantment> lazyEnchantmentRegistry() {
        return (net.minecraft.core.Registry<Enchantment>) java.lang.reflect.Proxy.newProxyInstance(net.minecraft.core.Registry.class.getClassLoader(),
                new Class<?>[] {net.minecraft.core.Registry.class}, (proxy, method, args) -> {
                    String name = method.getName();
                    if (name.equals("key") && method.getParameterCount() == 0) return Registries.ENCHANTMENT;
                    // an id 1.21 renamed, read from a mod's config or code: the 1.20.1 registry knew it under that name
                    if (args != null && args.length == 1) args[0] = renamedEnchantmentId(args[0]);
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (name) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> "lazy enchantment registry";
                        };
                    }
                    // the registry's name codec, often kept in a static field built while mods load: one that finds vanilla and native enchantments
                    // too (data-driven in 1.21.1, never in the legacy registry), then and once a world exists, as ForgeRegistries.ENCHANTMENTS does
                    if (name.equals("byNameCodec") && method.getParameterCount() == 0) {
                        return legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.getCodec();
                    }
                    // a wrapper knows its own id: answered without the registry, which does not exist before the first datapack load (Quark's
                    // AncientTomesModule lists the enchantments' ids in its static initializer, during mod construction)
                    if (args != null && args.length == 1 && args[0] instanceof LegacyEnchantment e) {
                        // a mod's own enchantment wraps nothing: its id is the one it registered under
                        ResourceLocation id = e.wrappedId() != null ? e.wrappedId() : LegacyEnchantments.idOf(e);
                        if (name.equals("getKey")) return id;
                        if (name.equals("getResourceKey")) return id == null ? java.util.Optional.empty()
                                : java.util.Optional.of(net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, id));
                    }
                    try {
                        java.util.Optional<net.minecraft.core.Registry<Enchantment>> found = MigrateContext.registries().registry(Registries.ENCHANTMENT);
                        if (found.isEmpty()) {
                            // before a world exists (a mod's constructor or config load): 1.21.1 has no enchantment registry yet, only the legacy
                            // mods' own enchantments (LegacyEnchantments.REGISTRY) exist; the vanilla ones join once the world's registries load
                            if (args != null && args.length == 1 && idOf(args[0]) != null && (name.equals("get") || name.equals("getOptional"))) {
                                LegacyEnchantment own = LegacyEnchantments.REGISTRY.get(idOf(args[0]));
                                // 1.20.1's vanilla enchantments were static registry entries, there from the start: a mod's config listing them by id
                                // (read at load) found them. A wrapper by id stands in until the world's registry binds it (equal by id to the later one)
                                if (own == null && VANILLA_ENCHANTMENTS.contains(idOf(args[0]))) own = LegacyEnchantment.ofId(idOf(args[0]));
                                return name.equals("get") ? own : java.util.Optional.ofNullable(own);
                            }
                            if (args != null && args.length == 1 && idOf(args[0]) != null && name.equals("containsKey")
                                    && VANILLA_ENCHANTMENTS.contains(idOf(args[0]))) {
                                return true;
                            }
                            if (args != null && args.length == 1 && name.equals("getKey") && args[0] instanceof LegacyEnchantment e)
                                return e.wrappedId() != null ? e.wrappedId() : LegacyEnchantments.idOf(e);
                            return method.invoke(LegacyEnchantments.REGISTRY, args);
                        }
                        net.minecraft.core.Registry<Enchantment> real = found.get();
                        // numeric ids (a mod's packet writes getId(enchantment) and reads byId(id), as with 1.20.1's static registry): the wrapper
                        // answers the id of the entry it stands for, and an id reads back as the wrapper (before: -1, the reader failed and the
                        // client was disconnected)
                        if (args != null && args.length == 1 && (name.equals("getId") || name.equals("getIdOrThrow")) && args[0] instanceof LegacyEnchantment e) {
                            ResourceLocation id = e.wrappedId() != null ? e.wrappedId() : LegacyEnchantments.idOf(e);
                            Enchantment entry = id == null ? null : real.get(id);
                            int number = entry == null ? -1 : real.getId(entry);
                            if (number == -1 && name.equals("getIdOrThrow")) throw new IllegalArgumentException("Can't find id for '" + id + "' in map " + real);
                            return number;
                        }
                        if (args == null && name.equals("asHolderIdMap")) return RegistryNumbers1201.enchantmentHolders(real);
                        if (args != null && args.length == 1 && (name.equals("byId") || name.equals("byIdOrThrow")) && args[0] instanceof Integer n) {
                            Enchantment entry = real.byId(n);
                            LegacyEnchantment e = entry == null ? null : real.getResourceKey(entry).map(k -> LegacyEnchantments.lookupLegacy(k.location())).orElse(null);
                            if (e != null || name.equals("byId")) return e;
                            throw new IllegalArgumentException("No value with id " + n);
                        }
                        if (name.equals("wrapAsHolder") && args != null && args.length == 1 && args[0] instanceof LegacyEnchantment e) {
                            // the registry's own holder, which has the tags; asked for the wrapper the registry made one without
                            ResourceLocation id = e.wrappedId() != null ? e.wrappedId() : LegacyEnchantments.idOf(e);
                            var entry = id == null ? null : real.getHolder(id).orElse(null);
                            return entry == null ? net.minecraft.core.Holder.direct(e) : legacyValued(entry);
                        }
                        if (args != null && args.length == 1) {
                            ResourceLocation id = idOf(args[0]);
                            if (id != null && name.equals("get")) return LegacyEnchantments.lookupLegacy(id);
                            if (id != null && name.equals("getOptional")) return java.util.Optional.ofNullable(LegacyEnchantments.lookupLegacy(id));
                        }
                        // Iterable's own forEach and spliterator also iterate: a default method reaches the handler and would hand out vanilla
                        // Enchantments (a ClassCastException where the mod expects its legacy type)
                        boolean iterate = args == null && (name.equals("iterator") || name.equals("stream") || name.equals("spliterator"))
                                || args != null && args.length == 1 && name.equals("forEach") && args[0] instanceof java.util.function.Consumer;
                        if (iterate) {
                            java.util.List<Object> all = new java.util.ArrayList<>();
                            for (ResourceLocation id : real.keySet()) {
                                LegacyEnchantment e = LegacyEnchantments.lookupLegacy(id);
                                if (e != null) all.add(e);
                            }
                            if (name.equals("forEach")) {
                                all.forEach((java.util.function.Consumer<Object>) args[0]);
                                return null;
                            }
                            if (name.equals("spliterator")) return all.spliterator();
                            return name.equals("iterator") ? all.iterator() : all.stream();
                        }
                        if (args != null && args.length == 1 && name.equals("getTagOrEmpty")) {
                            // the holders of a tag hand out the legacy wrappers too (Mantle's tag value streams map Holder::value), like the iteration
                            java.util.List<net.minecraft.core.Holder<Enchantment>> holders = new java.util.ArrayList<>();
                            for (net.minecraft.core.Holder<Enchantment> h : real.getTagOrEmpty((net.minecraft.tags.TagKey<Enchantment>) args[0]))
                                holders.add(legacyValued(h));
                            return holders;
                        }
                        if (args == null && name.equals("entrySet")) {
                            // key-value pairs with the legacy wrappers as values, like the iteration above
                            java.util.Set<java.util.Map.Entry<net.minecraft.resources.ResourceKey<Enchantment>, Object>> entries = new java.util.LinkedHashSet<>();
                            for (net.minecraft.resources.ResourceKey<Enchantment> key : real.registryKeySet()) {
                                LegacyEnchantment e = LegacyEnchantments.lookupLegacy(key.location());
                                if (e != null) entries.add(java.util.Map.entry(key, e));
                            }
                            return java.util.Collections.unmodifiableSet(entries);
                        }
                        return method.invoke(real, args);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    /** A holder of the real registry whose {@code value()} is the legacy wrapper (what a 1.20.1 mod's code casts it to); everything else is the holder's. */
    @SuppressWarnings("unchecked")
    static net.minecraft.core.Holder<Enchantment> legacyValued(net.minecraft.core.Holder<Enchantment> real) {
        java.util.Optional<net.minecraft.resources.ResourceKey<Enchantment>> key = real.unwrapKey();
        LegacyEnchantment legacy = key.map(k -> LegacyEnchantments.lookupLegacy(k.location())).orElse(null);
        if (legacy == null) return real;
        return (net.minecraft.core.Holder<Enchantment>) java.lang.reflect.Proxy.newProxyInstance(net.minecraft.core.Holder.class.getClassLoader(),
                new Class<?>[] {net.minecraft.core.Holder.class}, (proxy, method, args) -> {
                    if (method.getName().equals("value") && method.getParameterCount() == 0) return legacy;
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "hashCode" -> real.hashCode();
                            case "equals" -> args[0] == proxy || real.equals(args[0]);
                            default -> real.toString();
                        };
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    // ------------------------------------------------------------------ game events

    public static void gameEvent(net.minecraft.world.level.LevelAccessor level, Entity source, GameEvent event, BlockPos pos) {
        level.gameEvent(source, holder(event), pos);
    }

    public static void gameEvent(net.minecraft.world.level.LevelAccessor level, Entity source, GameEvent event, net.minecraft.world.phys.Vec3 pos) {
        level.gameEvent(source, holder(event), pos);
    }

    public static void gameEvent(net.minecraft.world.level.LevelAccessor level, GameEvent event, net.minecraft.world.phys.Vec3 pos, GameEvent.Context ctx) {
        level.gameEvent(holder(event), pos, ctx);
    }

    public static void gameEvent(net.minecraft.world.level.LevelAccessor level, GameEvent event, BlockPos pos, GameEvent.Context ctx) {
        level.gameEvent(holder(event), pos, ctx);
    }

    public static void gameEvent(Entity source, GameEvent event) {
        source.gameEvent(holder(event));
    }

    public static void gameEvent(Entity source, GameEvent event, Entity cause) {
        source.gameEvent(holder(event), cause);
    }
    /**
     * {@code (Supplier) value} in a translated mod (Mc1201Migration rewrites the cast): Forge's {@code Holder} was a {@code Supplier} ({@code get()}
     * answered {@code value()}), so 1.19.2/1.20.1 mods kept {@code IForgeRegistry.getDelegate(..)} holders in {@code Supplier} lists and cast them back.
     * A 1.21.1 holder is not one: it is wrapped in a supplier of its value; anything else is cast as before (a ClassCastException where it was one).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.function.Supplier supplier(Object value) {
        if (value instanceof Holder<?> holder && !(value instanceof java.util.function.Supplier<?>)) return holder::value;
        return (java.util.function.Supplier) value;
    }

    /** {@code value instanceof Supplier} in a translated mod: a holder counts, as on Forge (see {@link #supplier}). */
    public static boolean isSupplier(Object value) {
        return value instanceof java.util.function.Supplier<?> || value instanceof Holder<?>;
    }
    /**
     * {@code Registry.registryKeySet()}: on the root registry, also the keys of registries 1.20.1 had built in that 1.21.1 made data driven and the layer
     * still serves as a registry ({@link #enchantmentRegistry}). Code that sets something up per built-in registry (a script engine's type conversion per
     * registry's object class) covered enchantments in 1.20.1. Other registries answer as they are.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.Set registryKeySet(net.minecraft.core.Registry<?> registry) {
        java.util.Set own = registry.registryKeySet();
        if (registry != BuiltInRegistries.REGISTRY || own.contains(Registries.ENCHANTMENT)) return own;
        java.util.Set all = new java.util.LinkedHashSet(own);
        all.add(Registries.ENCHANTMENT);
        return java.util.Collections.unmodifiableSet(all);
    }

    /** {@code Registry.get(key)}: the root registry answers the enchantment key with the layer's view ({@link #registryKeySet} names it). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object registryGet(net.minecraft.core.Registry registry, ResourceKey key) {
        if (registry == BuiltInRegistries.REGISTRY && key != null && dataRegistryView(key.location()) != null) {
            Object own = registry.get(key);
            return own != null ? own : dataRegistryView(key.location());
        }
        Object particle = key == null ? null : EffectParticles1201.inRegistry(registry, key.location());
        return particle != null ? particle : registry.get(key);
    }

    /** {@code Registry.get(name)}: as {@link #registryGet}; the root registry of 1.18.2 to 1.20.1 held the enchantments' registry under its name. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object registryGet(net.minecraft.core.Registry registry, net.minecraft.resources.ResourceLocation name) {
        Object particle = EffectParticles1201.inRegistry(registry, name);
        if (particle != null) return particle;
        // a mod's own painting or banner pattern before a world exists: the view does not hold it, and the painting one would answer its default
        Object recorded = DataDrivenEntries1201.recorded(registry, name);
        if (recorded != null) return recorded;
        Object own = registry.get(name);
        return own == null && registry == BuiltInRegistries.REGISTRY ? dataRegistryView(name) : own;
    }

    /** The view standing for the registry {@code name} that 1.20.1 had built in and 1.21.1 fills from data, or null. */
    private static net.minecraft.core.Registry<?> dataRegistryView(net.minecraft.resources.ResourceLocation name) {
        if (Registries.ENCHANTMENT.location().equals(name)) return enchantmentRegistry();
        if (Registries.PAINTING_VARIANT.location().equals(name)) return RoundCompat.paintingVariants();
        if (Registries.BANNER_PATTERN.location().equals(name)) return Round4Compat.bannerPatternRegistry();
        return null;
    }

    /**
     * {@code Registry.forEach} of a translated Fabric mod: on the root registry, also the registries 1.20.1 had built in that are data now (their views).
     * A registration library registers per registry it finds there (Registrate): without them a mod's enchantments were never made.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void rootForEach(net.minecraft.core.Registry registry, java.util.function.Consumer action) {
        registry.forEach(action);
        if (registry != BuiltInRegistries.REGISTRY) return;
        for (ResourceKey<?> key : java.util.List.of(Registries.ENCHANTMENT, Registries.PAINTING_VARIANT, Registries.BANNER_PATTERN)) {
            if (!BuiltInRegistries.REGISTRY.containsKey(key.location())) action.accept(dataRegistryView(key.location()));
        }
    }

    /** {@code Registry.containsKey(name)}: as {@link #registryGet}; a name the game renamed since ({@code minecraft:grass}) is there too, as get finds it. */
    public static boolean registryContainsKey(net.minecraft.core.Registry<?> registry, net.minecraft.resources.ResourceLocation name) {
        return registry.containsKey(name) || name != null && registry.containsKey(registry.resolve(name)) || EffectParticles1201.inRegistry(registry, name) != null
                || registry == BuiltInRegistries.REGISTRY && name != null && dataRegistryView(name) != null;
    }

    /** {@code Registry.getOptional(key)}: as {@link #registryGet}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.Optional registryGetOptional(net.minecraft.core.Registry registry, ResourceKey key) {
        if (registry == BuiltInRegistries.REGISTRY && key != null && dataRegistryView(key.location()) != null) return java.util.Optional.ofNullable(registryGet(registry, key));
        Object particle = key == null ? null : EffectParticles1201.inRegistry(registry, key.location());
        return particle != null ? java.util.Optional.of(particle) : registry.getOptional(key);
    }

    /**
     * Forge's {@code IForgeItemStack.getAllEnchantments()}: every enchantment on the stack, the item's own included, as the 1.20.1 map. NeoForge 1.21.1
     * asks for the enchantment registry ({@code getAllEnchantments(lookup)}): the running game's, else the stack's stored enchantments alone.
     */
    public static java.util.Map<LegacyEnchantment, Integer> allEnchantments(ItemStack stack) {
        net.minecraft.world.item.enchantment.ItemEnchantments all;
        try {
            var lookup = MigrateContext.provider().lookup(net.minecraft.core.registries.Registries.ENCHANTMENT);
            all = lookup.isPresent() ? stack.getAllEnchantments(lookup.get()) : stack.getTagEnchantments();
        } catch (RuntimeException e) {
            all = stack.getTagEnchantments();
        }
        java.util.Map<LegacyEnchantment, Integer> out = new java.util.LinkedHashMap<>();
        for (var e : all.entrySet()) out.put(LegacyEnchantments.legacy(e.getKey()), e.getIntValue());
        return out;
    }

    /**
     * Forge 1.20.1's {@code new AnyHolderSet(registry)}: NeoForge 1.21.1 builds it from the registry's lookup ({@code registry.asLookup()}), which
     * answers the same holders.
     */
    public static <T> net.minecraft.core.HolderLookup.RegistryLookup<T> registryLookup(net.minecraft.core.Registry<T> registry) {
        return registry.asLookup();
    }
}
