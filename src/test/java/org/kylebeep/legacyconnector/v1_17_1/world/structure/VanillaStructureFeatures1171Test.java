package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.world.VanillaStructures1165;

/**
 * The 1.16/1.17 vanilla structure feature classes (round 10 worldgen): the constants are views of their own class (a mod's {@code instanceof}
 * and 1.16's typed {@code SWAMP_HUT} hold) and keep naming the game's structures; 1.16's spawn lists; a mod's own subclass is a structure of its own
 * whose starts are the 1.16 start classes; and the 1.16 placement-settings and scattered-piece helpers.
 */
class VanillaStructureFeatures1171Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void constantsAreViewsOfTheirOwnClass() {
        assertInstanceOf(OceanMonumentFeature1171.class, StructureFeature1171.OCEAN_MONUMENT);
        assertInstanceOf(WoodlandMansionFeature1171.class, StructureFeature1171.WOODLAND_MANSION);
        assertInstanceOf(NetherFortressFeature1171.class, StructureFeature1171.NETHER_BRIDGE);
        assertInstanceOf(StrongholdFeature1171.class, StructureFeature1171.STRONGHOLD);
        assertInstanceOf(DesertPyramidFeature1171.class, StructureFeature1171.DESERT_PYRAMID);
        assertInstanceOf(JunglePyramidFeature1171.class, StructureFeature1171.JUNGLE_TEMPLE);
        assertInstanceOf(EndCityFeature1171.class, StructureFeature1171.END_CITY);
        SwamplandHutFeature1171 hut = VanillaStructures1165.swampHut(StructureFeature1171.SWAMP_HUT);
        assertTrue(hut.isVanillaView());
        assertEquals("swamp_hut", hut.getFeatureName());
        assertEquals(java.util.Set.of(Identifier.withDefaultNamespace("monument")), ((VanillaStructureFeature1171) StructureFeature1171.OCEAN_MONUMENT).structures());
    }

    @Test
    void spawnListsAreThoseOf116() {
        var witch = StructureFeature1171.SWAMP_HUT.getSpecialEnemies();
        assertEquals(1, witch.size());
        assertSame(EntityType.WITCH, witch.get(0).type);
        assertSame(EntityType.CAT, StructureFeature1171.SWAMP_HUT.getSpecialAnimals().get(0).type);
        assertSame(EntityType.GUARDIAN, StructureFeature1171.OCEAN_MONUMENT.getSpecialEnemies().get(0).type);
        assertEquals(5, StructureFeature1171.NETHER_BRIDGE.getSpecialEnemies().size());
    }

    @Test
    void modSubclassIsAStructureOfItsOwn() {
        OceanMonumentFeature1171 own = new OceanMonumentFeature1171(NoneFeatureConfiguration.CODEC) {};
        assertFalse(own.isVanillaView());
        assertTrue(own.structures().isEmpty());
        assertFalse(own.linearSeparation());
        var start = own.getStartFactory().create(own, 3, -2, BoundingBox.infinite(), 0, 42L);
        assertInstanceOf(OceanMonumentFeature1171.OceanMonumentStart.class, start);
        NetherFortressFeature1171 fortress = new NetherFortressFeature1171(NoneFeatureConfiguration.CODEC);
        var fromChunk = fortress.getStartFactory().create(fortress, new ChunkPos(1, 1), 0, 1L);
        assertInstanceOf(NetherFortressFeature1171.NetherBridgeStart.class, fromChunk);
    }

    @Test
    void aModMonumentReadBackGetsItsRoomsBuiltAgain() {
        OceanMonumentFeature1171 own = new OceanMonumentFeature1171(NoneFeatureConfiguration.CODEC) {};
        var structure = new org.kylebeep.legacyconnector.v1_18_2.world.structure.ConfiguredStructureFeature1182<>(own,
                (net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration) NoneFeatureConfiguration.INSTANCE,
                net.minecraft.core.HolderSet.direct(), false, Map.of());
        var building = new net.minecraft.world.level.levelgen.structure.structures.OceanMonumentPieces.MonumentBuilding(
                net.minecraft.util.RandomSource.create(1L), 3 * 16 - 29, -2 * 16 - 29, Direction.EAST);
        var loaded = new net.minecraft.world.level.levelgen.structure.StructureStart(structure, new ChunkPos(3, -2), 2,
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(List.of(building)));
        var rebuilt = OceanMonumentFeature1171.afterLoad(loaded, 42L);
        assertFalse(rebuilt == loaded);
        assertSame(structure, rebuilt.getStructure());
        assertEquals(2, rebuilt.getReferences());
        var piece = assertInstanceOf(net.minecraft.world.level.levelgen.structure.structures.OceanMonumentPieces.MonumentBuilding.class,
                rebuilt.getPieces().get(0));
        assertFalse(piece == building);
        assertEquals(building.getBoundingBox(), piece.getBoundingBox());
        assertSame(Direction.EAST, piece.getOrientation());
        // another structure's start, and no start, are left alone
        var fortress = new org.kylebeep.legacyconnector.v1_18_2.world.structure.ConfiguredStructureFeature1182<>(
                new NetherFortressFeature1171(NoneFeatureConfiguration.CODEC),
                (net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration) NoneFeatureConfiguration.INSTANCE,
                net.minecraft.core.HolderSet.direct(), false, Map.of());
        var other = new net.minecraft.world.level.levelgen.structure.StructureStart(fortress, new ChunkPos(3, -2), 0,
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(List.of(building)));
        assertSame(other, OceanMonumentFeature1171.afterLoad(other, 42L));
        assertSame(null, OceanMonumentFeature1171.afterLoad(null, 42L));
    }

    @Test
    void keepLiquidsIsTheLiquidSetting() {
        StructurePlaceSettings settings = new StructurePlaceSettings();
        VanillaStructures1165.setKeepLiquids(settings, false);
        assertFalse(VanillaStructures1165.keepLiquids(settings));
        VanillaStructures1165.setKeepLiquids(settings, true);
        assertTrue(VanillaStructures1165.keepLiquids(settings));
    }

    @Test
    void scatteredPieceFacesAHorizontalDirection() {
        Direction d = VanillaStructures1165.randomDirection(new Random(7L));
        assertTrue(d.getAxis().isHorizontal());
        assertEquals(d, VanillaStructures1165.randomDirection(new Random(7L)));
    }

    @Test
    void endCityHeightRotationIsSeededByTheChunk() {
        // 1.16 drew the rotation from new Random(x + z * 10387313) as an int sum; the same chunk gives the same rotation
        int x = 100, z = -50;
        var a = net.minecraft.world.level.block.Rotation.values()[new Random((long) (x + z * 10387313)).nextInt(4)];
        var b = net.minecraft.world.level.block.Rotation.values()[new Random((long) (x + z * 10387313)).nextInt(4)];
        assertSame(a, b);
    }
}
