package org.kylebeep.legacyconnector.v1_17_1.migrate;

import java.util.function.Predicate;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FluidState;

/**
 * Forward stage A2 (1.17.1 to 1.18.2), tags: the calls and static fields of 1.17 that took or answered a {@code Tag} ({@code forward/1.17.1/mc-calls.tsv},
 * {@code mc-fields.tsv}). A tag of the game is a {@link NamedTag1171} over the host's {@link TagKey}; a mod's own tag (a fixed set) is asked value by value.
 */
public final class Tags1171 {
    private Tags1171() {
    }

    /** The host key of a 1.17 tag, or null for a mod's own tag (no name). */
    @SuppressWarnings("unchecked")
    static <T> TagKey<T> key(Tag1171<T> tag, ResourceKey<? extends Registry<T>> registry) {
        if (tag instanceof NamedTag1171<T> n) return n.key();
        if (tag instanceof Tag1171.Named<T> n) return TagKey.create(registry, n.getName());
        return null;
    }

    static <T> NamedTag1171<T> named(ResourceKey<? extends Registry<T>> registry, String id) {
        return NamedTag1171.of(registry, ResourceLocation.parse(id));
    }

    /** A static tag field of the game ({@code BlockTags.LOGS}): the host's field of that name when it has one, else the tag named after the field. */
    @SuppressWarnings("unchecked")
    static <T> NamedTag1171<T> field(Class<?> owner, ResourceKey<? extends Registry<T>> registry, String name) {
        try {
            Object v = owner.getField(name).get(null);
            if (v instanceof TagKey<?> k) return NamedTag1171.of((TagKey<T>) k);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // a field the host dropped: the tag of the same name
        }
        return NamedTag1171.of(registry, ResourceLocation.withDefaultNamespace(name.toLowerCase(java.util.Locale.ROOT)));
    }

    // ---- getWrappers (1.16/1.17 StaticTagHelper): the game's named tags of a kind and those mods bound through it (bind, createOptional)

    private static final java.util.Map<ResourceKey<?>, java.util.Set<TagKey<?>>> BOUND = new java.util.concurrent.ConcurrentHashMap<>();

    static <T> NamedTag1171<T> bound(NamedTag1171<T> tag) {
        BOUND.computeIfAbsent(tag.key().registry(), k -> java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>())).add(tag.key());
        return tag;
    }

    @SuppressWarnings("unchecked")
    static <T> java.util.List<Tag1171.Named<T>> wrappers(Class<?> owner, ResourceKey<? extends Registry<T>> registry) {
        java.util.LinkedHashSet<TagKey<T>> keys = new java.util.LinkedHashSet<>();
        for (java.lang.reflect.Field f : owner.getFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != TagKey.class) continue;
            try {
                if (f.get(null) instanceof TagKey<?> k && k.registry().equals(registry)) keys.add((TagKey<T>) k);
            } catch (IllegalAccessException ignored) {
                // not readable: left out
            }
        }
        java.util.Set<TagKey<?>> mods = BOUND.get(registry);
        if (mods != null) synchronized (mods) {
            for (TagKey<?> k : mods) keys.add((TagKey<T>) k);
        }
        // and every tag the registry holds now: mods look a tag up by name in this list (Create's fluid ingredients: "Unknown fluid tag 'forge:milk'"),
        // and in 1.16 the tags Forge and the mods declared were in it; data pack tags (the forge: names of NeoForge's c: tags) stand in for those
        try {
            Registry<T> reg = (Registry<T>) net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(registry.location());
            if (reg != null) reg.getTagNames().forEach(keys::add);
        } catch (RuntimeException ignored) {
            // tags not bound yet: the declared ones only
        }
        // while recipes parse, the tags this reload loaded (1.21.1 binds them only once the reload is done)
        for (ResourceLocation name : PendingTags1171.of(registry).keySet()) keys.add(TagKey.create(registry, name));
        java.util.List<Tag1171.Named<T>> out = new java.util.ArrayList<>(keys.size());
        for (TagKey<T> k : keys) out.add(NamedTag1171.of(k));
        return out;
    }

    public static java.util.List<Tag1171.Named<net.minecraft.world.item.Item>> itemWrappers() {
        return wrappers(net.minecraft.tags.ItemTags.class, Registries.ITEM);
    }

    public static java.util.List<Tag1171.Named<net.minecraft.world.level.block.Block>> blockWrappers() {
        return wrappers(net.minecraft.tags.BlockTags.class, Registries.BLOCK);
    }

    public static java.util.List<Tag1171.Named<net.minecraft.world.level.material.Fluid>> fluidWrappers() {
        return wrappers(net.minecraft.tags.FluidTags.class, Registries.FLUID);
    }

    public static java.util.List<Tag1171.Named<net.minecraft.world.entity.EntityType<?>>> entityTypeWrappers() {
        return wrappers(net.minecraft.tags.EntityTypeTags.class, Registries.ENTITY_TYPE);
    }

    // ---- Forge's tag constants (Tags.Items, Tags.Blocks, Tags.Fluids: IOptionalNamedTag in Forge 36 and 37)
    /** Forge constants NeoForge has no field for: the tag they named (1.16/1.17 Forge ids; DIRT is the game's own tag since 1.17). */
    private static final java.util.Map<String, String> FORGE_GONE = java.util.Map.of(
            "DIRT", "minecraft:dirt",
            "STAINED_GLASS", "forge:stained_glass",
            "STAINED_GLASS_PANES", "forge:stained_glass_panes",
            "STORAGE_BLOCKS_QUARTZ", "forge:storage_blocks/quartz",
            "DUSTS_PRISMARINE", "forge:dusts/prismarine",
            "HEADS", "forge:heads");

    static <T> NamedTag1171<T> forgeField(Class<?> owner, ResourceKey<? extends Registry<T>> registry, String name) {
        try {
            Object v = owner.getField(name).get(null);
            if (v instanceof TagKey<?> k) return NamedTag1171.of((TagKey<T>) k);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // a constant NeoForge dropped: the Forge tag it named
        }
        String id = FORGE_GONE.get(name);
        return named(registry, id != null ? id : "forge:" + name.toLowerCase(java.util.Locale.ROOT));
    }

    public static Tag1171.Named<net.minecraft.world.item.Item> forgeItemField(String name) {
        return forgeField(net.neoforged.neoforge.common.Tags.Items.class, Registries.ITEM, name);
    }

    public static Tag1171.Named<net.minecraft.world.level.block.Block> forgeBlockField(String name) {
        return forgeField(net.neoforged.neoforge.common.Tags.Blocks.class, Registries.BLOCK, name);
    }

    public static Tag1171.Named<net.minecraft.world.level.material.Fluid> forgeFluidField(String name) {
        return forgeField(net.neoforged.neoforge.common.Tags.Fluids.class, Registries.FLUID, name);
    }

    /** Forge's {@code createOptional(id, defaults)}: the tag holds the defaults (suppliers of values; null for none) while no data pack defines it. */
    static <T> Tag1171.Named<T> withDefaults(Tag1171.Named<T> tag, net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> registry, java.util.Set<?> defaults) {
        ResourceLocation id = tag instanceof NamedTag1171<T> named ? named.key().location() : tag.getName();
        org.kylebeep.legacyconnector.v1_16_5.migrate.OptionalTagDefaults1165.add(registry, id, defaults);
        return tag;
    }

    // ---- BlockTags
    public static Tag1171.Named<net.minecraft.world.level.block.Block> blockBind(String id) {
        return bound(named(Registries.BLOCK, id));
    }

    public static Tag1171.Named<net.minecraft.world.level.block.Block> blockOptional(ResourceLocation id) {
        return bound(NamedTag1171.of(Registries.BLOCK, id));
    }

    public static Tag1171.Named<net.minecraft.world.level.block.Block> blockOptional(ResourceLocation id, java.util.Set<?> defaults) {
        return withDefaults(blockOptional(id), Registries.BLOCK, defaults);
    }

    public static Tag1171.Named<net.minecraft.world.level.block.Block> blockField(String name) {
        return field(net.minecraft.tags.BlockTags.class, Registries.BLOCK, name);
    }

    public static TagCollection1171<net.minecraft.world.level.block.Block> blockAllTags() {
        return TagCollection1171.of(Registries.BLOCK);
    }

    // ---- ItemTags
    public static Tag1171.Named<net.minecraft.world.item.Item> itemBind(String id) {
        return bound(named(Registries.ITEM, id));
    }

    public static Tag1171.Named<net.minecraft.world.item.Item> itemOptional(ResourceLocation id) {
        return bound(NamedTag1171.of(Registries.ITEM, id));
    }

    public static Tag1171.Named<net.minecraft.world.item.Item> itemOptional(ResourceLocation id, java.util.Set<?> defaults) {
        return withDefaults(itemOptional(id), Registries.ITEM, defaults);
    }

    public static Tag1171.Named<net.minecraft.world.item.Item> itemField(String name) {
        return field(net.minecraft.tags.ItemTags.class, Registries.ITEM, name);
    }

    public static TagCollection1171<net.minecraft.world.item.Item> itemAllTags() {
        return TagCollection1171.of(Registries.ITEM);
    }

    // ---- FluidTags
    public static Tag1171.Named<net.minecraft.world.level.material.Fluid> fluidBind(String id) {
        return bound(named(Registries.FLUID, id));
    }

    public static Tag1171.Named<net.minecraft.world.level.material.Fluid> fluidOptional(ResourceLocation id) {
        return bound(NamedTag1171.of(Registries.FLUID, id));
    }

    public static Tag1171.Named<net.minecraft.world.level.material.Fluid> fluidOptional(ResourceLocation id, java.util.Set<?> defaults) {
        return withDefaults(fluidOptional(id), Registries.FLUID, defaults);
    }

    public static Tag1171.Named<net.minecraft.world.level.material.Fluid> fluidField(String name) {
        return field(net.minecraft.tags.FluidTags.class, Registries.FLUID, name);
    }

    public static TagCollection1171<net.minecraft.world.level.material.Fluid> fluidAllTags() {
        return TagCollection1171.of(Registries.FLUID);
    }

    // ---- EntityTypeTags
    public static Tag1171.Named<net.minecraft.world.entity.EntityType<?>> entityTypeBind(String id) {
        return bound(named(Registries.ENTITY_TYPE, id));
    }

    public static Tag1171.Named<net.minecraft.world.entity.EntityType<?>> entityTypeOptional(ResourceLocation id) {
        return bound(NamedTag1171.of(Registries.ENTITY_TYPE, id));
    }

    public static Tag1171.Named<net.minecraft.world.entity.EntityType<?>> entityTypeOptional(ResourceLocation id, java.util.Set<?> defaults) {
        return withDefaults(entityTypeOptional(id), Registries.ENTITY_TYPE, defaults);
    }

    public static Tag1171.Named<net.minecraft.world.entity.EntityType<?>> entityTypeField(String name) {
        return field(net.minecraft.tags.EntityTypeTags.class, Registries.ENTITY_TYPE, name);
    }

    public static TagCollection1171<net.minecraft.world.entity.EntityType<?>> entityTypeAllTags() {
        return TagCollection1171.of(Registries.ENTITY_TYPE);
    }

    // ---- GameEventTags
    public static Tag1171.Named<net.minecraft.world.level.gameevent.GameEvent> gameEventBind(String id) {
        return bound(named(Registries.GAME_EVENT, id));
    }

    public static Tag1171.Named<net.minecraft.world.level.gameevent.GameEvent> gameEventOptional(ResourceLocation id) {
        return bound(NamedTag1171.of(Registries.GAME_EVENT, id));
    }

    public static Tag1171.Named<net.minecraft.world.level.gameevent.GameEvent> gameEventOptional(ResourceLocation id, java.util.Set<?> defaults) {
        return withDefaults(gameEventOptional(id), Registries.GAME_EVENT, defaults);
    }

    public static Tag1171.Named<net.minecraft.world.level.gameevent.GameEvent> gameEventField(String name) {
        return field(net.minecraft.tags.GameEventTags.class, Registries.GAME_EVENT, name);
    }

    public static TagCollection1171<net.minecraft.world.level.gameevent.GameEvent> gameEventAllTags() {
        return TagCollection1171.of(Registries.GAME_EVENT);
    }

    // ---- membership
    public static boolean stateIs(BlockBehaviour.BlockStateBase state, Tag1171<net.minecraft.world.level.block.Block> tag) {
        TagKey<net.minecraft.world.level.block.Block> k = key(tag, Registries.BLOCK);
        return k != null ? state.is(k) : tag.contains(state.getBlock());
    }

    public static boolean stateIs(BlockBehaviour.BlockStateBase state, Tag1171<net.minecraft.world.level.block.Block> tag,
            Predicate<BlockBehaviour.BlockStateBase> also) {
        return stateIs(state, tag) && also.test(state);
    }

    /** Forge 36's {@code item.is(tag)} (1.16.5). */
    public static boolean itemIs(net.minecraft.world.item.Item item, Tag1171<net.minecraft.world.item.Item> tag) {
        TagKey<net.minecraft.world.item.Item> k = key(tag, Registries.ITEM);
        return k != null ? item.builtInRegistryHolder().is(k) : tag.contains(item);
    }

    /** Forge 36's {@code block.is(tag)} (1.16.5). */
    public static boolean blockIs(net.minecraft.world.level.block.Block block, Tag1171<net.minecraft.world.level.block.Block> tag) {
        TagKey<net.minecraft.world.level.block.Block> k = key(tag, Registries.BLOCK);
        return k != null ? block.builtInRegistryHolder().is(k) : tag.contains(block);
    }

    /** Forge's {@code item.getTags()} (1.16.5 and 1.17.1): the ids of the item tags it is in. */
    public static java.util.Set<ResourceLocation> itemTags(net.minecraft.world.item.Item item) {
        return item.builtInRegistryHolder().tags().map(TagKey::location).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    /** Forge's {@code block.getTags()} (1.16.5 and 1.17.1): the ids of the block tags it is in. */
    public static java.util.Set<ResourceLocation> blockTags(net.minecraft.world.level.block.Block block) {
        return block.builtInRegistryHolder().tags().map(TagKey::location).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public static boolean stackIs(ItemStack stack, Tag1171<net.minecraft.world.item.Item> tag) {
        TagKey<net.minecraft.world.item.Item> k = key(tag, Registries.ITEM);
        return k != null ? stack.is(k) : tag.contains(stack.getItem());
    }

    public static boolean fluidStateIs(FluidState state, Tag1171<net.minecraft.world.level.material.Fluid> tag) {
        TagKey<net.minecraft.world.level.material.Fluid> k = key(tag, Registries.FLUID);
        return k != null ? state.is(k) : tag.contains(state.getType());
    }

    public static boolean fluidIs(net.minecraft.world.level.material.Fluid fluid, Tag1171<net.minecraft.world.level.material.Fluid> tag) {
        TagKey<net.minecraft.world.level.material.Fluid> k = key(tag, Registries.FLUID);
        return k != null ? fluid.is(k) : tag.contains(fluid);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean entityTypeIs(net.minecraft.world.entity.EntityType<?> type, Tag1171 tag) {
        TagKey k = key(tag, (ResourceKey) Registries.ENTITY_TYPE);
        return k != null ? type.is(k) : tag.contains(type);
    }

    public static boolean inventoryContains(Inventory inventory, Tag1171<net.minecraft.world.item.Item> tag) {
        TagKey<net.minecraft.world.item.Item> k = key(tag, Registries.ITEM);
        if (k != null) return inventory.contains(k);
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack s = inventory.getItem(i);
            if (!s.isEmpty() && tag.contains(s.getItem())) return true;
        }
        return false;
    }

    /** A block tag as 1.18's tag key (a digger's mineable tag); a mod's own unnamed tag has none: an empty tag of the mod's choosing is not expressible. */
    public static TagKey<net.minecraft.world.level.block.Block> blockKey(Tag1171<net.minecraft.world.level.block.Block> tag) {
        TagKey<net.minecraft.world.level.block.Block> k = key(tag, Registries.BLOCK);
        if (k == null) throw new IllegalArgumentException("A 1.17 block tag without a name has no 1.18 tag key: " + tag);
        return k;
    }

    /** {@code new TagMatchTest(tag)}: the rule test of the tag's key. */
    public static net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest tagMatchTest(Tag1171<net.minecraft.world.level.block.Block> tag) {
        return new net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest(blockKey(tag));
    }

    /** {@code ItemPredicate.Builder.of(tag)}. */
    public static net.minecraft.advancements.critereon.ItemPredicate.Builder itemPredicateOf(net.minecraft.advancements.critereon.ItemPredicate.Builder builder,
            Tag1171<net.minecraft.world.item.Item> tag) {
        TagKey<net.minecraft.world.item.Item> k = key(tag, Registries.ITEM);
        if (k != null) return builder.of(k);
        return builder.of(tag.getValues().toArray(new net.minecraft.world.item.Item[0]));
    }

    /**
     * 1.16/1.17's eight-part {@code ItemPredicate} constructor (a tag and an item where 1.20.1 had a tag key and an item set): the 1.21.1 predicate of the
     * same parts. A tag of no name matches its values. Called by the constructor of the generated {@code $LegacyItemPredicate} a mod's subclass extends.
     */
    public static net.minecraft.advancements.critereon.ItemPredicate newItemPredicate(Tag1171<net.minecraft.world.item.Item> tag, net.minecraft.world.item.Item item,
            net.minecraft.advancements.critereon.MinMaxBounds.Ints count, net.minecraft.advancements.critereon.MinMaxBounds.Ints durability,
            net.minecraft.advancements.critereon.EnchantmentPredicate[] enchantments, net.minecraft.advancements.critereon.EnchantmentPredicate[] storedEnchantments,
            net.minecraft.world.item.alchemy.Potion potion, net.minecraft.advancements.critereon.NbtPredicate nbt) {
        TagKey<net.minecraft.world.item.Item> k = tag == null ? null : key(tag, Registries.ITEM);
        java.util.Set<net.minecraft.world.item.Item> items = new java.util.LinkedHashSet<>();
        if (tag != null && k == null) items.addAll(tag.getValues());
        if (item != null) items.add(item);
        return org.kylebeep.legacyconnector.v1_20_1.migrate.PredicateCompat.newItemPredicate(k, items, count, durability, enchantments, storedEnchantments, potion, nbt);
    }

    public static Ingredient ingredientOf(Tag1171<net.minecraft.world.item.Item> tag) {
        TagKey<net.minecraft.world.item.Item> k = key(tag, Registries.ITEM);
        if (k != null) return Ingredient.of(k);
        return Ingredient.of(tag.getValues().stream().map(ItemStack::new));
    }

    // ---- fluids an entity is in (1.18 took a TagKey<Fluid>)
    public static boolean isEyeInFluid(Entity entity, Tag1171<net.minecraft.world.level.material.Fluid> tag) {
        TagKey<net.minecraft.world.level.material.Fluid> k = key(tag, Registries.FLUID);
        return k != null && entity.isEyeInFluid(k);
    }

    /**
     * 1.16/1.17 {@code Entity.fluidOnEyes}: the one fluid tag the eyes were in (the first of the game's static fluid tags, water then lava, the fluid
     * there is in), or null. NeoForge 1.21.1 tracks the eyes' fluid as a fluid type ({@code forgeFluidTypeOnEyes}; {@code isEyeInFluid} answers water and
     * lava from it) and leaves the vanilla set of tags for tags put there by name: the read answers water or lava from the type, else a tag of that set
     * (one a mod put there, as 1.16 mods assigned their own tag), else null.
     */
    public static Tag1171<net.minecraft.world.level.material.Fluid> fluidOnEyes(Entity entity) {
        if (entity.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) return NamedTag1171.of(net.minecraft.tags.FluidTags.WATER);
        if (entity.isEyeInFluid(net.minecraft.tags.FluidTags.LAVA)) return NamedTag1171.of(net.minecraft.tags.FluidTags.LAVA);
        java.util.Set<TagKey<net.minecraft.world.level.material.Fluid>> set = fluidSet(entity);
        return set == null || set.isEmpty() ? null : NamedTag1171.of(set.iterator().next());
    }

    /**
     * A write of 1.16/1.17 {@code Entity.fluidOnEyes}: the vanilla set holds that tag alone (null: none), so {@code isEyeInFluid} of it answers true; a mod's
     * own unnamed tag has no key and empties it. Water and lava stay with NeoForge's fluid type, which the game sets each tick.
     */
    public static void setFluidOnEyes(Entity entity, Tag1171<net.minecraft.world.level.material.Fluid> tag) {
        java.util.Set<TagKey<net.minecraft.world.level.material.Fluid>> set = fluidSet(entity);
        if (set == null) return;
        set.clear();
        TagKey<net.minecraft.world.level.material.Fluid> k = tag == null ? null : key(tag, Registries.FLUID);
        if (k != null) set.add(k);
    }

    private static volatile java.lang.invoke.VarHandle fluidOnEyesField;

    @SuppressWarnings("unchecked")
    private static java.util.Set<TagKey<net.minecraft.world.level.material.Fluid>> fluidSet(Entity entity) {
        java.lang.invoke.VarHandle h = fluidOnEyesField;
        if (h == null) {
            try {
                h = java.lang.invoke.MethodHandles.privateLookupIn(Entity.class, java.lang.invoke.MethodHandles.lookup())
                        .findVarHandle(Entity.class, "fluidOnEyes", java.util.Set.class);
            } catch (ReflectiveOperationException e) {
                return null;
            }
            fluidOnEyesField = h;
        }
        return (java.util.Set<TagKey<net.minecraft.world.level.material.Fluid>>) h.get(entity);
    }

    public static double getFluidHeight(Entity entity, Tag1171<net.minecraft.world.level.material.Fluid> tag) {
        TagKey<net.minecraft.world.level.material.Fluid> k = key(tag, Registries.FLUID);
        return k != null ? entity.getFluidHeight(k) : 0.0D;
    }

    public static boolean updateFluidHeightAndDoFluidPushing(Entity entity, Tag1171<net.minecraft.world.level.material.Fluid> tag, double speed) {
        TagKey<net.minecraft.world.level.material.Fluid> k = key(tag, Registries.FLUID);
        return k != null && entity.updateFluidHeightAndDoFluidPushing(k, speed);
    }

    // ---- containers
    public static TagContainer1171 tagManager(Object levelOrServer) {
        return TagContainer1171.HOST;
    }

    /** A fluid tag argument of a 1.17 call ({@code super.jumpInLiquid(tag)}): its key. */
    public static TagKey<net.minecraft.world.level.material.Fluid> fluidKey(Tag1171<net.minecraft.world.level.material.Fluid> tag) {
        return key(tag, Registries.FLUID);
    }

    /**
     * The fluid tag Forge 36/37 passed to {@code jumpInLiquid(tag)} for the fluid type NeoForge now jumps in: lava's for lava, water's otherwise (the
     * fluids an entity swam in then were the water- or lava-tagged ones).
     */
    public static Tag1171<net.minecraft.world.level.material.Fluid> fluidTagOf(net.neoforged.neoforge.fluids.FluidType type) {
        return NamedTag1171.of(type == net.neoforged.neoforge.common.NeoForgeMod.LAVA_TYPE.value()
                ? net.minecraft.tags.FluidTags.LAVA : net.minecraft.tags.FluidTags.WATER);
    }

    /** {@code DiggerItem.blocks}: the tag the tool mines ({@link org.kylebeep.legacyconnector.v1_20_1.migrate.GameMembers1201#diggerBlocks}). */
    public static Tag1171<net.minecraft.world.level.block.Block> diggerBlocks(net.minecraft.world.item.DiggerItem item) {
        return NamedTag1171.of(org.kylebeep.legacyconnector.v1_20_1.migrate.GameMembers1201.diggerBlocks(item));
    }

    /** The block tag of an id a 1.17 object kept ({@code GeodeBlockSettings.cannotReplace}). */
    public static TagKey<net.minecraft.world.level.block.Block> blockTag(net.minecraft.resources.ResourceLocation name) {
        return NamedTag1171.of(Registries.BLOCK, name).key();
    }
}
