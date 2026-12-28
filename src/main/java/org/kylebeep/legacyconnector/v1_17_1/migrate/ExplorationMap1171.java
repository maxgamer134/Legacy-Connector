package org.kylebeep.legacyconnector.v1_17_1.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Structures1152;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMapDecorationType;

/**
 * {@code minecraft:exploration_map} of 1.13 to 1.17 loot ({@code ExplorationMapFunction}): {@code destination} is the name of a structure feature, a mod's
 * too, and the map is named after it. 1.18.2 made it a structure tag, and 1.21.1 hands out the blank map when no such tag exists. The loader writes the
 * function under the layer's name in the loot of those jars ({@code OldMaps1171}).
 */
public final class ExplorationMap1171 extends LootItemConditionalFunction {
    static final MapCodec<ExplorationMap1171> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Codec.STRING.optionalFieldOf("destination", "buried_treasure").forGetter((ExplorationMap1171 f) -> f.destination),
            Codec.STRING.optionalFieldOf("decoration", "mansion").forGetter((ExplorationMap1171 f) -> f.decoration),
            Codec.BYTE.optionalFieldOf("zoom", (byte) 2).forGetter((ExplorationMap1171 f) -> f.zoom),
            Codec.INT.optionalFieldOf("search_radius", 50).forGetter((ExplorationMap1171 f) -> f.searchRadius),
            Codec.BOOL.optionalFieldOf("skip_existing_chunks", true).forGetter((ExplorationMap1171 f) -> f.skipKnown),
            Codec.BOOL.optionalFieldOf("feature_names", false).forGetter((ExplorationMap1171 f) -> f.featureNames))).apply(i, ExplorationMap1171::new));

    /** Built when it is registered. */
    public static final class Types {
        private Types() {}

        public static final LootItemFunctionType<ExplorationMap1171> MAP = new LootItemFunctionType<>(CODEC);
    }

    private final String destination;
    private final String decoration;
    private final byte zoom;
    private final int searchRadius;
    private final boolean skipKnown;
    /** Up to 1.15 Forge listed every registered structure by its {@code getFeatureName}; from 1.16 on only what a mod put into the name map counted. */
    private final boolean featureNames;

    ExplorationMap1171(List<LootItemCondition> conditions, String destination, String decoration, byte zoom, int searchRadius, boolean skipKnown,
            boolean featureNames) {
        super(conditions);
        this.destination = destination;
        this.decoration = decoration;
        this.zoom = zoom;
        this.searchRadius = searchRadius;
        this.skipKnown = skipKnown;
        this.featureNames = featureNames;
    }

    @Override
    public LootItemFunctionType<ExplorationMap1171> getType() {
        return Types.MAP;
    }

    @Override
    public Set<ContextKey<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.ORIGIN);
    }

    /** The structure meant; buried treasure for a name nobody registered, as the old reader had it. Asked for each map: mods fill the names while loading. */
    StructureFeature1171<?> structure() {
        String name = destination.toLowerCase(Locale.ROOT);
        StructureFeature1171<?> named = featureNames ? Structures1152.named(name) : StructureFeature1171.STRUCTURES_REGISTRY.get(name);
        return named != null ? named : StructureFeature1171.BURIED_TREASURE;
    }

    /** The marker by the old enum's name; the mansion for an unknown one, as the old reader had it. */
    LegacyMapDecorationType marker() {
        try {
            return LegacyMapDecorationType.valueOf(decoration.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            return LegacyMapDecorationType.MANSION;
        }
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (!stack.is(Items.MAP)) return stack;
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null) return stack;
        ServerLevel level = context.getLevel();
        StructureFeature1171<?> structure = structure();
        BlockPos found = Structures1171.findNearest(level, structure, BlockPos.containing(origin), searchRadius, skipKnown);
        if (found == null) return stack;
        ItemStack map = MapItem.create(level, found.getX(), found.getZ(), zoom, true, true);
        MapItem.renderBiomePreviewMap(level, map);
        MapItemSavedData.addTargetDecoration(map, found, "+", marker().holder());
        map.set(DataComponents.CUSTOM_NAME, Component.translatable("filled_map." + structure.getFeatureName().toLowerCase(Locale.ROOT)));
        return map;
    }
}
