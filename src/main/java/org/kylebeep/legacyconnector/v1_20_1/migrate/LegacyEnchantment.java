package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Stands in for the 1.20.1 {@code Enchantment} class in translated mods. In 1.21.1 an enchantment is a final record read from a data pack, so a mod's
 * subclass (cost methods, compatibility, category) cannot link. The subclass extends this class instead; {@link LegacyEnchantments} registers it in a registry of
 * its own and writes the data pack entry (costs, supported items, exclusive set) from its methods, so the enchantment exists in the game under the mod's id and
 * the mod's code finds its level on stacks through {@link #holder()}. The damage, protection and after-hit hooks of a mod's own enchantment are asked by
 * {@link LegacyEnchantmentViews}. For the vanilla enchantments this is a thin wrapper around the data-driven entry ({@link #of(Holder)}).
 */
public class LegacyEnchantment {
    /** 1.20.1's rarity (a weight in the enchanting table). */
    public enum Rarity {
        COMMON(10),
        UNCOMMON(5),
        RARE(2),
        VERY_RARE(1);

        private final int weight;

        Rarity(int weight) {
            this.weight = weight;
        }

        public int getWeight() {
            return weight;
        }
    }

    /**
     * Public and not final: legacy access transformers widen vanilla's {@code Enchantment.rarity} ({@code public-f}), and mods read and write it
     * (Apotheosis sets each enchantment's rarity from its config); the weight in the generated enchantment data is read from it.
     */
    public Rarity rarity;
    public LegacyEnchantmentCategory category;
    /** Public and not final: mods write it (TC widens the fire/blast protection slots through an access transformer). */
    public EquipmentSlot[] slots;
    protected String descriptionId; // protected as in vanilla 1.20.1: subclasses set it (Mending overrides)
    private Holder<Enchantment> vanilla;

    protected LegacyEnchantment(Rarity rarity, LegacyEnchantmentCategory category, EquipmentSlot[] slots) {
        this.rarity = rarity;
        this.category = category;
        this.slots = slots;
    }

    /** One view per entry, keyed by the entry's value (identity, weak): a mod's replacement under the same id gets its own view. */
    private static final Map<Enchantment, LegacyEnchantment> VIEWS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * The 1.20.1 enchantment object of an entry of the data-driven registry: one per entry, of the stand-in class 1.20.1 had for it ({@code sharpness} is a
     * {@link LegacyDamageEnchantment}), answering from the entry's data. Legacy mixins into the stand-ins apply to these views, and the 1.21.1 engine asks
     * them where 1.20.1 asked the enchantment ({@code EnchantmentViews1201Mixin}), so a mixin's change reaches the game.
     */
    public static LegacyEnchantment of(Holder<Enchantment> holder) {
        Enchantment value;
        try {
            value = holder.value();
        } catch (RuntimeException e) {
            return view(holder);
        }
        return VIEWS.computeIfAbsent(value, v -> view(holder));
    }

    private static LegacyEnchantment view(Holder<Enchantment> holder) {
        ResourceLocation id = holder.unwrapKey().map(ResourceKey::location).orElse(null);
        LegacyEnchantment e = LegacyEnchantmentViews.create(id);
        if (e == null) e = new LegacyEnchantment(Rarity.COMMON, categoryOf(id), new EquipmentSlot[0]);
        e.vanilla = holder;
        try {
            Enchantment.EnchantmentDefinition d = holder.value().definition();
            e.rarity = LegacyEnchantmentViews.rarityOf(d.weight());
            java.util.List<EquipmentSlot> slots = new java.util.ArrayList<>();
            for (EquipmentSlot slot : EquipmentSlot.values()) for (var group : d.slots()) if (group.test(slot) && !slots.contains(slot)) slots.add(slot);
            e.slots = slots.toArray(new EquipmentSlot[0]);
        } catch (RuntimeException ignored) {
            // an unbound holder: 1.20.1's defaults stay
        }
        return e;
    }

    /** The view of an entry by its value (an existing view, or one through the running game's registry); null when the value is in no registry. */
    static LegacyEnchantment viewOf(Enchantment value) {
        LegacyEnchantment v = VIEWS.get(value);
        if (v != null) return v;
        try {
            var live = MigrateContext.registries().registry(Registries.ENCHANTMENT);
            if (live.isEmpty()) return null;
            Holder<Enchantment> h = live.get().wrapAsHolder(value);
            return h.unwrapKey().isPresent() ? of(h) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Whether this object is the view of a data-driven entry ({@link #of}); its methods then answer from the entry, a subclass's 1.20.1 values do not. */
    protected final boolean mcc$isView() {
        return vanilla != null;
    }

    /**
     * The category a vanilla enchantment had in 1.20.1 (mods read {@code enchantment.category}: it was never null). The mace's enchantments, which
     * 1.20.1 did not have, have the mace's own: a mod that goes by the category alone offered Breach for a helmet. Any other (a data pack's) gets
     * {@code BREAKABLE}; what it applies to is still its own supported items ({@code canEnchant}).
     */
    static LegacyEnchantmentCategory categoryOf(ResourceLocation id) {
        if (id == null || !id.getNamespace().equals("minecraft")) return LegacyEnchantmentCategory.BREAKABLE;
        return switch (id.getPath()) {
            case "protection", "fire_protection", "blast_protection", "projectile_protection" -> LegacyEnchantmentCategory.ARMOR;
            case "feather_falling", "depth_strider", "frost_walker", "soul_speed" -> LegacyEnchantmentCategory.ARMOR_FEET;
            case "swift_sneak" -> LegacyEnchantmentCategory.ARMOR_LEGS;
            case "thorns" -> LegacyEnchantmentCategory.ARMOR_CHEST;
            case "respiration", "aqua_affinity" -> LegacyEnchantmentCategory.ARMOR_HEAD;
            case "binding_curse" -> LegacyEnchantmentCategory.WEARABLE;
            case "vanishing_curse" -> LegacyEnchantmentCategory.VANISHABLE;
            case "sharpness", "smite", "bane_of_arthropods", "knockback", "fire_aspect", "looting", "sweeping_edge", "sweeping" -> LegacyEnchantmentCategory.WEAPON;
            case "efficiency", "silk_touch", "fortune" -> LegacyEnchantmentCategory.DIGGER;
            case "power", "punch", "flame", "infinity" -> LegacyEnchantmentCategory.BOW;
            case "luck_of_the_sea", "lure" -> LegacyEnchantmentCategory.FISHING_ROD;
            case "loyalty", "impaling", "riptide", "channeling" -> LegacyEnchantmentCategory.TRIDENT;
            case "multishot", "quick_charge", "piercing" -> LegacyEnchantmentCategory.CROSSBOW;
            case "density", "breach", "wind_burst" -> LegacyEnchantmentCategory.MACE;
            default -> LegacyEnchantmentCategory.BREAKABLE;   // unbreaking, mending
        };
    }

    /**
     * {@code Enchantment.byId(int)}: the enchantment with that numeric registry id, or null. APPROXIMATION: the numbering is that of the legacy enchantment
     * registry of this layer (mod enchantments in registration order), not 1.20.1's vanilla numbering (vanilla enchantments are data now).
     */
    public static LegacyEnchantment byId(int id) {
        return LegacyEnchantments.REGISTRY.byId(id);
    }

    /** A stand-in for an enchantment that is known by id only (no registry yet): equal to every other stand-in and wrapper of the id. */
    public static LegacyEnchantment ofId(ResourceLocation id) {
        return BY_ID.computeIfAbsent(id, ById::new);
    }

    /**
     * One stand-in per id: a mod that writes {@code Enchantments.X.rarity} or {@code slots} while it loads writes to this object, and the generated data
     * reads it back ({@link VanillaEnchantmentSetup}).
     */
    private static final java.util.Map<ResourceLocation, ById> BY_ID = new java.util.concurrent.ConcurrentHashMap<>();

    /** The stand-ins handed out so far (the generated data pack reads their written rarity and slots). */
    static Iterable<LegacyEnchantment> standIns() {
        return new java.util.ArrayList<>(BY_ID.values());
    }

    /**
     * An enchantment named by id before a world exists (1.20.1 enchantments were static, so a mod could look one up while it loaded; in 1.21.1 they are
     * data of a world). It binds to the entry of the running game's registry on every call, so it follows each new world (single-player world switches)
     * and server. Unbound (no world yet, or the world has no such enchantment) it answers as an enchantment that does nothing: level 1, no curse, no
     * treasure, 1.20.1's costs, and for a vanilla id its 1.20.1 category (so a mod's item test still holds), for any other id no item.
     */
    static final class ById extends LegacyEnchantment {
        private final ResourceLocation id;
        private final ResourceKey<Enchantment> key;

        ById(ResourceLocation id) {
            super(Rarity.COMMON, categoryOf(id), new EquipmentSlot[0]);
            this.id = id;
            this.key = ResourceKey.create(Registries.ENCHANTMENT, id);
            // a vanilla id starts with vanilla's rarity and slots, so a mod's read sees them and only a real write changes the generated data
            Holder.Reference<Enchantment> v = VanillaEnchantmentSetup.vanilla(id);
            if (v != null) {
                this.rarity = LegacyEnchantmentViews.rarityOf(v.value().definition().weight());
                this.slots = VanillaEnchantmentSetup.slotsOf(v.value().definition()).toArray(new EquipmentSlot[0]);
            }
        }

        /** The entry of the running game's registry, or null (no world yet, or none of this id). */
        Holder<Enchantment> bound() {
            try {
                return MigrateContext.registries().registry(Registries.ENCHANTMENT).flatMap(r -> r.getHolder(key)).orElse(null);
            } catch (RuntimeException e) {
                return null;
            }
        }

        @Override
        public ResourceLocation wrappedId() {
            return id;
        }

        @Override
        public int getMaxLevel() {
            Holder<Enchantment> h = bound();
            return h == null ? super.getMaxLevel() : h.value().getMaxLevel();
        }

        @Override
        public int getMinCost(int level) {
            Holder<Enchantment> h = bound();
            return h == null ? super.getMinCost(level) : h.value().getMinCost(level);
        }

        @Override
        public int getMaxCost(int level) {
            Holder<Enchantment> h = bound();
            return h == null ? super.getMaxCost(level) : h.value().getMaxCost(level);
        }

        @Override
        public boolean canEnchant(ItemStack stack) {
            Holder<Enchantment> h = bound();
            if (h != null) return stack.is(h.value().definition().supportedItems());
            return "minecraft".equals(id.getNamespace()) && super.canEnchant(stack);
        }

        @Override
        public boolean isCurse() {
            Holder<Enchantment> h = bound();
            return h != null && h.is(net.minecraft.tags.EnchantmentTags.CURSE);
        }

        @Override
        public boolean isTreasureOnly() {
            Holder<Enchantment> h = bound();
            return h != null && h.is(net.minecraft.tags.EnchantmentTags.TREASURE);
        }

        @Override
        protected boolean checkCompatibility(LegacyEnchantment other) {
            if (equals(other)) return false;
            Holder<Enchantment> h = bound();
            if (h == null) return true;
            try {
                return Enchantment.areCompatible(h, other.holder());
            } catch (RuntimeException e) {
                return true;
            }
        }

        @Override
        public String getDescriptionId() {
            return Util.makeDescriptionId("enchantment", id);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof LegacyEnchantment other && id.equals(other.wrappedId());
        }

        @Override
        public int hashCode() {
            return id.hashCode();
        }

        @Override
        public String toString() {
            return "Enchantment{" + id + "}";
        }
    }

    // ------------------------------------------------------------------ the 1.20.1 surface

    public Rarity getRarity() {
        return rarity;
    }

    public EquipmentSlot[] mcc$slots() {
        return slots;
    }

    public Map<EquipmentSlot, ItemStack> getSlotItems(LivingEntity entity) {
        Map<EquipmentSlot, ItemStack> map = new java.util.EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : slots) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty()) map.put(slot, stack);
        }
        return map;
    }

    /** 1.13.2 {@code getEntityEquipment(entity)}: the stacks in the enchantment's slots, a list then (1.14 made it a map by slot). */
    public java.util.List<ItemStack> func_185260_a(LivingEntity entity) {
        return new java.util.ArrayList<>(getSlotItems(entity).values());
    }

    public int getMinLevel() {
        return 1;
    }

    public int getMaxLevel() {
        return vanilla != null ? vanilla.value().getMaxLevel() : 1;
    }

    public int getMinCost(int level) {
        return vanilla != null ? vanilla.value().getMinCost(level) : 1 + level * 10;
    }

    public int getMaxCost(int level) {
        return vanilla != null ? vanilla.value().getMaxCost(level) : getMinCost(level) + 5;
    }

    public int getDamageProtection(int level, DamageSource source) {
        return 0;
    }

    public float getDamageBonus(int level, LegacyMobType type) {
        return 0.0F;
    }

    /** Forge 1.20.1's stack-aware form; the default asks the two-argument method (an enchantment overrides either). */
    public float getDamageBonus(int level, LegacyMobType type, net.minecraft.world.item.ItemStack stack) {
        return getDamageBonus(level, type);
    }

    public final boolean isCompatibleWith(LegacyEnchantment other) {
        return checkCompatibility(other) && other.checkCompatibility(this);
    }

    protected boolean checkCompatibility(LegacyEnchantment other) {
        if (vanilla != null) {
            if (equals(other)) return false;
            try {
                return !vanilla.value().exclusiveSet().contains(other.holder());
            } catch (RuntimeException e) {
                return true;
            }
        }
        return this != other;
    }

    /**
     * Whether an enchantment is a mod's own object. The data of a vanilla entry names no such enchantment, so a view answers about it by 1.20.1's rule of
     * its class (sharpness refused every {@code DamageEnchantment}).
     */
    protected static boolean mcc$ofAMod(LegacyEnchantment other) {
        return other != null && !other.mcc$isView() && other.wrappedId() == null;
    }

    /** Calls the mod's (protected) compatibility check for the pack generator. */
    boolean mcc$checkCompatibility(LegacyEnchantment other) {
        return checkCompatibility(other);
    }

    protected String getOrCreateDescriptionId() {
        if (descriptionId == null) descriptionId = Util.makeDescriptionId("enchantment", LegacyEnchantments.idOf(this));
        return descriptionId;
    }

    public String getDescriptionId() {
        if (vanilla != null) return Util.makeDescriptionId("enchantment", wrappedId());
        return getOrCreateDescriptionId();
    }

    public Component getFullname(int level) {
        MutableComponent name = Component.translatable(getDescriptionId());
        name.withStyle(isCurse() ? ChatFormatting.RED : ChatFormatting.GRAY);
        if (level != 1 || getMaxLevel() != 1) name.append(CommonComponents.SPACE).append(Component.translatable("enchantment.level." + level));
        return name;
    }

    public boolean canEnchant(ItemStack stack) {
        if (vanilla != null) return stack.is(vanilla.value().definition().supportedItems());
        // Forge: the enchanting table's rule, unless the enchantment widens or narrows it
        return canApplyAtEnchantingTable(stack);
    }

    /**
     * Forge's {@code Enchantment.canApplyAtEnchantingTable(stack)}: asks the item, whose default is the primary-item test. A mod's own enchantment answers
     * by its category while its entry is being written or no world has it yet: the entry's items come from this method.
     */
    public boolean canApplyAtEnchantingTable(ItemStack stack) {
        if (vanilla == null && (PACK_BUILD.get() || !LegacyEnchantments.liveRegistry())) return category != null && category.canEnchant(stack.getItem());
        Holder<Enchantment> h;
        try {
            h = holder();
        } catch (IllegalStateException e) { // the world has no entry for it (removed by a data pack)
            return category != null && category.canEnchant(stack.getItem());
        }
        return stack.getItem().isPrimaryItemFor(stack, h) || category != null && category.added() && category.canEnchant(stack.getItem());
    }

    public void doPostAttack(LivingEntity attacker, Entity target, int level) {
    }

    public void doPostHurt(LivingEntity victim, Entity attacker, int level) {
    }

    public boolean isTreasureOnly() {
        return vanilla != null && tagged(net.minecraft.tags.EnchantmentTags.TREASURE);
    }

    public boolean isCurse() {
        return vanilla != null && tagged(net.minecraft.tags.EnchantmentTags.CURSE);
    }

    public boolean isTradeable() {
        return vanilla == null || tagged(net.minecraft.tags.EnchantmentTags.TRADEABLE);
    }

    public boolean isDiscoverable() {
        return vanilla == null || tagged(net.minecraft.tags.EnchantmentTags.ON_RANDOM_LOOT);
    }

    /** While the generated pack is built ({@link LegacyEnchantments#contribute}): no world has bound tags yet, a view answers from vanilla's own tag files. */
    static final ThreadLocal<Boolean> PACK_BUILD = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private boolean tagged(net.minecraft.tags.TagKey<Enchantment> tag) {
        if (PACK_BUILD.get()) {
            ResourceLocation id = vanilla.unwrapKey().map(ResourceKey::location).orElse(null);
            return id != null && VanillaEnchantmentTags.contains(tag.location().getPath(), id.toString());
        }
        return vanilla.is(tag);
    }

    /** The holders of vanilla's own enchantment entries, without a world ({@link LegacyEnchantments#contribute}). */
    static net.minecraft.core.HolderLookup.RegistryLookup<Enchantment> builtInEnchantments() {
        return net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
    }

    /** Forge 36's {@code getTags()}: the ids of the enchantment tags this enchantment is in (none while no world has bound them). */
    public java.util.Set<ResourceLocation> getTags() {
        try {
            return holder().tags().map(net.minecraft.tags.TagKey::location).collect(java.util.stream.Collectors.toUnmodifiableSet());
        } catch (IllegalStateException e) {
            return java.util.Set.of();
        }
    }

    public boolean isAllowedOnBooks() {
        return true;
    }

    /**
     * Forge 43's {@code Enchantment.allowedInCreativeTab(book, tab)}: whether the enchanted book of this enchantment is listed in the 1.19.2 tab
     * (not when it is not allowed on books; the search tab lists every enchantment with a category; any other tab one of its categories).
     */
    public boolean allowedInCreativeTab(net.minecraft.world.item.Item book, org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyCreativeModeTab1192 tab) {
        if (!isAllowedOnBooks()) return false;
        if (tab == org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyCreativeModeTab1192.TAB_SEARCH) return category != null;
        return tab.hasEnchantmentCategory(category);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (vanilla == null || !(o instanceof LegacyEnchantment other)) return false;
        if (vanilla.equals(other.vanilla)) return true;
        // a stand-in taken by id while mods loaded (ById) is the same enchantment as the world's entry of that id
        ResourceLocation id = wrappedId();
        return id != null && id.equals(other.wrappedId());
    }

    @Override
    public int hashCode() {
        if (vanilla == null) return System.identityHashCode(this);
        ResourceLocation id = wrappedId();
        return id != null ? id.hashCode() : vanilla.hashCode();
    }

    // ------------------------------------------------------------------ bridge to 1.21.1

    /** The id of the data-driven entry this wraps (a vanilla or native enchantment), or null for an enchantment a mod registered itself. */
    public ResourceLocation wrappedId() {
        return vanilla == null ? null : vanilla.unwrapKey().map(ResourceKey::location).orElse(null);
    }

    /** The holder of this enchantment in the running game's data-driven registry. */
    /**
     * 1.16's {@code Enchantment.isIn(ITag<Enchantment>)} ({@code tag.contains(this)}): a named tag is asked through this enchantment's registry entry
     * (the tag holds entries of the data-driven registry); any other tag is asked for this object.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public boolean isIn(org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171<?> tag) {
        if (tag == null) return false;
        if (tag instanceof org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171<?> named) {
            try {
                Holder<Enchantment> h = holder();
                if (h != null) return h.is((net.minecraft.tags.TagKey<Enchantment>) (net.minecraft.tags.TagKey) named.key());
            } catch (RuntimeException e) {
                return false;   // not registered, or an unbound holder: in no tag yet
            }
        }
        return ((org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171) tag).contains(this);
    }

    public Holder<Enchantment> holder() {
        if (vanilla != null) return vanilla;
        // a stand-in known by id only (a vanilla enchantment named before any registry existed) answers through that id
        ResourceLocation wrapped = wrappedId();
        ResourceLocation id = wrapped != null ? wrapped : LegacyEnchantments.idOf(this);
        if (id == null) throw new IllegalStateException("enchantment " + getClass().getName() + " is not registered");
        ResourceKey<Enchantment> key = ResourceKey.create(Registries.ENCHANTMENT, id);
        var live = MigrateContext.registries().registry(Registries.ENCHANTMENT);
        if (live.isPresent()) return live.get().getHolderOrThrow(key);
        // no world yet (a mod building an enchanted display stack while it loads): a vanilla id resolves against the built-in vanilla entries. APPROXIMATION:
        // that holder belongs to a registry of its own, so a world compares it by key only (codecs and tooltips work, an identity lookup does not)
        if (wrapped != null) {
            var builtIn = BuiltInEnchantments.LOOKUP.lookupOrThrow(Registries.ENCHANTMENT).get(key);
            if (builtIn.isPresent()) return builtIn.get();
        }
        throw new IllegalStateException("enchantment " + id + " has no registry yet (no world is loaded)");
    }

    /** Vanilla's own enchantment entries, built once on first need when a holder is asked for before any world exists. */
    private static final class BuiltInEnchantments {
        static final net.minecraft.core.HolderLookup.Provider LOOKUP = net.minecraft.data.registries.VanillaRegistries.createLookup();
    }
}
