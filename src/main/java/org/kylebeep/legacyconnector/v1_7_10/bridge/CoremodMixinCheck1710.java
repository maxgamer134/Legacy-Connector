package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Development check for the coremod hook mixins of 1.7.10 (the counterpart of {@code CoremodMixinCheck1122}): the hook mixins inject with
 * {@code require = 0} (a pack without the mods must not fail), so a mixin that no longer matches its target is silent. This looks for the merged handler
 * methods ({@code legacyconnector$coremod...}) in the target classes and reports the ones that are missing. Runs in the client smoke test and the server
 * probe ({@code tools/dev/coremod-sites-1710-probe.js}).
 */
public final class CoremodMixinCheck1710 {
    private static final String[] COMMON = {
        "net.minecraft.world.inventory.AnvilMenu=legacyconnector$coremodMaxCost",
        "net.minecraft.server.network.ServerGamePacketListenerImpl$1=legacyconnector$coremodAttackArrow",
        "net.minecraft.world.level.block.Block=legacyconnector$coremodExploded,legacyconnector$coremodHarvestEnd,legacyconnector$coremodHarvestStart",
        "net.minecraft.world.level.CollisionGetter=legacyconnector$coremodCollisionBoxes",
        "net.minecraft.world.level.block.CrossCollisionBlock=legacyconnector$coremodCrossShape",
        "net.minecraft.world.item.enchantment.EnchantmentHelper=legacyconnector$coremodEnchantability",
        "net.minecraft.world.entity.Entity=legacyconnector$coremodLightHeight,legacyconnector$coremodNoClipMove,legacyconnector$coremodSprintParticles,legacyconnector$coremodStepDistance,legacyconnector$coremodStepDown",
        "net.minecraft.world.level.Explosion=legacyconnector$coremodKnockback",
        "net.minecraft.world.entity.projectile.FireworkRocketEntity=legacyconnector$coremodFireworkLift",
        "net.minecraft.world.entity.FlyingMob=legacyconnector$coremodFlyingTravelEnd",
        "net.minecraft.world.item.ItemStack=legacyconnector$coremodItemTick,legacyconnector$coremodItemUsed",
        "net.minecraft.world.level.Level=legacyconnector$coremodRain,legacyconnector$coremodSetBlock",
        "net.minecraft.world.level.block.LiquidBlock=legacyconnector$coremodLiquidAdded",
        "net.minecraft.world.entity.LivingEntity=legacyconnector$coremodArmorVisibility,legacyconnector$coremodLimbSwing,legacyconnector$coremodPotionParticleName,legacyconnector$coremodSlowFall,legacyconnector$coremodSprint,legacyconnector$coremodSwingTicks",
        "net.minecraft.world.entity.Mob=legacyconnector$coremodAiTasks,legacyconnector$coremodSpawnedLiving",
        "net.minecraft.world.entity.monster.Zombie=legacyconnector$coremodSpawnedZombie,legacyconnector$coremodZombieGroup",
        "net.minecraft.server.MinecraftServer=legacyconnector$coremodLevelsTick,legacyconnector$coremodRunEnds,legacyconnector$coremodRunStarts,legacyconnector$coremodServerTick",
        "net.minecraft.world.inventory.CraftingMenu=legacyconnector$coremodCraftingGrid",
        "net.minecraft.world.entity.monster.AbstractSkeleton=legacyconnector$coremodSpawnedSkeleton",
        "net.minecraft.world.entity.monster.Spider=legacyconnector$coremodSpawnedSpider",
        "net.minecraft.world.entity.npc.Villager=legacyconnector$coremodVillagerAmbient,legacyconnector$coremodVillagerDeath,legacyconnector$coremodVillagerHurt",
        "net.minecraft.world.item.FlintAndSteelItem=legacyconnector$coremodFlintSound",
        "net.minecraft.world.level.block.IronBarsBlock=legacyconnector$coremodPaneConnects",
        "net.minecraft.world.level.levelgen.feature.SnowAndFreezeFeature=legacyconnector$coremodIceOnGen,legacyconnector$coremodSnowOnGen",
        "net.minecraft.world.level.block.SpreadingSnowyDirtBlock=legacyconnector$coremodSpreadTick",
        "net.minecraft.world.entity.Entity=legacyconnector$coremodPushOut",
        "net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal=legacyconnector$coremodClosestVulnerable",
        "net.minecraft.world.level.block.ButtonBlock=legacyconnector$coremodButtonPressed,legacyconnector$coremodStoneButton",
        "net.minecraft.world.entity.player.Player=legacyconnector$coremodAttack,legacyconnector$coremodHurtSound,legacyconnector$coremodUseReach",
        "net.minecraft.server.level.ServerPlayer=legacyconnector$coremodCrouching,legacyconnector$coremodDiving,legacyconnector$coremodInWater,legacyconnector$coremodSprinting,legacyconnector$coremodSwimming,legacyconnector$coremodWalking",
        "net.minecraft.world.level.block.BasePressurePlateBlock=legacyconnector$coremodPlateTick,legacyconnector$coremodPressureEntities",
        "net.minecraft.server.level.ServerLevel=legacyconnector$coremodNeighborNotified,legacyconnector$coremodNeighborsStart,legacyconnector$coremodNeighborsStop,legacyconnector$coremodWeather",
        "net.minecraft.server.network.ServerGamePacketListenerImpl=legacyconnector$coremodSprint",
        "net.minecraft.world.level.SignalGetter=legacyconnector$coremodNeighborPowered,legacyconnector$coremodPowerLevel,legacyconnector$coremodRedstonePower,legacyconnector$coremodStrongPower",
        "net.minecraft.world.entity.ai.targeting.TargetingConditions=legacyconnector$coremodTargetCandidates",
        "net.minecraft.server.level.ChunkMap$TrackedEntity=legacyconnector$coremodTrackingMax,legacyconnector$coremodTrackingRange",
        "net.minecraft.world.entity.player.Player=legacyconnector$coremodBlockReach",
        "net.minecraft.world.entity.Entity=legacyconnector$coremodStepDown"
    };
    private static final String[] CLIENT = {
        "net.minecraft.client.Minecraft=legacyconnector$coremodMusicType,legacyconnector$coremodTextureTick",
        "net.minecraft.client.Options=legacyconnector$coremodOptionsLoaded,legacyconnector$coremodOptionsSaving",
        "net.minecraft.client.gui.components.ChatComponent=legacyconnector$coremodChatEnd,legacyconnector$coremodChatStart",
        "net.minecraft.client.sounds.SoundEngine=legacyconnector$coremodSoundPitch,legacyconnector$coremodSoundRange,legacyconnector$coremodSoundVolume,legacyconnector$coremodSoundVolumePlay",
        "net.minecraft.client.renderer.entity.LivingEntityRenderer=legacyconnector$coremodInvisibleOpacity",
        "net.minecraft.client.renderer.BiomeColors=legacyconnector$coremodWaterColor",
        "net.minecraft.client.renderer.texture.TextureAtlas=legacyconnector$coremodSpriteLoad",
        "net.minecraft.client.renderer.texture.SpriteContents=legacyconnector$coremodSpriteTicker",
        "net.minecraft.client.renderer.texture.SpriteContents$Ticker=legacyconnector$coremodSpriteTick",
        "net.minecraft.client.Options=legacyconnector$coremodClouds",
        "net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen=legacyconnector$coremodCreativeBackground",
        "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen=legacyconnector$coremodCursorStack",
        "net.minecraft.util.profiling.InactiveProfiler=legacyconnector$coremodProfileRootIdle,legacyconnector$coremodProfileSectionIdle,legacyconnector$coremodProfileSectionIdleSwap",
        "net.minecraft.client.sounds.MusicManager=legacyconnector$coremodMusicStarted",
        "net.minecraft.util.profiling.ActiveProfiler=legacyconnector$coremodProfileSection",
        "net.minecraft.client.renderer.GameRenderer=legacyconnector$coremodGuiSection",
        "net.minecraft.client.gui.Gui=legacyconnector$coremodHudSection,legacyconnector$coremodHudSectionSwap",
        "net.minecraft.client.gui.components.DebugScreenOverlay=legacyconnector$coremodOverlaySection",
        "net.minecraft.client.gui.components.ChatComponent=legacyconnector$coremodOverlaySection",
        "net.minecraft.client.gui.components.BossHealthOverlay=legacyconnector$coremodOverlaySection",
        "net.minecraft.util.profiling.ProfilerFiller$1=legacyconnector$coremodProfileRootTee,legacyconnector$coremodProfileSectionTee,legacyconnector$coremodProfileSectionTeeSwap",
        "net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher=legacyconnector$coremodTileRender",
        "net.minecraft.client.renderer.entity.EntityRenderDispatcher=legacyconnector$coremodEntityRender",
        "net.minecraft.client.renderer.LevelRenderer=legacyconnector$coremodBlockDirty,legacyconnector$coremodBlocksDirty",
        "net.minecraft.client.renderer.LevelRenderer=legacyconnector$coremodLightUpdates",
        "net.minecraft.client.multiplayer.MultiPlayerGameMode=legacyconnector$coremodSameBreakingTool",
        "net.minecraft.client.multiplayer.ClientLevel=legacyconnector$coremodBlockChangeReceived",
        "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen=legacyconnector$coremodHotbarKey,legacyconnector$coremodSlotDrawEnd,legacyconnector$coremodSlotDrawStart,legacyconnector$coremodSlotStackFakeItem,legacyconnector$coremodSlotStackItem,legacyconnector$coremodSlotStackOverlay",
        "net.minecraft.client.player.AbstractClientPlayer=legacyconnector$coremodFovWalkSpeed",
        "net.minecraft.client.gui.screens.inventory.AnvilScreen=legacyconnector$coremodMaxCost",
        "net.minecraft.client.renderer.GameRenderer=legacyconnector$coremodMouseOver",
        "net.minecraft.client.gui.screens.InBedChatScreen=legacyconnector$coremodLeaveBed",
        "net.minecraft.client.renderer.LightTexture=legacyconnector$coremodNightVision,legacyconnector$coremodNightVisionAmount",
        "net.minecraft.client.Minecraft=legacyconnector$coremodRightClickDelay",
        "net.minecraft.client.Minecraft=legacyconnector$coremodPickBlock",
        "net.minecraft.client.MouseHandler=legacyconnector$coremodMouseOverride",
        "net.minecraft.client.renderer.ItemInHandRenderer=legacyconnector$coremodHandItemsEnd",
        "net.minecraft.client.renderer.ScreenEffectRenderer=legacyconnector$coremodScreenOverlays",
        "net.minecraft.client.renderer.entity.LivingEntityRenderer=legacyconnector$coremodLimbSwing,legacyconnector$coremodRotateCorpse",
        "net.minecraft.world.food.FoodData=legacyconnector$coremodBeforeFood,legacyconnector$coremodAfterFood",
        "net.minecraft.world.food.FoodData=legacyconnector$coremodBeforeFoodProperties,legacyconnector$coremodAfterFoodProperties",
        "net.minecraft.world.entity.LivingEntity=legacyconnector$coremodHeal",
        "net.minecraft.world.level.block.CactusBlock=legacyconnector$coremodCactusStays",
        "net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity=legacyconnector$coremodFuelPlaced,legacyconnector$coremodFuelAsked",
        "net.minecraft.world.inventory.AbstractFurnaceMenu=legacyconnector$coremodFuelMoved"
    };

    private CoremodMixinCheck1710() {}

    /** Missing handlers by target class (empty when every mixin applied); {@code client} adds the client classes. */
    public static Map<String, List<String>> missing(boolean client) {
        Map<String, List<String>> out = new TreeMap<>();
        check(COMMON, out);
        if (client) check(CLIENT, out);
        return out;
    }

    private static void check(String[] entries, Map<String, List<String>> out) {
        for (String entry : entries) {
            String[] parts = entry.split("=");
            List<String> names = new ArrayList<>(List.of(parts[1].split(",")));
            try {
                Class<?> target = Class.forName(parts[0], false, CoremodMixinCheck1710.class.getClassLoader());
                for (var method : Declared.methods(target)) names.removeIf(n -> method.getName().contains(n)); // Mixin may prefix a handler ("handler$...$name")
            } catch (ClassNotFoundException | LinkageError e) {
                names.add("(class not loadable: " + e.getClass().getSimpleName() + ")");
            }
            if (!names.isEmpty()) out.merge(parts[0], names, (a, b) -> {
                List<String> all = new ArrayList<>(a);
                all.addAll(b);
                return all;
            });
        }
    }

    public static String report(boolean client) {
        Map<String, List<String>> missing = missing(client);
        return missing.isEmpty() ? "all 1.7.10 coremod mixins applied" : "1.7.10 coremod mixin handlers missing: " + missing;
    }
}
