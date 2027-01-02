package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The stages of 1.20.2 to 1.20.6: stage D's tables, what a later release had changed left out, what NeoForge and 1.21 changed afterwards added. */
class Stage120xTest {
    private static String calls(ForwardStage stage) {
        return new String(stage.read("mc-calls.tsv"), StandardCharsets.UTF_8);
    }

    @Test
    void oneStageToTheHost() {
        assertEquals(List.of(ForwardStage.G_1206), ForwardStage.chainFrom("1.20.6"));
        assertEquals(List.of(ForwardStage.G_1202), ForwardStage.chainFrom("1.20.2"));
        assertEquals(List.of(ForwardStage.D_1201), ForwardStage.chainFrom("1.20.1"));
    }

    @Test
    void aReleaseReadsTheChangesMadeAfterIt() {
        String savedData = "net/minecraft/world/level/saveddata/SavedData$Factory\t<init>\t(Ljava/util/function/Supplier;Ljava/util/function/Function;)V";
        String ignite = "net/minecraft/world/entity/Entity\tigniteForSeconds\t";
        assertTrue(calls(ForwardStage.G_1204).contains(savedData));
        assertFalse(calls(ForwardStage.G_1206).contains(savedData));
        assertTrue(calls(ForwardStage.G_1204).contains(ignite));
        assertTrue(calls(ForwardStage.G_1206).contains(ignite));
        assertFalse(calls(ForwardStage.D_1201).contains(ignite));
    }

    @Test
    void theFourArgumentFinalizeSpawnIsAnOverrideFrom1205() {
        assertTrue(Mc1201Tables.load(ForwardStage.G_1204).bridges.stream().anyMatch(b -> b.oldName().equals("finalizeSpawn")));
        assertFalse(Mc1201Tables.load(ForwardStage.G_1205).bridges.stream().anyMatch(b -> b.oldName().equals("finalizeSpawn")));
        assertTrue(Mc1201Tables.load(ForwardStage.D_1201).bridges.stream().anyMatch(b -> b.oldName().equals("finalizeSpawn")));
    }

    @Test
    void the204NetworkingNamesReachTheLayersClasses() {
        var classes = Mc1201Tables.load(ForwardStage.G_1204).classes;
        assertEquals("legacyconnector/v1_20_4/net/neoforged/neoforge/network/PacketDistributor", classes.get("net/neoforged/neoforge/network/PacketDistributor"));
        assertTrue(classes.get("net/neoforged/neoforge/network/handling/PlayPayloadContext").startsWith("legacyconnector/v1_20_4/"));
        // 1.20.5 has 1.21's networking already
        assertFalse(Mc1201Tables.load(ForwardStage.G_1205).classes.containsKey("net/neoforged/neoforge/network/PacketDistributor"));
    }

    @Test
    void aFlowersListOfStewEffectsIsTheRecordOfIt() {
        var tables = Mc1201Tables.load(ForwardStage.G_1204);
        assertEquals("net/minecraft/world/item/component/SuspiciousStewEffects$Entry", tables.classes.get("net/minecraft/world/level/block/SuspiciousEffectHolder$EffectEntry"));
        assertTrue(calls(ForwardStage.G_1204).contains("net/minecraft/world/level/block/FlowerBlock\t<init>\t(Ljava/util/List;"));
        assertFalse(calls(ForwardStage.G_1206).contains("net/minecraft/world/level/block/FlowerBlock\t<init>\t(Ljava/util/List;"));
    }

    @Test
    void the204EventsAndConfigScreensThat205Renamed() {
        var classes = Mc1201Tables.load(ForwardStage.G_1204).classes;
        assertEquals("net/neoforged/neoforge/event/entity/living/FinalizeSpawnEvent", classes.get("net/neoforged/neoforge/event/entity/living/MobSpawnEvent$FinalizeSpawn"));
        for (String gone : List.of("event/entity/player/EntityItemPickupEvent", "event/entity/player/PlayerEvent$ItemPickupEvent", "event/entity/player/FillBucketEvent",
                "client/ConfigScreenHandler$ConfigScreenFactory")) {
            assertEquals("legacyconnector/v1_20_1/net/minecraftforge/" + gone, classes.get("net/neoforged/neoforge/" + gone), gone);
        }
        assertFalse(Mc1201Tables.load(ForwardStage.G_1206).classes.containsKey("net/neoforged/neoforge/event/entity/player/FillBucketEvent"));
    }

    @Test
    void whatScreensAndRecipePatternsLostSince() {
        assertTrue(calls(ForwardStage.D_1201).contains("net/minecraft/client/gui/screens/Screen\thideWidgets\t"));
        assertTrue(calls(ForwardStage.D_1201).contains("net/minecraft/client/gui/components/tabs/TabNavigationBar\t$get$layout\t"));
        assertTrue(calls(ForwardStage.G_1204).contains("net/minecraft/world/item/crafting/ShapedRecipePattern\tdata\t"));
    }

    @Test
    void fireworkColoursTagBuilderAndResultCodec() {
        assertTrue(calls(ForwardStage.D_1201).contains("net/minecraft/client/particle/FireworkParticles$Starter\tcreateParticleShape\t(D[[D[I[IZZZ)V"));
        assertTrue(calls(ForwardStage.G_1204).contains("net/minecraft/nbt/CompoundTag\tbuilder\t"));
        assertEquals("legacyconnector/v1_20_1/net/minecraftforge/common/util/INBTBuilder$Builder",
                Mc1201Tables.load(ForwardStage.G_1204).classes.get("net/neoforged/neoforge/common/util/INBTBuilder$Builder"));
        assertTrue(new String(ForwardStage.G_1204.read("mc-fields.tsv"), StandardCharsets.UTF_8).contains("net/minecraft/world/item/ItemStack\tRESULT_CODEC\t"));
    }

    @Test
    void aVector3fSeatOfA204EntityIsStillAsked() {
        assertTrue(Mc1201Tables.load(ForwardStage.G_1204).bridges.stream().anyMatch(b -> b.oldName().equals("getPassengerAttachmentPoint")));
        assertFalse(Mc1201Tables.load(ForwardStage.G_1206).bridges.stream().anyMatch(b -> b.oldName().equals("getPassengerAttachmentPoint")));
    }

    @Test
    void neoForgeNamesOfA120JarReachTheHostClasses() {
        var classes = Mc1201Tables.load(ForwardStage.G_1206).classes;
        assertEquals("net/neoforged/neoforge/common/ItemAbility", classes.get("net/neoforged/neoforge/common/ToolAction"));
        assertTrue(Mc1201Tables.load(ForwardStage.G_1204).classes.get("net/neoforged/neoforge/event/TickEvent$ServerTickEvent").endsWith("TickEvent$ServerTickEvent"));
    }

    @Test
    void the204GrowthEventsAndHookAnswerAsInAForgeJar() {
        var tables = Mc1201Tables.load(ForwardStage.G_1204);
        assertEquals("net/neoforged/neoforge/event/level/block/CropGrowEvent$Pre", tables.classes.get("net/neoforged/neoforge/event/level/BlockEvent$CropGrowEvent$Pre"));
        assertTrue(tables.classes.get("net/neoforged/neoforge/event/level/SaplingGrowTreeEvent").startsWith("legacyconnector/v1_20_1/"));
        assertTrue(calls(ForwardStage.G_1204).contains("net/neoforged/neoforge/event/EventHooks\tblockGrowFeature\t"));
    }

    @Test
    void theOneDamageEventOf20xIsTheStandInInEveryRelease() {
        for (var stage : List.of(ForwardStage.G_1202, ForwardStage.G_1204, ForwardStage.G_1206)) {
            assertEquals("legacyconnector/v1_20_1/net/minecraftforge/event/entity/living/LivingDamageEvent",
                    Mc1201Tables.load(stage).classes.get("net/neoforged/neoforge/event/entity/living/LivingDamageEvent"));
        }
    }

    @Test
    void theConfigScreenFactoryAndTheContainerAssemblyOf205AreAnsweredFromEveryRelease() {
        String factory = "net/neoforged/neoforge/client/gui/IConfigScreenFactory.createScreen(Lnet/minecraft/client/Minecraft;"
                + "Lnet/minecraft/client/gui/screens/Screen;)Lnet/minecraft/client/gui/screens/Screen;";
        String assemble = "net/minecraft/world/item/crafting/Recipe\tassemble\t(Lnet/minecraft/world/Container;Lnet/minecraft/core/HolderLookup$Provider;)";
        for (var stage : List.of(ForwardStage.G_1205, ForwardStage.G_1206)) {
            assertTrue(Mc1201Tables.load(stage).lambdas.containsKey(factory));
            assertTrue(calls(stage).contains(assemble));
            assertTrue(Mc1201Tables.load(stage).bridges.stream().anyMatch(b -> b.oldName().equals("createScreen")));
        }
    }

    @Test
    void thePackSupplierOf202To204KeepsItsNameAndIsBridged() {
        String supplier = "net/minecraft/server/packs/repository/Pack$ResourcesSupplier";
        for (var stage : List.of(ForwardStage.G_1202, ForwardStage.G_1203, ForwardStage.G_1204)) {
            var tables = Mc1201Tables.load(stage);
            assertFalse(tables.classes.containsKey(supplier));
            assertEquals(2, tables.bridges.stream().filter(b -> b.owner().equals(supplier)).count());
            assertTrue(calls(stage).contains("Later120Packs\tcreate"));
        }
        assertFalse(Mc1201Tables.load(ForwardStage.G_1206).classes.containsKey(supplier));
        assertTrue(Mc1201Tables.load(ForwardStage.D_1201).classes.containsKey(supplier));
    }

    @Test
    void the1203StageReadsWhatNeoForge203StillHadOf202() {
        var classes = Mc1201Tables.load(ForwardStage.G_1203).classes;
        assertTrue(classes.containsKey("net/neoforged/neoforge/network/simple/SimpleChannel"));
        assertFalse(classes.containsKey("net/neoforged/neoforge/common/capabilities/Capabilities"));
        assertFalse(Mc1201Tables.load(ForwardStage.G_1204).classes.containsKey("net/neoforged/neoforge/network/simple/SimpleChannel"));
    }

    @Test
    void the1205StageReadsTheStandInsForWhat205StillHad() {
        var classes = Mc1201Tables.load(ForwardStage.G_1205).classes;
        assertTrue(classes.containsKey("net/neoforged/neoforge/event/entity/player/EntityItemPickupEvent"));
        assertTrue(classes.containsKey("net/neoforged/neoforge/event/entity/living/MobSpawnEvent$FinalizeSpawn"));
        assertFalse(classes.containsKey("net/neoforged/neoforge/network/PacketDistributor")); // 20.5 has the host's own shape
        assertFalse(Mc1201Tables.load(ForwardStage.G_1206).classes.containsKey("net/neoforged/neoforge/event/entity/player/EntityItemPickupEvent"));
    }
}
