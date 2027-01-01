package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Development check for the coremod hook mixins of 1.12.2: the hook mixins inject with {@code require = 0} (a pack without the mods must not fail), so a
 * mixin that no longer matches its target is silent. This looks for the merged handler methods ({@code legacyconnector$coremod...}, or the method
 * a mixin merges as a whole) in the target classes
 * and reports the ones that are missing. Runs in the client smoke test and the server probe.
 */
public final class CoremodMixinCheck1122 {
    static final String[] COMMON = {
        "net.minecraft.world.level.SignalGetter=legacyconnector$coremodRedstonePower,legacyconnector$coremodStrongPower",
        "net.minecraft.world.entity.monster.Slime=legacyconnector$coremodSlimeChunk",
        "net.minecraft.world.entity.LivingEntity=legacyconnector$coremodSlipperiness,legacyconnector$coremodElytraFlag,legacyconnector$coremodElytraStack,legacyconnector$coremodElytraUpdate,legacyconnector$coremodTeleportStart,legacyconnector$coremodTeleportEnd,legacyconnector$coremodTeleportAllowed,legacyconnector$coremodItemUseFinished,legacyconnector$coremodArmorPieceHidden,legacyconnector$coremodG2bShieldBlocked,legacyconnector$coremodG2bTravel,legacyconnector$coremodModernSprintSet",
        "net.minecraft.world.entity.player.Inventory=legacyconnector$coremodPlayerDrops",
        "net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer=legacyconnector$coremodTreeGround",
        "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase=legacyconnector$coremodCollision,legacyconnector$coremodHardness",
        "net.minecraft.world.level.block.entity.BeaconBlockEntity=legacyconnector$coremodBeaconEffects",
        "net.minecraft.world.item.ItemStack=legacyconnector$coremodStackComponent,legacyconnector$coremodModernBookTooltip",
        "net.minecraft.world.item.BannerItem=legacyconnector$coremodBannerTooltipLayers",
        "net.neoforged.neoforge.common.extensions.IItemExtension=legacyconnector$coremodEnchantmentFits",
        "net.minecraft.world.entity.Entity=legacyconnector$coremodGravityConstant1122,legacyconnector$coremodRunningParticles,legacyconnector$coremodInsideBlock,legacyconnector$coremodEntitySize,legacyconnector$coremodR8cMoveEvent",
        "net.minecraft.world.entity.item.ItemEntity=legacyconnector$coremodItemGravityApplied,legacyconnector$coremodItemEntityHurt,legacyconnector$coremodModernItemTouched,legacyconnector$coremodG2bItemEntityDamage,legacyconnector$coremodR8cItemGravity,legacyconnector$coremodR8cItemWaterMotion,legacyconnector$coremodR8cItemLavaMotion,legacyconnector$coremodR8cItemFluidMotion,legacyconnector$coremodR8cItemDrag,legacyconnector$coremodR8cItemBounce,legacyconnector$coremodR8cItemPost,legacyconnector$coremodR8cItemBurn",
        "net.minecraft.world.level.block.FireBlock=legacyconnector$coremodFireTick",
        "net.minecraft.world.entity.ai.goal.SwellGoal=legacyconnector$coremodCreeperSwells,legacyconnector$coremodCreeperTarget",
        "net.minecraft.world.entity.decoration.ItemFrame=legacyconnector$coremodItemFrameUsed",
        "net.minecraft.world.level.biome.Biome=legacyconnector$coremodFreezes,legacyconnector$coremodSnows",
        "net.minecraft.world.level.Level=legacyconnector$coremodRainsInBiome,legacyconnector$coremodBlockChanged",
        "net.minecraft.world.entity.ai.goal.EatBlockGoal=legacyconnector$coremodEatAllowed",
        "net.minecraft.world.entity.ai.behavior.HarvestFarmland=legacyconnector$coremodFarmAllowed",
        "net.minecraft.world.entity.animal.Rabbit$RaidGardenGoal=legacyconnector$coremodRaidAllowed",
        "net.minecraft.world.entity.monster.EnderMan$EndermanTakeBlockGoal=legacyconnector$coremodTakeAllowed",
        "net.minecraft.world.item.ShovelItem=legacyconnector$coremodPathAllowed",
        "net.minecraft.server.level.ServerLevel=legacyconnector$coremodRandomTick",
        "net.minecraft.world.entity.player.Player=legacyconnector$coremodArmorDamage,legacyconnector$coremodElytraStart,legacyconnector$coremodPlayerNoClip,legacyconnector$coremodFoodEaten,legacyconnector$coremodModelPartShown,legacyconnector$coremodSweeps,legacyconnector$coremodModernPeacefulHeal,legacyconnector$coremodModernPeacefulHunger",
        "net.minecraft.world.item.enchantment.EnchantmentHelper=legacyconnector$coremodPostAttack,legacyconnector$coremodTableCandidates,legacyconnector$coremodRemoveIncompatible,legacyconnector$coremodCreatureDamage,legacyconnector$coremodProtection",
        "net.minecraft.world.effect.MobEffectInstance=legacyconnector$coremodEffectParticles",
        "net.minecraft.world.entity.ai.goal.TemptGoal=legacyconnector$coremodTempts",
        "net.minecraft.world.inventory.AnvilMenu=legacyconnector$coremodAnvilMaxLevel,legacyconnector$coremodAnvilFits,legacyconnector$coremodAnvilCompatible,legacyconnector$coremodAnvilLevelCap,legacyconnector$coremodAnvilLevel",
        "net.minecraft.world.entity.Mob=legacyconnector$coremodPickupStart,legacyconnector$coremodPickupKeepsDespawn",
        "net.minecraft.world.food.FoodData=legacyconnector$coremodNaturalRegeneration,legacyconnector$coremodFoodAddition,legacyconnector$coremodFoodPropertiesAddition",
        "net.minecraft.server.players.PlayerList=legacyconnector$coremodWorldInfoSent,legacyconnector$coremodOpAdded,legacyconnector$coremodOpRemoved",
        "net.minecraft.server.level.ServerPlayer=legacyconnector$coremodPlayerUpdateStart,legacyconnector$coremodPlayerUpdateEnd",
        "net.minecraft.world.item.BlockItem=legacyconnector$coremodMayPlace,legacyconnector$coremodG2bSlabUse",
        "net.minecraft.world.entity.projectile.ThrownPotion=legacyconnector$coremodSplashInstant,legacyconnector$coremodSplashEffect",
        "net.minecraft.server.network.ServerGamePacketListenerImpl=legacyconnector$coremodModernVehicleSpeed,legacyconnector$coremodModernVehicleThreshold,legacyconnector$coremodModernVehicleFloating,legacyconnector$coremodModernVehicleFloatBox,legacyconnector$coremodModernCreativeLimit",
        "net.minecraft.util.profiling.ActiveProfiler=legacyconnector$coremodProfilerPush,legacyconnector$coremodProfilerPop,legacyconnector$coremodProfilerPopPush,legacyconnector$coremodProfilerPopPushSupplied",
        "net.minecraft.world.level.block.BedBlock=legacyconnector$coremodBedExplosion",
        "net.minecraft.world.level.block.entity.ChestBlockEntity=getMaxStackSize",
        "net.minecraft.world.item.enchantment.Enchantment=legacyconnector$coremodEnchantmentName",
        "net.minecraft.util.profiling.InactiveProfiler=legacyconnector$coremodProfilerPush,legacyconnector$coremodProfilerPushSupplied,legacyconnector$coremodProfilerPop,legacyconnector$coremodProfilerPopPush,legacyconnector$coremodProfilerPopPushSupplied",
        "net.minecraft.world.level.block.piston.PistonBaseBlock=legacyconnector$coremodPushPlanner,legacyconnector$coremodPushPlanned",
        "net.minecraft.world.level.block.piston.PistonMovingBlockEntity=legacyconnector$coremodPistonTick,legacyconnector$coremodPistonFinishing,legacyconnector$coremodPistonLanding,legacyconnector$coremodPistonFinalLanding",
        "net.minecraft.world.item.BoatItem=legacyconnector$coremodG2bBoatRayTrace",
        "net.minecraft.world.item.BucketItem=legacyconnector$coremodG2bBucketSolid",
        "net.minecraft.world.inventory.ChestMenu=legacyconnector$coremodG2bChestRows",
        "net.minecraft.world.damagesource.DamageSources=legacyconnector$coremodG2bPlayerDamage",
        "net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction=legacyconnector$coremodG2bEnchantRandomly",
        "net.minecraft.world.level.block.entity.TheEndPortalBlockEntity=legacyconnector$coremodG2bEndPortalFace",
        "net.minecraft.util.HttpUtil=legacyconnector$coremodG2bLanPort",
        "net.minecraft.world.item.Item=legacyconnector$coremodG2bItemRayTrace",
        "net.minecraft.world.entity.vehicle.MinecartChest=legacyconnector$coremodG2bMinecartChestSize",
        "net.minecraft.world.level.levelgen.feature.MonsterRoomFeature=legacyconnector$coremodG2bDungeonSpawner",
        "net.minecraft.world.level.levelgen.structure.structures.OceanMonumentPieces$OceanMonumentCoreRoom=legacyconnector$coremodG2bMonumentCoreRoom",
        "net.minecraft.world.inventory.PlayerEnderChestContainer=legacyconnector$coremodG2bEnderChestSize",
        "net.minecraft.world.entity.npc.VillagerTrades$EnchantBookForEmeralds=legacyconnector$coremodG2bEnchantedBookTrade",
        "net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement=legacyconnector$coremodVillageDoors,legacyconnector$coremodTempleBuilt",
        "net.minecraft.world.entity.vehicle.Boat=legacyconnector$coremodModernBoatUpdated",
        "net.minecraft.world.inventory.BrewingStandMenu$FuelSlot=legacyconnector$coremodModernBrewingFuelLimit",
        "net.minecraft.world.inventory.BrewingStandMenu$IngredientsSlot=legacyconnector$coremodModernBrewingIngredientLimit",
        "net.minecraft.world.level.block.entity.BrewingStandBlockEntity=legacyconnector$coremodModernBrewingStandLimit",
        "net.minecraft.world.item.CreativeModeTabs=legacyconnector$coremodModernBooksMaxLevel,legacyconnector$coremodModernBooksAllLevels",
        "net.minecraft.world.item.ElytraItem=legacyconnector$coremodModernElytraChestTaken",
        "net.minecraft.recipebook.ServerPlaceRecipe=legacyconnector$coremodModernRecipeSlot,legacyconnector$coremodModernRecipeStackLimit",
        "net.minecraft.server.commands.EnchantCommand=legacyconnector$coremodR8cEnchant",
        "net.minecraft.world.inventory.CraftingMenu=legacyconnector$coremodR9eWorkbenchMade",
        "net.minecraft.world.level.block.DoorBlock=legacyconnector$coremodR9dDoorUsed,legacyconnector$coremodR9dDoorToggled,legacyconnector$coremodR9dDoorPowered,legacyconnector$coremodR9dLowerHalfBroken,legacyconnector$coremodR9dPartnerBelow,legacyconnector$coremodR9dHalfShape",
    };
    static final String[] CLIENT = {
        "net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer=legacyconnector$coremodArmorHidden,legacyconnector$coremodBodies1122Armor,legacyconnector$coremodPictures1122Glint",
        "net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen=legacyconnector$coremodPictures1122Search",
        "net.minecraft.client.multiplayer.ClientLevel=legacyconnector$coremodSkyColor,legacyconnector$coremodSkyScale,legacyconnector$coremodSkyFloor",
        "net.minecraft.client.renderer.LightTexture=legacyconnector$coremodSunBrightness",
        "net.minecraft.client.Camera=legacyconnector$coremodCameraZoom",
        "net.minecraft.client.renderer.entity.EntityRenderDispatcher=legacyconnector$coremodFlame,legacyconnector$coremodRender1122EntityDraw,legacyconnector$coremodShadowFireFlames,legacyconnector$coremodShadowFireShadow",
        "net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer=legacyconnector$coremodShoulderTag,legacyconnector$coremodShoulderTagEnd",
        "net.minecraft.client.renderer.entity.ParrotRenderer=legacyconnector$coremodShoulderTexture",
        "net.minecraft.client.renderer.LevelRenderer=legacyconnector$coremodRainDrawn,legacyconnector$coremodBiomeRains,legacyconnector$coremodSunrise,legacyconnector$coremodRainParticles,legacyconnector$coremodRainRendered,legacyconnector$coremodModernRainTick,legacyconnector$coremodModernRainParticleAt,legacyconnector$coremodModernRainDrawnAt,legacyconnector$coremodModernEntitiesDrawn,legacyconnector$coremodModernPartyRange,legacyconnector$coremodR8SectionDrawn,legacyconnector$coremodR8SectionOffset,legacyconnector$coremodR8SectionsDrawn,legacyconnector$coremodBlockDamage,legacyconnector$coremodGlintTintFlush",
        "net.minecraft.client.player.LocalPlayer=legacyconnector$coremodClientElytra,legacyconnector$coremodModernDrop,legacyconnector$coremodModernUseSlowed,legacyconnector$coremodModernDismount,legacyconnector$coremodModernRespawn",
        "net.minecraft.client.renderer.LightTexture=legacyconnector$coremodLightmapStart,legacyconnector$coremodLightmapSkyFactor,legacyconnector$coremodLightmapSkyBase,legacyconnector$coremodLightmapColourFactor,legacyconnector$coremodLightmapColourBase,legacyconnector$coremodLightmapGamma,legacyconnector$coremodLightmapEnd,legacyconnector$coremodLightmapNether,legacyconnector$coremodLightmapFinished",
        "net.minecraft.client.Camera=legacyconnector$coremodModernViewDistance,legacyconnector$coremodModernCameraClip,legacyconnector$coremodCameraOffset",
        "net.minecraft.client.multiplayer.ClientPacketListener=legacyconnector$coremodModernJoinStart,legacyconnector$coremodModernJoinEnd,legacyconnector$coremodModernConnectionClosed,legacyconnector$coremodModernBlockChanged,legacyconnector$coremodModernChunkData,legacyconnector$coremodModernMultiBlockChanged,legacyconnector$coremodModernBorderInit,legacyconnector$coremodModernBorderCenter,legacyconnector$coremodModernBorderLerp,legacyconnector$coremodModernBorderSize,legacyconnector$coremodModernBorderWarnBlocks,legacyconnector$coremodModernBorderWarnTime",
        "net.minecraft.client.renderer.GameRenderer=legacyconnector$coremodModernPicked,legacyconnector$coremodModernGuiPass,legacyconnector$coremodModernWorldDrawn,legacyconnector$coremodWorldPassCamera,legacyconnector$coremodPickRayEnd,legacyconnector$coremodPickRayStart",
        "net.minecraft.client.player.AbstractClientPlayer=legacyconnector$coremodRender1122Cape",
        "net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher=legacyconnector$coremodRender1122TileDraw",
        "net.minecraft.client.renderer.entity.layers.ElytraLayer=legacyconnector$coremodRender1122ElytraHidden,legacyconnector$coremodRender1122ElytraStack,legacyconnector$coremodBodies1122Wings",
        "net.minecraft.client.gui.GuiGraphics=legacyconnector$coremodRender1122GuiItem,legacyconnector$coremodRender1122SlotOverlay,legacyconnector$coremodRender1122CountText",
        "net.minecraft.client.renderer.entity.ItemEntityRenderer=legacyconnector$coremodRender1122ItemEntity,legacyconnector$coremodRender1122ItemEntityEnd,legacyconnector$coremodRender1122SpreadStart,legacyconnector$coremodRender1122Spread,legacyconnector$coremodRender1122Count",
        "net.minecraft.client.renderer.entity.ItemRenderer=legacyconnector$coremodRender1122StaticStart,legacyconnector$coremodRender1122StaticEnd,legacyconnector$coremodRender1122ItemDraw,legacyconnector$coremodRender1122ItemModelDraw,legacyconnector$coremodGlintTint",
        "net.minecraft.client.renderer.entity.LivingEntityRenderer=legacyconnector$coremodRender1122Pose,legacyconnector$coremodRender1122ModelDrawn,legacyconnector$coremodRender1122Scale,legacyconnector$coremodRender1122RotationsStart,legacyconnector$coremodRender1122RotationsEnd,legacyconnector$coremodBodies1122Scaled,legacyconnector$coremodBodies1122BipedStart",
        "net.minecraft.client.renderer.entity.player.PlayerRenderer=legacyconnector$coremodRender1122RollAcos,legacyconnector$coremodRender1122ArmPosed,legacyconnector$coremodRender1122RightArmDrawn,legacyconnector$coremodRender1122LeftArmDrawn,legacyconnector$coremodBodies1122Turned,legacyconnector$coremodBodies1122Parts,legacyconnector$coremodBodies1122ArmColor",
        "net.minecraft.client.gui.screens.Screen=legacyconnector$coremodRender1122BackgroundTop,legacyconnector$coremodRender1122BackgroundBottom",
        "net.minecraft.client.renderer.entity.layers.CapeLayer=legacyconnector$coremodCapeShown,legacyconnector$coremodCapeChest",
        "net.minecraft.client.resources.language.ClientLanguage=legacyconnector$coremodLanguageEntries,legacyconnector$coremodTranslationsLoaded",
        "net.minecraft.client.multiplayer.ClientLevel=legacyconnector$coremodAddEntity",
        "net.minecraft.client.gui.components.EditBox=legacyconnector$coremodTextFocus",
        "com.mojang.blaze3d.platform.GlStateManager=legacyconnector$coremodBlendFunction,legacyconnector$coremodBlendFuncSeparate,legacyconnector$coremodDisableBlend,legacyconnector$coremodDepthMask",
        "net.minecraft.client.renderer.texture.HttpTexture=legacyconnector$coremodSkinProcessed",
        "net.minecraft.client.renderer.ItemInHandRenderer=legacyconnector$coremodHandAttackStrength",
        "net.minecraft.client.multiplayer.MultiPlayerGameMode=legacyconnector$coremodStopUsing",
        "com.mojang.blaze3d.systems.RenderSystem=legacyconnector$coremodShaderColorAlpha",
        "net.minecraft.client.resources.SplashManager=legacyconnector$coremodSplashes",
        "com.mojang.blaze3d.platform.Window=legacyconnector$coremodGuiScaleUnicode",
        "net.minecraft.client.gui.components.BossHealthOverlay=legacyconnector$coremodModernBossBars",
        "net.minecraft.client.gui.Gui=legacyconnector$coremodModernCrosshairMode,legacyconnector$coremodBodies1122Crosshair,legacyconnector$coremodBodies1122Hotbar",
        "net.minecraft.client.renderer.block.BlockRenderDispatcher=legacyconnector$coremodBodies1122State",
        "net.minecraft.client.model.HumanoidModel=legacyconnector$coremodBodies1122MobPosed",
        "net.minecraft.client.model.VexModel=legacyconnector$coremodBodies1122VexPosed",
        "net.minecraft.client.DeltaTracker$Timer=legacyconnector$coremodClock1122Ticks",
        "net.minecraft.client.server.IntegratedServer=legacyconnector$coremodClock1122ServerTick",
        "net.minecraft.client.multiplayer.resolver.ServerAddress=legacyconnector$coremodClock1122Address",
        "net.minecraft.client.player.KeyboardInput=legacyconnector$coremodModernStrafe",
        "net.minecraft.client.Options=legacyconnector$coremodModernOptionsFix",
        "net.minecraft.client.renderer.blockentity.PistonHeadRenderer=legacyconnector$coremodModernPistonDrawn",
        "net.minecraft.client.KeyboardHandler=legacyconnector$coremodR8cKeyPress,legacyconnector$coremodR8cNarratorKey",
        "net.minecraft.client.gui.screens.worldselection.SelectWorldScreen=legacyconnector$coremodR8cWorldListDrawn",
        "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$RebuildTask=legacyconnector$coremodR8CompileSection,legacyconnector$coremodR8Compile",
        "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection=legacyconnector$coremodR8SectionMoved",
        "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$ResortTransparencyTask=legacyconnector$coremodR8Resort",
        "net.minecraft.client.renderer.chunk.SectionCompiler=legacyconnector$coremodR8BlockEntity,legacyconnector$coremodR8LayersFilled",
    };

    private CoremodMixinCheck1122() {}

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
                Class<?> target = Class.forName(parts[0], false, CoremodMixinCheck1122.class.getClassLoader());
                for (var method : Declared.methods(target)) names.removeIf(n -> method.getName().contains(n)); // Mixin may prefix a handler ("handler$...$name")
            } catch (ClassNotFoundException | LinkageError e) {
                names.add("(class not loadable: " + e.getClass().getSimpleName() + ")");
            }
            if (!names.isEmpty()) out.put(parts[0], names);
        }
    }

    public static String report(boolean client) {
        Map<String, List<String>> missing = missing(client);
        return missing.isEmpty() ? "all coremod mixins (rounds 5 and 6) applied" : "coremod mixin handlers missing: " + missing;
    }
}
