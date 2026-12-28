package org.kylebeep.legacyconnector.fabric.v1_18_2;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.object.builder.v1.villager.VillagerProfessionBuilder;
import net.fabricmc.fabric.api.object.builder.v1.world.poi.PointOfInterestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Villagers1182;

/** Villager professions and points of interest of Fabric API 1.18.2, where a point type was an object with a predicate and not a registry entry. */
public final class FabricObjects1182 {
    private FabricObjects1182() {}

    /** {@code VillagerProfessionBuilder.workstation(type)}. */
    public static VillagerProfessionBuilder workstation(VillagerProfessionBuilder builder, PoiType type) {
        return builder.workstation(Villagers1182.jobSite(type));
    }

    public static PoiType register(Identifier id, int tickets, Predicate<PoiType> predicate, int distance, Block... blocks) {
        return keep(PointOfInterestHelper.register(id, tickets, distance, blocks), predicate);
    }

    public static PoiType register(Identifier id, int tickets, Predicate<PoiType> predicate, int distance, Iterable<BlockState> states) {
        return keep(PointOfInterestHelper.register(id, tickets, distance, states), predicate);
    }

    private static PoiType keep(PoiType type, Predicate<PoiType> predicate) {
        Villagers1182.keepPredicate(type, predicate);
        return type;
    }
}
