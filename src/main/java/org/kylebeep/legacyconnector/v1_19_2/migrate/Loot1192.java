package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootData;

/**
 * 1.19.2 loot calls on 1.21.1 (stage C rows): {@code getDrops} took the old {@code LootContext.Builder} ({@link LegacyLootContextBuilder1192}),
 * 1.20 takes a {@link LootParams.Builder}; {@code LootTables} became the loot data manager (the 1.20.1 layer's {@link LegacyLootData}).
 */
public final class Loot1192 {
    private Loot1192() {}

    /**
     * 1.19.2's {@code new LootContext(random, luck, level, tables, conditions, params, dynamicDrops)} (1.20 split the parameters into {@code LootParams}):
     * the same context over a {@code LootParams} of the level, parameters, drops and luck, with that random. The table and condition lookups are the
     * level's registries in 1.21.1 (the same data the functions answered), so they are not needed. A null level is allowed, as in 1.19.2.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.level.storage.loot.LootContext newContext(net.minecraft.util.RandomSource random, float luck,
            net.minecraft.server.level.ServerLevel level, java.util.function.Function tables, java.util.function.Function conditions,
            java.util.Map params, java.util.Map dynamicDrops) {
        return new LegacyLootContext1192(random, luck, level, tables, conditions, params, dynamicDrops);
    }

    /** The builder a mod's old {@code getDrops(state, builder)} override receives: the parameters vanilla passed, shared. */
    /** 1.16-1.19 {@code LivingEntity.createLootContext(hitByPlayer, source)} as an entity overrides it (bridged onto {@code dropFromLootTable}). */
    public interface EntityLoot {
        LegacyLootContextBuilder1192 createLootContext(boolean hitByPlayer, net.minecraft.world.damagesource.DamageSource source);
    }

    /**
     * 1.16-1.19 vanilla {@code LivingEntity.createLootContext(hitByPlayer, source)}: the entity, its position, the damage and its sources, and the player
     * who last hurt it with that player's luck when the kill counts as theirs. The random is 1.21.1's loot table seed when one is set, else the entity's.
     */
    public static LegacyLootContextBuilder1192 entityLootContext(net.minecraft.world.entity.LivingEntity entity, boolean hitByPlayer,
            net.minecraft.world.damagesource.DamageSource source) {
        LegacyLootContextBuilder1192 b = new LegacyLootContextBuilder1192((net.minecraft.server.level.ServerLevel) entity.level())
                .withOptionalRandomSeed(entity.getLootTableSeed(), entity.getRandom())
                .withParameter(LootContextParams.THIS_ENTITY, entity)
                .withParameter(LootContextParams.ORIGIN, entity.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, source)
                .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, source.getEntity())
                .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity());
        if (hitByPlayer && entity.lastHurtByPlayer != null) {
            b = b.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, entity.lastHurtByPlayer).withLuck(entity.lastHurtByPlayer.getLuck());
        }
        return b;
    }

    /**
     * 1.21.1's {@code dropFromLootTable(source, hitByPlayer)} of an entity with a 1.16-1.19 {@code createLootContext} override: as 1.19's, the entity's
     * loot table rolled with the context the override builds (global loot modifiers apply, as in vanilla's own roll).
     */
    public static void dropFromLootTable(Object self, net.minecraft.world.damagesource.DamageSource source, boolean hitByPlayer) {
        net.minecraft.world.entity.LivingEntity entity = (net.minecraft.world.entity.LivingEntity) self;
        if (!(entity.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        LegacyLootContextBuilder1192 builder = ((EntityLoot) self).createLootContext(hitByPlayer, source);
        net.minecraft.world.level.storage.loot.LootTable table = level.getServer().reloadableRegistries().getLootTable(entity.getLootTable());
        table.getRandomItems(builder.create(LootContextParamSets.ENTITY), entity::spawnAtLocation);
    }

    public static LegacyLootContextBuilder1192 wrap(LootParams.Builder params) {
        return new LegacyLootContextBuilder1192(params);
    }

    /** {@code state.getDrops(builder)}. */
    public static List<ItemStack> getDrops(BlockBehaviour.BlockStateBase state, LegacyLootContextBuilder1192 builder) {
        return state.getDrops(builder.params());
    }

    /**
     * {@code block.getDrops(state, builder)} and {@code super.getDrops(state, builder)} (the method is protected on 1.21.1; a super call is marked by the
     * layer, so the mod's override is not entered again). The block that is called answers, from its own loot table, whatever block the state is of: a
     * mod's ore asks its base ore with its own state, and the state's block would be that ore again.
     */
    public static List<ItemStack> blockDrops(BlockBehaviour block, BlockState state, LegacyLootContextBuilder1192 builder) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.BlockCalls1201.getDrops(block, state, builder.params());
    }

    /** {@code lootTables.getIds()}. */
    /**
     * Forge 1.19.2's {@code LootTableLoadEvent.getLootTableManager()} (removed in 1.20): the loot data of the running server. Faithful to 1.18.2 /
     * 1.19.2: {@code LootTables.apply} fired the event for each table while building the new tables in a local map and assigned them only after all
     * events, so a handler read the previous reload's tables (none on the first load). Here: no server yet on the first load (empty), the server's
     * current data, still the previous reload's, on a reload.
     */
    public static LegacyLootData lootTableManager(net.neoforged.neoforge.event.LootTableLoadEvent event) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.getLootData(net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer());
    }

    public static Set<ResourceLocation> ids(LegacyLootData data) {
        return new HashSet<>(data.getKeys(LootDataType.TABLE));
    }

    /** {@code LootTables.validate(context, id, table)}: the table checked against its parameter set, as a named element. */
    public static void validate(net.minecraft.world.level.storage.loot.ValidationContext context, ResourceLocation id,
            net.minecraft.world.level.storage.loot.LootTable table) {
        table.validate(context.setParams(table.getParamSet()).enterElement("{" + id + "}",
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id)));
    }

    /** 1.19.2 {@code ValidationContext.hasVisitedTable(id)} (1.20: hasVisitedElement of a loot data key; 1.21: of a registry key). */
    public static boolean hasVisitedTable(net.minecraft.world.level.storage.loot.ValidationContext context, ResourceLocation id) {
        return context.hasVisitedElement(lootTableKey(id));
    }

    /**
     * 1.19.2 {@code ValidationContext.resolveLootTable(id)}: the table from the context's resolver (the tables being validated), null when there is
     * none or the context resolves no references, as 1.19.2's resolver answered for an unknown id.
     */
    public static net.minecraft.world.level.storage.loot.LootTable resolveLootTable(net.minecraft.world.level.storage.loot.ValidationContext context,
            ResourceLocation id) {
        if (!context.allowsReferences()) return null;
        return context.resolver().get(net.minecraft.core.registries.Registries.LOOT_TABLE, lootTableKey(id))
                .map(net.minecraft.core.Holder::value).orElse(null);
    }

    /** 1.19.2 {@code ValidationContext.enterTable(name, id)}. */
    public static net.minecraft.world.level.storage.loot.ValidationContext enterTable(net.minecraft.world.level.storage.loot.ValidationContext context,
            String name, ResourceLocation id) {
        return context.enterElement(name, lootTableKey(id));
    }

    /** 1.19.2 {@code ValidationContext.hasVisitedCondition(id)}: predicates are a registry now. */
    public static boolean hasVisitedCondition(net.minecraft.world.level.storage.loot.ValidationContext context, ResourceLocation id) {
        return context.hasVisitedElement(predicateKey(id));
    }

    /** 1.19.2 {@code ValidationContext.enterCondition(name, id)}. */
    public static net.minecraft.world.level.storage.loot.ValidationContext enterCondition(net.minecraft.world.level.storage.loot.ValidationContext context,
            String name, ResourceLocation id) {
        return context.enterElement(name, predicateKey(id));
    }

    /** 1.19.2 {@code ValidationContext.resolveCondition(id)}: null when there is none. */
    public static net.minecraft.world.level.storage.loot.predicates.LootItemCondition resolveCondition(
            net.minecraft.world.level.storage.loot.ValidationContext context, ResourceLocation id) {
        if (!context.allowsReferences()) return null;
        return context.resolver().get(net.minecraft.core.registries.Registries.PREDICATE, predicateKey(id))
                .map(net.minecraft.core.Holder::value).orElse(null);
    }

    /** {@code ValidationContext.getProblems()} (removed in 1.20.5): what the context's collecting reporter holds. */
    public static com.google.common.collect.Multimap<String, String> problems(net.minecraft.world.level.storage.loot.ValidationContext context) {
        return context.reporter() instanceof net.minecraft.util.ProblemReporter.Collector collector
                ? collector.get() : com.google.common.collect.ImmutableMultimap.of();
    }

    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> predicateKey(ResourceLocation id) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.PREDICATE, id);
    }

    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> lootTableKey(ResourceLocation id) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id);
    }

    /**
     * {@code LootTables.serialize(table)}: the table as JSON, in the shape 1.19.2 code reads ({@link
     * org.kylebeep.legacyconnector.v1_20_1.migrate.LootJson1201#toLegacy}: entry names, {@code set_nbt}, {@code looting_enchant}, ...), with the
     * table entries' {@code name} also kept beside {@code value}. Code that walks the JSON itself reads the function and entry names it knows.
     */
    public static com.google.gson.JsonElement serialize(net.minecraft.world.level.storage.loot.LootTable table) {
        com.google.gson.JsonElement json = net.minecraft.world.level.storage.loot.LootTable.DIRECT_CODEC.encodeStart(
                net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,
                        org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.provider()), table).getOrThrow();
        json = org.kylebeep.legacyconnector.v1_20_1.migrate.LootJson1201.toLegacy(json,
                org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootDeserializers::componentsTag);
        legacyShape(json);
        return json;
    }

    /** Adds the 1.19.2 {@code name} of each {@code minecraft:loot_table} entry that names its table ({@code value}); an inline table has no name. */
    static void legacyShape(com.google.gson.JsonElement json) {
        if (json instanceof com.google.gson.JsonArray array) {
            for (com.google.gson.JsonElement e : array) legacyShape(e);
        } else if (json instanceof com.google.gson.JsonObject object) {
            if (!object.has("name") && object.get("type") instanceof com.google.gson.JsonPrimitive type
                    && (type.getAsString().equals("minecraft:loot_table") || type.getAsString().equals("loot_table"))
                    && object.get("value") instanceof com.google.gson.JsonPrimitive value && value.isString()) {
                object.addProperty("name", value.getAsString());
            }
            for (var e : object.entrySet()) legacyShape(e.getValue());
        }
    }

    /** {@code context.getLootTable(id)}: through the context's resolver, the empty table when there is none. */
    public static net.minecraft.world.level.storage.loot.LootTable lootTable(net.minecraft.world.level.storage.loot.LootContext context, ResourceLocation id) {
        return context.getResolver().get(net.minecraft.core.registries.Registries.LOOT_TABLE,
                        net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id))
                .map(net.minecraft.core.Holder::value).orElse(net.minecraft.world.level.storage.loot.LootTable.EMPTY);
    }

    /** {@code context.getCondition(id)}: the predicate of that id through the context's resolver (1.20 made predicates registry entries), or null. */
    public static net.minecraft.world.level.storage.loot.predicates.LootItemCondition condition(net.minecraft.world.level.storage.loot.LootContext context,
            ResourceLocation id) {
        return context.getResolver().get(net.minecraft.core.registries.Registries.PREDICATE,
                        net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.PREDICATE, id))
                .map(net.minecraft.core.Holder::value).orElse(null);
    }

    /**
     * {@code table.getRandomItems(context, output)} up to 1.19.2: the table's own items in stacks of their maximum size, without the global loot modifiers
     * (Forge ran those in {@code getRandomItems(context)} only). NeoForge 1.21.1 runs them in this form too: a modifier that adds the items of another
     * table this way ran itself again until the stack was full, and a mod's own roll got every modifier's items.
     */
    public static void unmodifiedItems(net.minecraft.world.level.storage.loot.LootTable table, net.minecraft.world.level.storage.loot.LootContext context,
            java.util.function.Consumer<ItemStack> output) {
        table.getRandomItemsRaw(context, org.kylebeep.legacyconnector.v1_16_5.migrate.Loot1165.createStackSplitter(output));
    }

    /**
     * {@code table.fill(container, context)}: 1.20 fills from parameters and a seed; this keeps the old body over the context (the rolled stacks are
     * split and spread over the shuffled empty slots). It rolled with {@code getRandomItems(context)}, which runs the global loot modifiers.
     */
    public static void fill(net.minecraft.world.level.storage.loot.LootTable table, net.minecraft.world.Container container,
            net.minecraft.world.level.storage.loot.LootContext context) {
        it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> items = new it.unimi.dsi.fastutil.objects.ObjectArrayList<>();
        table.getRandomItems(context, items::add);
        net.minecraft.util.RandomSource random = context.getRandom();
        it.unimi.dsi.fastutil.objects.ObjectArrayList<Integer> slots = new it.unimi.dsi.fastutil.objects.ObjectArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) if (container.getItem(i).isEmpty()) slots.add(i);
        net.minecraft.Util.shuffle(slots, random);
        spread(items, slots.size(), random);
        for (ItemStack stack : items) {
            if (slots.isEmpty()) return;
            container.setItem(slots.remove(slots.size() - 1), stack.isEmpty() ? ItemStack.EMPTY : stack);
        }
    }

    /** The old {@code shuffleAndSplitItems}: stacks are split into random halves until they fill the free slots, then shuffled. */
    static void spread(it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> items, int slots, net.minecraft.util.RandomSource random) {
        List<ItemStack> splittable = new java.util.ArrayList<>();
        java.util.Iterator<ItemStack> it = items.iterator();
        while (it.hasNext()) {
            ItemStack stack = it.next();
            if (stack.isEmpty()) {
                it.remove();
            } else if (stack.getCount() > 1) {
                splittable.add(stack);
                it.remove();
            }
        }
        while (slots - items.size() - splittable.size() > 0 && !splittable.isEmpty()) {
            ItemStack stack = splittable.remove(net.minecraft.util.Mth.nextInt(random, 0, splittable.size() - 1));
            int half = net.minecraft.util.Mth.nextInt(random, 1, stack.getCount() / 2);
            ItemStack part = stack.split(half);
            if (stack.getCount() > 1 && random.nextBoolean()) splittable.add(stack);
            else items.add(stack);
            if (part.getCount() > 1 && random.nextBoolean()) splittable.add(part);
            else items.add(part);
        }
        items.addAll(splittable);
        net.minecraft.Util.shuffle(items, random);
    }

    /** {@code ForgeHooks.loadLootTable(gson, name, data, custom, lootTables)}: Forge 47's without the manager. */
    public static net.minecraft.world.level.storage.loot.LootTable loadLootTable(com.google.gson.Gson gson, net.minecraft.resources.ResourceLocation name,
            com.google.gson.JsonElement data, boolean custom, org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootData tables) {
        return legacyconnector.v1_20_1.ForgeApiTail1201.loadLootTable(gson, name, data, custom);
    }
}
