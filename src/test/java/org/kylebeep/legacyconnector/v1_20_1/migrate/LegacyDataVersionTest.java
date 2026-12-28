package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The running game as a legacy mod sees it: its own data version, and a DataFixer whose upgrades arrive in the running game's format. */
class LegacyDataVersionTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theRunningGameHasTheModsDataVersionAndAnyOtherVersionStays() {
        assertEquals(LegacyDataVersion.V1_19_2, LegacyDataVersion.dataVersion1192(SharedConstants.getCurrentVersion()).version());
        assertEquals(LegacyDataVersion.V1_18_2, LegacyDataVersion.dataVersion1182(SharedConstants.getCurrentVersion()).version());
        assertEquals(LegacyDataVersion.V1_18_2, LegacyDataVersion.worldVersion1182(SharedConstants.getCurrentVersion()));
        // Structurize 1.18.2: the newest schema must not be beyond 1.18.2's
        int newest1182 = LegacyDataVersion.dataFixer1182().getSchema(Integer.MAX_VALUE - 1).getVersionKey();
        assertTrue(newest1182 <= LegacyDataVersion.V1_18_2 * 10 + 9 && newest1182 > 2800 * 10, "newest 1.18.2 schema key " + newest1182);
        assertEquals(LegacyDataVersion.V1_20_1, LegacyDataVersion.dataVersion(SharedConstants.getCurrentVersion()).version());
    }

    @Test
    void theNewestSchemaIsTheModsVersionAndItsUpgradesReachTheRunningGame() {
        int current = SharedConstants.getCurrentVersion().dataVersion().version();
        DataFixer view = LegacyDataVersion.dataFixer1192();
        // a 1.19.2 mod that refuses a game newer than the versions it knows (its newest known one is 3121) starts
        int newest = view.getSchema(Integer.MAX_VALUE - 1).getVersionKey();
        assertTrue(newest <= LegacyDataVersion.V1_19_2 * 10 + 9 && newest > 3000 * 10, "newest schema key " + newest);   // 1.19.2's newest is 3108's
        assertTrue(DataFixers.getDataFixer().getSchema(Integer.MAX_VALUE - 1).getVersionKey() > LegacyDataVersion.V1_20_1 * 10, "the real fixer is unchanged");
        // a 1.19.2 block state the mod upgrades "to the current version" (its version) arrives in 1.21.1's format: 1.20.3 renamed grass
        CompoundTag state = new CompoundTag();
        state.putString("Name", "minecraft:grass");
        Dynamic<?> out = view.update(References.BLOCK_STATE, new Dynamic<>(NbtOps.INSTANCE, state), LegacyDataVersion.V1_19_2, LegacyDataVersion.V1_19_2);
        assertEquals("minecraft:short_grass", ((CompoundTag) out.getValue()).getStringOr("Name", ""));
        // an upgrade between two older versions stays between them
        CompoundTag old = new CompoundTag();
        old.putString("Name", "minecraft:grass");
        Dynamic<?> between = view.update(References.BLOCK_STATE, new Dynamic<>(NbtOps.INSTANCE, old), 3000, 3100);
        assertEquals("minecraft:grass", ((CompoundTag) between.getValue()).getStringOr("Name", ""));
        assertSame(view, LegacyDataVersion.dataFixer1192());
    }
}
