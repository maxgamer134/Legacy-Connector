package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.mapping.ForwardMembers;
import org.kylebeep.legacyconnector.loader.synth.LegacyFields;
import org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData;
import org.kylebeep.legacyconnector.loader.synth.LegacyMethods;

/** The 1.5.2 / 1.4.7 API gap rows of forward/1.5.2/member-manual.tsv (tools/dev/agent-tasks/1.5.2-gaps.md): the renames reach 1.7.10 members, the call rules are loaded for both versions. */
class Forward152GapsTest {
    private static final LegacyHierarchyData H17 = LegacyHierarchyData.forVersion(LegacyVersion.V1_7_10);
    private static final Map<String, Map<String, List<LegacyFields.Field>>> FIELDS = new java.util.HashMap<>();

    private static boolean hasMethod(String owner, String name, String desc) {
        for (var m : LegacyMethods.of(LegacyVersion.V1_7_10, owner)) if (m.name().equals(name) && m.desc().equals(desc)) return true;
        return false;
    }

    private static boolean hasField(String owner, String name) {
        for (var f : FIELDS.computeIfAbsent("1.7.10", LegacyFields::byOwner).getOrDefault(owner, List.of())) if (f.name().equals(name)) return true;
        return false;
    }

    private void renamesMethod(LegacyVersion v, String owner, String name, String desc, String target) {
        assertEquals(target, ForwardMembers.forVersion(v).method(owner, name, desc, null), v + " " + owner + "." + name);
        assertTrue(hasMethod(owner, target, desc) || hasMethod(owner, target, desc.replace("entity/EntityLiving;", "entity/EntityLivingBase;")), "1.7.10 has no " + owner + "." + target + desc);
    }

    @Test
    void methodRenamesReachRealMembers() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            renamesMethod(v, "net/minecraft/world/Explosion", "func_94613_c", "()Lnet/minecraft/entity/EntityLiving;", "getExplosivePlacedBy");
            renamesMethod(v, "net/minecraft/tileentity/TileEntity", "func_85027_a", "(Lnet/minecraft/crash/CrashReportCategory;)V", "addInfoToCrashReport");
            renamesMethod(v, "net/minecraft/tileentity/TileEntityChest", "func_98041_l", "()I", "getChestType");
            renamesMethod(v, "net/minecraft/command/CommandBase", "func_82359_c", "(Lnet/minecraft/command/ICommandSender;Ljava/lang/String;)Lnet/minecraft/entity/player/EntityPlayerMP;", "getPlayer");
            renamesMethod(v, "net/minecraft/scoreboard/Scoreboard", "func_96508_e", "(Ljava/lang/String;)Lnet/minecraft/scoreboard/ScorePlayerTeam;", "getPlayersTeam");
            renamesMethod(v, "net/minecraft/entity/player/EntityPlayer", "func_96122_a", "(Lnet/minecraft/entity/player/EntityPlayer;)Z", "canAttackPlayer");
            renamesMethod(v, "net/minecraft/inventory/Container", "func_94531_b", "(Lnet/minecraft/inventory/Slot;)Z", "canDragIntoSlot");
            renamesMethod(v, "net/minecraft/tileentity/TileEntityHopper", "isCoolingDown", "()Z", "isOnTransferCooldown");
        }
    }

    /** A mod's block that says its updates may wait is asked under the name 1.7.10 has for the question. */
    @Test
    void whetherABlockNeedsItsUpdatesAtOnce() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_6_4, LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) renamesMethod(v, "net/minecraft/block/Block", "func_82506_l", "()Z", "requiresUpdates");
    }

    @Test
    void hangingFieldsAreRenamed() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            ForwardMembers t = ForwardMembers.forVersion(v);
            assertEquals("field_146063_b", t.field("net/minecraft/entity/EntityHanging", "xPosition", null));
            assertEquals("field_146064_c", t.field("net/minecraft/entity/EntityHanging", "yPosition", null));
            assertEquals("field_146062_d", t.field("net/minecraft/entity/EntityHanging", "zPosition", null));
            assertTrue(hasField("net/minecraft/entity/EntityHanging", "field_146063_b"));
        }
    }

    /** 1.4.7 / 1.5.2 bucket placement with the fizz position as doubles goes to the shim's (World, x, y, z) form. */
    @Test
    void bucketPlacementWithDoublesIsRedirected() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            String[] rule = ForwardMembers.forVersion(v).callRules().get("net/minecraft/item/ItemBucket.tryPlaceContainedLiquid(Lnet/minecraft/world/World;DDDIII)Z");
            assertNotNull(rule, v + " has no bucket redirect");
            assertEquals("static", rule[4]);
        }
    }

    /**
     * The rail shape helper: 1.4.7 RailLogic and 1.5.2 / 1.6.4 BlockBaseRailLogic are the shim's inner BlockRailBase.Rail; its refresh is
     * func_150655_a, and 1.4.7's constructor (a BlockRail first) takes the rail as the outer BlockRailBase.
     */
    @Test
    void railLogicOfEveryEraIsTheShimsRail() {
        String rail = "net/minecraft/block/BlockRailBase$Rail";
        assertEquals(rail, org.kylebeep.legacyconnector.loader.mapping.ForwardRenames.map(LegacyVersion.V1_4_7, "net/minecraft/src/RailLogic"));
        assertEquals(rail, org.kylebeep.legacyconnector.loader.mapping.ForwardRenames.map(LegacyVersion.V1_5_2, "net/minecraft/block/BlockBaseRailLogic"));
        assertEquals(rail, org.kylebeep.legacyconnector.loader.mapping.ForwardRenames.map(LegacyVersion.V1_6_4, "net/minecraft/block/BlockBaseRailLogic"));
        assertTrue(hasMethod(rail, "func_150655_a", "(ZZ)V"));
        assertEquals("func_150655_a", ForwardMembers.forVersion(LegacyVersion.V1_4_7).method("net/minecraft/src/RailLogic", "refreshTrackShape", "(ZZ)V", null));
        for (LegacyVersion v : List.of(LegacyVersion.V1_6_4, LegacyVersion.V1_5_2))
            assertEquals("func_150655_a", ForwardMembers.forVersion(v).method("net/minecraft/block/BlockBaseRailLogic", "func_94511_a", "(ZZ)V", null), v.toString());
        String[] ctor = ForwardMembers.forVersion(LegacyVersion.V1_4_7).constructorRules()
                .get(rail + ".<init>(Lnet/minecraft/block/BlockRail;Lnet/minecraft/world/World;III)V");
        assertNotNull(ctor);
        assertEquals("(Lnet/minecraft/block/BlockRailBase;Lnet/minecraft/world/World;III)V", ctor[3]);
        assertEquals("args", ctor[4]);
    }

    /** 1.4.7's second explosion source reads the one 1.5 kept (the shim's DamageSource.explosion). */
    @Test
    void secondExplosionSourceIsTheExplosionSource() {
        assertEquals("explosion", ForwardMembers.forVersion(LegacyVersion.V1_4_7).field("net/minecraft/util/DamageSource", "explosion2", null));
    }

    @Test
    void constructorAndCallRulesAreLoaded() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            ForwardMembers t = ForwardMembers.forVersion(v);
            for (String key : List.of(
                    "net/minecraft/entity/ai/EntityAIMoveTowardsRestriction.<init>(Lnet/minecraft/entity/EntityCreature;F)V",
                    "net/minecraft/entity/ai/EntityAIMoveThroughVillage.<init>(Lnet/minecraft/entity/EntityCreature;FZ)V",
                    "net/minecraft/entity/ai/EntityAIMoveTowardsTarget.<init>(Lnet/minecraft/entity/EntityCreature;FF)V",
                    "net/minecraftforge/event/entity/living/EnderTeleportEvent.<init>(Lnet/minecraft/entity/EntityLivingBase;DDDI)V",
                    "net/minecraftforge/liquids/LiquidTank.<init>(IIILnet/minecraft/tileentity/TileEntity;)V")) {
                String[] rule = t.constructorRules().get(key);
                assertNotNull(rule, v + " has no constructor rule for " + key);
                assertEquals("args", rule[4]);
            }
            // the shim has this constructor: a rule would drop the sheet the mod names, and its tile would be painted on the game's (#766)
            org.junit.jupiter.api.Assertions.assertNull(t.constructorRules()
                    .get("net/minecraft/src/ModTextureAnimation.<init>(IILjava/lang/String;Ljava/awt/image/BufferedImage;I)V"), v.toString());
            assertNotNull(t.callRules().get("net/minecraft/client/renderer/RenderGlobal.drawSelectionBox(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/MovingObjectPosition;ILnet/minecraft/item/ItemStack;F)V"));
            assertNotNull(t.callRules().get("cpw/mods/fml/common/ObfuscationReflectionHelper.setPrivateValue(Ljava/lang/Class;Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Object;)V"));
            assertNotNull(t.callRules().get("cpw/mods/fml/client/registry/RenderingRegistry.getUniqueTextureIndex(Ljava/lang/String;)I"));
            assertNotNull(t.fieldCallRules().get("net/minecraft/block/BlockLeaves.LEAF_TYPES"));
            assertNotNull(t.fieldCallRules().get("cpw/mods/fml/common/ObfuscationReflectionHelper.obfuscation"));
        }
    }

    /** The two old constructors stay two: with settings first the world asks for its chunk provider, with the provider first (Forge) it does not. */
    @Test
    void worldConstructorsOnlyLoseTheLogAgent() {
        String start = "(Lnet/minecraft/world/storage/ISaveHandler;Ljava/lang/String;", profiler = "Lnet/minecraft/profiler/Profiler;";
        String settingsFirst = "Lnet/minecraft/world/WorldSettings;Lnet/minecraft/world/WorldProvider;";
        String providerFirst = "Lnet/minecraft/world/WorldProvider;Lnet/minecraft/world/WorldSettings;";
        for (LegacyVersion v : List.of(LegacyVersion.V1_6_4, LegacyVersion.V1_5_2)) {
            for (String middle : List.of(settingsFirst, providerFirst)) {
                String[] rule = ForwardMembers.forVersion(v).constructorRules()
                        .get("net/minecraft/world/World.<init>" + start + middle + profiler + "Lnet/minecraft/logging/ILogAgent;)V");
                assertNotNull(rule, v + " " + middle);
                assertEquals(start + middle + profiler + ")V", rule[3], v.toString());
                assertEquals(List.of("0", "1", "2", "3", "4"), List.of(rule).subList(5, rule.length), v.toString());
            }
        }
        assertNotNull(H17.get("net/minecraft/world/World"));
    }

    /** Forge 1.4.7's WorldGenMinable(id, meta, count) is not 1.5's (id, count, targetId): only 1.4.7 gets the stone target appended. */
    @Test
    void worldGenMinableMetaConstructorOf147() {
        String key = "net/minecraft/world/gen/feature/WorldGenMinable.<init>(III)V";
        String[] rule = ForwardMembers.forVersion(LegacyVersion.V1_4_7).constructorRules().get(key);
        assertNotNull(rule);
        assertEquals("(IIII)V", rule[3]);
        assertEquals(List.of("0", "1", "2", "-1:legacyconnector/v1_6_4/forward/Forward152#stoneId#()I"), List.of(rule).subList(5, rule.length));
        assertEquals(null, ForwardMembers.forVersion(LegacyVersion.V1_5_2).constructorRules().get(key));
    }

    private static List<String> constructorArgs(LegacyVersion v, String owner, String desc) {
        String[] rule = ForwardMembers.forVersion(v).constructorRules().get(owner + ".<init>" + desc);
        return rule == null ? null : List.of(rule).subList(3, rule.length);
    }

    /** Vanilla 1.2.5 to 1.6.4: WorldGenSand(radius, id). The rule only swaps the two, so the descriptor stays. */
    @Test
    void theRadiusOfASandDiscCameBeforeItsBlock() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_6_4, LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            assertEquals(List.of("(II)V", "args", "1", "0"), constructorArgs(v, "net/minecraft/world/gen/feature/WorldGenSand", "(II)V"), v.toString());
        }
    }

    /** Vanilla 1.4.7 and 1.5.2: the last number is the metadata, the one before a side the particle did not use (its icon was that of side 0). */
    @Test
    void aDiggingParticleGetsTheMetadataAsMetadata() {
        String owner = "net/minecraft/client/particle/EntityDiggingFX", to = "(Lnet/minecraft/world/World;DDDDDDLnet/minecraft/block/Block;II";
        List<String> want = List.of(to + ")V", "args", "0", "1", "2", "3", "4", "5", "6", "7", "9", "-1:legacyconnector/v1_6_4/forward/Forward152#zero#()I");
        assertEquals(want, constructorArgs(LegacyVersion.V1_4_7, owner, to + ")V"));
        assertEquals(want, constructorArgs(LegacyVersion.V1_5_2, owner, to + "Lnet/minecraft/client/renderer/texture/TextureManager;)V"));
        assertEquals(null, constructorArgs(LegacyVersion.V1_6_4, owner, to + ")V"), "up to 1.5.2 only");
    }

    /** Vanilla 1.4.7: RenderSnowball(icon index) and WorldGenHellLava(id); 1.5 changed both. */
    @Test
    void theSnowballRendererAndTheLavaSpringOf147() {
        assertEquals(List.of("(Lnet/minecraft/util/IIcon;)V", "args",
                "0:org/kylebeep/legacyconnector/v1_6_4/bridge/Redirects147#itemsIcon#(I)Lnet/minecraft/util/IIcon;"),
                constructorArgs(LegacyVersion.V1_4_7, "net/minecraft/client/renderer/entity/RenderSnowball", "(I)V"));
        assertEquals(List.of("(IZ)V", "args", "0", "-1:legacyconnector/v1_6_4/forward/Forward152#no#()Z"),
                constructorArgs(LegacyVersion.V1_4_7, "net/minecraft/world/gen/feature/WorldGenHellLava", "(I)V"));
        assertEquals(null, constructorArgs(LegacyVersion.V1_5_2, "net/minecraft/client/renderer/entity/RenderSnowball", "(I)V"));
    }

    @Test
    void namesOfTheStandInReportResolve() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            ForwardMembers t = ForwardMembers.forVersion(v);
            assertEquals("timeInPortal", t.field("net/minecraft/client/entity/EntityPlayerSP", "timeInPortal", null), v + ": the player's own timer");
            assertEquals("portalCounter", t.field("net/minecraft/entity/Entity", "timeInPortal", null), v + ": the entity's counter");
            assertEquals("chestType", t.field("net/minecraft/block/BlockChest", "isTrapped", null));
            renamesMethod(v, "net/minecraft/client/gui/GuiScreen", "func_85041_a", "(IIIJ)V", "mouseClickMove");
            assertEquals("getLastAttacker", t.method("net/minecraft/entity/EntityLiving", "getLastAttackingEntity", "()Lnet/minecraft/entity/EntityLiving;", null));
            assertEquals("toolDamageVsEntity", t.fieldCallRules().get("net/minecraft/item/ItemTool.damageVsEntity")[6]);
            assertEquals("setToolDamageVsEntity", t.fieldSetRules().get("net/minecraft/item/ItemTool.damageVsEntity")[5]);
        }
    }

    /** Up to 1.4.5 the shaped addRecipe returned nothing under an id of its own; up to 1.2.5 the world's height had no name the join finds. */
    @Test
    void theShapedRecipeAndTheWorldHeightOfTheEarlierReleases() {
        ForwardMembers t = ForwardMembers.forVersion(LegacyVersion.V1_4_7);
        String[] rule = t.callRules().get("net/minecraft/item/crafting/CraftingManager.func_77595_a(Lnet/minecraft/item/ItemStack;[Ljava/lang/Object;)V");
        assertNotNull(rule);
        assertEquals("call-pop", rule[4]);
        assertEquals("addRecipe", rule[5]);
        assertTrue(hasMethod("net/minecraft/item/crafting/CraftingManager", rule[5], rule[6]), rule[6]);
        for (String owner : List.of("net/minecraft/world/World", "net/minecraft/world/IBlockAccess")) {
            assertEquals("getHeight", t.method(owner, "mcc125$getHeight", "()I", null), owner);
            assertTrue(hasMethod(owner, "getHeight", "()I"), owner);
        }
    }

    /** The icons of a liquid and the wire by 1.5's texture names; 1.4.7's result types, rail count and fire of any block. */
    @Test
    void retypedCallsGoToTheirHelpers() {
        String icon = "(Ljava/lang/String;)Lnet/minecraft/util/IIcon;";
        for (LegacyVersion v : List.of(LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            var rules = ForwardMembers.forVersion(v).callRules();
            for (String key : List.of("net/minecraft/block/BlockLiquid.func_94424_b" + icon, "net/minecraft/block/BlockRedstoneWire.func_94409_b" + icon)) {
                assertNotNull(rules.get(key), v + " " + key);
                assertEquals("static", rules.get(key)[4], key);
            }
        }
        var rules = ForwardMembers.forVersion(LegacyVersion.V1_4_7).callRules();
        var later = ForwardMembers.forVersion(LegacyVersion.V1_5_2).callRules();
        String run = "net/minecraft/tileentity/TileEntityCommandBlock.executeCommandOnPowered(Lnet/minecraft/world/World;)V";
        assertEquals("call-pop", rules.get(run)[4]);
        assertEquals(null, later.get(run));
        for (String key : List.of("net/minecraft/world/IBlockAccess.isBlockProvidingPowerTo(IIII)Z",
                "net/minecraft/block/BlockRailBase$Rail.getAdjacentTrackCount(Lnet/minecraft/block/BlockRailBase$Rail;)I",
                "net/minecraft/client/renderer/RenderBlocks.renderBlockFire(Lnet/minecraft/block/Block;III)Z")) {
            assertNotNull(rules.get(key), key);
            assertEquals("static", rules.get(key)[4], key);
            assertEquals(null, later.get(key), key);
        }
        assertEquals("aiMoveSpeed", ForwardMembers.forVersion(LegacyVersion.V1_4_7).fieldCallRules().get("net/minecraft/entity/EntityLivingBase.AIMoveSpeed")[6]);
    }
}
