package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.loot.LootTable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A run-time subclass of 1.19.2's EntityLoot (a recipe viewer asking which mobs have loot) constructs and answers as 1.19.2 did. */
class EntityLoot1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Viewer extends EntityLoot1192 {
        @Override
        public boolean isNonLiving(EntityType<?> type) {
            return super.isNonLiving(type);
        }

        @Override
        protected void addTables() {
            add(EntityType.ZOMBIE, LootTable.lootTable());
            add(Identifier.fromNamespaceAndPath("examplemod", "entities/extra"), LootTable.lootTable());
        }
    }

    @Test
    void livingAndNonLivingTypesAsIn1192() {
        Viewer v = new Viewer();
        assertTrue(v.isNonLiving(EntityType.ARROW));
        assertFalse(v.isNonLiving(EntityType.ZOMBIE));
        assertFalse(v.isNonLiving(EntityType.ARMOR_STAND), "a special type is not counted as non-living");
    }

    @Test
    void acceptHandsOutTheSubclassTables() {
        List<Identifier> ids = new ArrayList<>();
        new Viewer().accept((id, builder) -> ids.add(id));
        assertEquals(List.of(EntityType.ZOMBIE.getDefaultLootTable().identifier(), Identifier.fromNamespaceAndPath("examplemod", "entities/extra")), ids);
    }
}
