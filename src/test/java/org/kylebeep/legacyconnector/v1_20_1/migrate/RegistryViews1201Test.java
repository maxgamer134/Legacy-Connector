package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.common.collect.ImmutableMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What a mod does with a registry or a state table in the form 1.20.1 had. */
class RegistryViews1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    @SuppressWarnings("unchecked")
    void aPotionRegisteredThroughTheOldDefaultedTypeIsInTheRegistry() {
        Identifier id = Identifier.fromNamespaceAndPath("lctest", "view_potion");
        Potion potion = new Potion();
        assertSame(potion, MiscCompat.registerLate((Registry<Potion>) RoundCompat.defaulted(BuiltInRegistries.POTION), id, potion));
        assertSame(potion, BuiltInRegistries.POTION.getValue(id));
    }

    @Test
    void aPaintingRegisteredIntoTheOldFieldBecomesData() {
        int before = DataDrivenEntries1201.count();
        @SuppressWarnings({"unchecked", "rawtypes"})
        Registry<Object> paintings = (Registry) RoundCompat.paintingVariants();
        MiscCompat.registerLate(paintings, Identifier.fromNamespaceAndPath("lctest", "view_painting"), RoundCompat.newPaintingVariant(16, 32));
        assertEquals(before + 1, DataDrivenEntries1201.count());
    }

    @Test
    void aTableKeyedByImmutableMapsIsFoundByTheStatesOwnValues() {
        Map<Object, Object> old = new HashMap<>();
        for (BlockState s : Blocks.OAK_SLAB.getStateDefinition().getPossibleStates()) old.put(ImmutableMap.copyOf(s.getValues()), s);
        Map<?, ?> table = MiscCompat.stateTable(old);
        for (BlockState s : Blocks.OAK_SLAB.getStateDefinition().getPossibleStates()) assertSame(s, table.get(s.getValues()));
        assertSame(table, MiscCompat.stateTable(old));
        assertSame(table, MiscCompat.stateTable(table));
    }
}
