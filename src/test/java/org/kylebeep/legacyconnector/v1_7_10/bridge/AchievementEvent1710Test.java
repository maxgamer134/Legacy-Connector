package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.stats.Achievement;
import legacyconnector.v1_7_10.net.minecraft.stats.AchievementList;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.AchievementEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge asked AchievementEvent before a server player got an achievement; a handler that cancelled it withheld it. */
class AchievementEvent1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    public static final class Refusing {
        final List<Achievement> asked = new ArrayList<>();

        @SubscribeEvent
        public void achievement(AchievementEvent e) {
            asked.add(e.achievement);
            e.setCanceled(true);
        }
    }

    @Test
    void aCancelledAchievementIsNotEarned() throws Exception {
        var modern = Allocated.of(ServerPlayer.class);
        var player = Allocated.of(EntityPlayerMP.class);
        player.mcc$entity = modern;
        var achievement = new Achievement("achievement.testmod.first", "first", 0, 0, Items.book, null);
        var listener = new Refusing();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            player.triggerAchievement(achievement);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(List.of(achievement), listener.asked);
        assertFalse(Achievements1710.recorded(modern, achievement.statId));
    }

    @Test
    void theGamesAdvancementsStandForItsOldAchievements() {
        assertEquals(List.of(AchievementList.diamonds), Achievements1710.vanillaOf(ResourceLocation.withDefaultNamespace("story/mine_diamond")));
        assertEquals(List.of(AchievementList.fullBeacon), Achievements1710.vanillaOf(ResourceLocation.withDefaultNamespace("nether/create_full_beacon")));
        assertEquals(List.of(AchievementList.spawnWither), Achievements1710.vanillaOf(ResourceLocation.withDefaultNamespace("nether/summon_wither")));
        assertEquals(List.of(AchievementList.ghast), Achievements1710.vanillaOf(ResourceLocation.withDefaultNamespace("nether/return_to_sender")));
        assertEquals(List.of(), Achievements1710.vanillaOf(ResourceLocation.withDefaultNamespace("husbandry/root")));
        assertEquals(List.of(), Achievements1710.vanillaOf(ResourceLocation.fromNamespaceAndPath("testmod", "story/mine_diamond")));
    }

    /** A server player whose game knows this one advancement, and the 1.7.10 player of it. */
    private static EntityPlayerMP playerWith(net.minecraft.advancements.AdvancementHolder step) throws Exception {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withServer();
        var game = new net.minecraft.server.ServerAdvancementManager(null);
        game.advancements = java.util.Map.of(step.id(), step);
        var data = Allocated.of(net.minecraft.server.ReloadableServerResources.class);
        Allocated.set(data, net.minecraft.server.ReloadableServerResources.class, "advancements", game);
        var packs = Class.forName("net.minecraft.server.MinecraftServer$ReloadableResources")
                .getDeclaredConstructor(net.minecraft.server.packs.resources.CloseableResourceManager.class, net.minecraft.server.ReloadableServerResources.class);
        packs.setAccessible(true);
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "resources", packs.newInstance(null, data));

        var modern = org.kylebeep.legacyconnector.AServerPlayer.of(level, net.minecraft.world.level.GameType.SURVIVAL);
        var own = Allocated.of(net.minecraft.server.PlayerAdvancements.class);
        Class<?> type = net.minecraft.server.PlayerAdvancements.class;
        Allocated.set(own, type, "progress", new java.util.LinkedHashMap<>());
        Allocated.set(own, type, "progressChanged", new java.util.HashSet<>());
        Allocated.set(own, type, "rootsToUpdate", new java.util.HashSet<>());
        Allocated.set(own, type, "tree", game.tree());
        Allocated.set(own, type, "player", modern);
        Allocated.set(modern, ServerPlayer.class, "advancements", own);
        Allocated.set(modern, ServerPlayer.class, "server", level.getServer());
        var player = Allocated.of(EntityPlayerMP.class);
        player.mcc$entity = modern;
        return player;
    }

    private static net.minecraft.advancements.AdvancementHolder step(String path, int experience) {
        return net.minecraft.advancements.Advancement.Builder.advancement()
                .addCriterion("done", net.minecraft.advancements.CriteriaTriggers.IMPOSSIBLE.createCriterion(new net.minecraft.advancements.critereon.ImpossibleTrigger.TriggerInstance()))
                .rewards(net.minecraft.advancements.AdvancementRewards.Builder.experience(experience))
                .build(ResourceLocation.withDefaultNamespace(path));
    }

    /** A full pyramid under a mod's beacon: an achievement the layer had no step for counted as earned from the start, so nobody could get it. */
    @Test
    void theFullBeaconIsNotEarnedAtTheStart() throws Exception {
        var step = step("nether/create_full_beacon", 0);
        var player = playerWith(step);
        assertFalse(player.hasAchievementUnlocked(AchievementList.fullBeacon), "not earned at the start");
        player.triggerAchievement(AchievementList.fullBeacon);
        assertTrue(player.hasAchievementUnlocked(AchievementList.fullBeacon));
        assertTrue(((ServerPlayer) player.mcc$entity).getAdvancements().getOrStartProgress(step).isDone(), "the game's own advancement comes with it");
    }

    /** Today's advancement pays experience, the old achievement did not: a mod that gives it gives the achievement alone, and the game's way still pays. */
    @Test
    void anAchievementAModGivesPaysNoExperience() throws Exception {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.start();
        var step = step("nether/return_to_sender", 5);
        var player = playerWith(step);
        var modern = (ServerPlayer) player.mcc$entity;
        // no connection: the chat line is not sent
        Allocated.set(modern, ServerPlayer.class, "chatVisibility", net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
        // its parent, the way to the Nether, has no advancement in this game and locks nothing
        player.triggerAchievement(AchievementList.ghast);
        assertTrue(player.hasAchievementUnlocked(AchievementList.ghast));
        assertEquals(0, modern.totalExperience);
        assertFalse(modern.getAdvancements().getOrStartProgress(step).isDone(), "still to be earned in the game");
        modern.getAdvancements().award(step, "done");
        assertEquals(5, modern.totalExperience);
    }

    /** The player leaves and comes back: the achievement is still there, the advancement still open, and it pays once however often the player returns. */
    @Test
    void theOpenAdvancementIsEarnedOnceAfterTheWorldIsLoadedAgain(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.start();
        var step = step("nether/return_to_sender", 5);
        var file = folder.resolve("advancements/player.json");

        var first = joined(step, file, null);
        first.triggerAchievement(AchievementList.ghast);
        var second = joined(step, file, left(first));
        var modern = (ServerPlayer) second.mcc$entity;
        assertTrue(second.hasAchievementUnlocked(AchievementList.ghast));
        assertFalse(modern.getAdvancements().getOrStartProgress(step).isDone());
        assertEquals(0, modern.totalExperience);
        assertTrue(modern.getAdvancements().award(step, "done"));
        assertFalse(modern.getAdvancements().award(step, "done"));
        assertEquals(5, modern.totalExperience);

        var third = joined(step, file, left(second));
        modern = (ServerPlayer) third.mcc$entity;
        assertTrue(third.hasAchievementUnlocked(AchievementList.ghast));
        assertTrue(modern.getAdvancements().getOrStartProgress(step).isDone());
        third.triggerAchievement(AchievementList.ghast);
        assertFalse(modern.getAdvancements().award(step, "done"));
        assertEquals(0, modern.totalExperience, "paid before the player left, not again");
    }

    /** A player whose advancements come from the file, with the data mods keep on the player. */
    private static EntityPlayerMP joined(net.minecraft.advancements.AdvancementHolder step, java.nio.file.Path file, byte[] data) throws Exception {
        var player = playerWith(step);
        var modern = (ServerPlayer) player.mcc$entity;
        Allocated.set(modern, ServerPlayer.class, "chatVisibility", net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
        if (data != null) {
            modern.getPersistentData().merge(net.minecraft.nbt.NbtIo.readCompressed(new java.io.ByteArrayInputStream(data), net.minecraft.nbt.NbtAccounter.unlimitedHeap()));
        }
        Allocated.set(modern, ServerPlayer.class, "advancements", new net.minecraft.server.PlayerAdvancements(net.minecraft.util.datafix.DataFixers.getDataFixer(), null,
                modern.getServer().getAdvancements(), file, modern));
        return player;
    }

    /** Writes the advancements to their file and gives the bytes of the data mods keep on the player. */
    private static byte[] left(EntityPlayerMP player) throws Exception {
        var modern = (ServerPlayer) player.mcc$entity;
        modern.getAdvancements().save();
        var out = new java.io.ByteArrayOutputStream();
        net.minecraft.nbt.NbtIo.writeCompressed(modern.getPersistentData(), out);
        return out.toByteArray();
    }

    /** The steps are looked up by name: a wrong one would count as an advancement a pack removed, and as earned from the start. */
    @Test
    void theGameHasEveryStep() {
        for (Achievement a : Achievements1710.vanilla()) {
            String step = Achievements1710.modernStep(a.statId);
            if (step != null) assertNotNull(net.minecraft.server.MinecraftServer.class.getResource("/data/minecraft/advancement/" + step + ".json"), step);
        }
    }

    /** A field the shim leaves out is declared by the build without a value: mods that read it, or walk the list's fields, got null. */
    @Test
    void theListHasEveryAchievementOfTheGame() throws Exception {
        for (var f : AchievementList.class.getFields()) {
            if (f.getType() == Achievement.class) assertNotNull(f.get(null), f.getName());
        }
        assertEquals("achievement.diamondsToYou", AchievementList.field_150966_x.statId);
        assertEquals(AchievementList.diamonds, AchievementList.field_150966_x.parentAchievement);
    }
}
