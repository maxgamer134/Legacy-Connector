package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Minecraft 1.18.2/1.19.2's {@code net.minecraft.data.loot.EntityLoot} (forward stage C, mc-classes.tsv), which 1.19.3 replaced with
 * {@code EntityLootSubProvider} (a constructor taking feature flags and registries). Mods subclass it at run time for its rules rather than to generate data
 * (a recipe viewer asks {@link #isNonLiving} which entity types have no loot of their own). The tables a subclass adds in {@link #addTables} are handed to
 * {@link #accept}'s consumer as 1.19.2 did; vanilla's own entity tables, which 1.19.2's {@code addTables} built in code, are the game's data in 1.21.1
 * and are not built again here (data generation, the one caller that needed them, is removed by {@code Datagen1201}).
 */
public class EntityLoot1192 implements Consumer<BiConsumer<Identifier, LootTable.Builder>> {
    /** The living entity types that have no loot table of the ordinary kind (1.19.2's list; mods widen and read it). */
    public static final Set<EntityType<?>> SPECIAL_LOOT_TABLE_TYPES = Set.of(EntityType.PLAYER, EntityType.ARMOR_STAND, EntityType.IRON_GOLEM,
            EntityType.SNOW_GOLEM, EntityType.VILLAGER);

    /** The predicate "the entity is on fire" (1.16 to 1.19.2; cooked drops of a subclass's tables use it). */
    public static final net.minecraft.advancements.criterion.EntityPredicate.Builder ENTITY_ON_FIRE = net.minecraft.advancements.criterion.EntityPredicate.Builder
            .entity().flags(net.minecraft.advancements.criterion.EntityFlagsPredicate.Builder.flags().setOnFire(true));

    private final Map<Identifier, LootTable.Builder> map = new HashMap<>();

    public EntityLoot1192() {}

    /** The tables of the subclass, added with {@link #add}. */
    protected void addTables() {}

    /** The entity types whose tables are handed out. */
    protected Iterable<EntityType<?>> getKnownEntities() {
        return BuiltInRegistries.ENTITY_TYPE;
    }

    /** True for a type that is not alive (no loot table of its own): neither special nor of another category than misc. */
    protected boolean isNonLiving(EntityType<?> type) {
        return !SPECIAL_LOOT_TABLE_TYPES.contains(type) && type.getCategory() == MobCategory.MISC;
    }

    protected void add(EntityType<?> type, LootTable.Builder builder) {
        add(type.getDefaultLootTable().identifier(), builder);
    }

    protected void add(Identifier id, LootTable.Builder builder) {
        map.put(id, builder);
    }

    /** Builds the subclass's tables and hands each to {@code consumer}: the known types' default tables first, then the rest (sheep colours, ...). */
    @Override
    public void accept(BiConsumer<Identifier, LootTable.Builder> consumer) {
        addTables();
        Map<Identifier, LootTable.Builder> left = new HashMap<>(map);
        for (EntityType<?> type : getKnownEntities()) {
            Identifier id = type.getDefaultLootTable().identifier();
            LootTable.Builder builder = left.remove(id);
            if (builder != null) consumer.accept(id, builder);
        }
        left.forEach(consumer);
    }
}
