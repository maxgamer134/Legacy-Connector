package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Members a 1.17.1 jar (and the later versions that still had them) named without a row: each row must reach every version whose original has the member. */
class LinkGapRows1171Test {
    private static final String W = "org/kylebeep/legacyconnector/";

    private static void call(String key, String helper, String... versions) {
        for (String v : versions) {
            Mc1201Tables.Call c = Mc1201Tables.forSource(v).calls.get(key);
            assertNotNull(c, v + " lacks " + key);
            assertEquals(helper, c.helper().startsWith("=") ? c.helper() : c.helper() + "." + c.helperName(), v);
        }
    }

    private static void field(String key, String post, String... versions) {
        for (String v : versions) {
            Mc1201Tables.Field f = Mc1201Tables.forSource(v).fields.get(key);
            assertNotNull(f, v + " lacks " + key);
            assertEquals(post, f.post(), v);
        }
    }

    private static void member(String key, String name, String... versions) {
        for (String v : versions) assertEquals(name, Mc1201Tables.forSource(v).members.get(key), v + " " + key);
    }

    /** The versions were read in Forge's patches and classes for each version and in the authlib each version shipped. */
    @Test
    void whatForgeAndAuthlibKept() {
        String state = "com/mojang/blaze3d/platform/GlStateManager.";
        call("net/minecraft/server/level/ServerLevel.initCapabilities()V", W + "v1_15_2/migrate/Wrappers1152.initCapabilities", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1");
        call("com/mojang/authlib/yggdrasil/YggdrasilAuthenticationService.<init>(Ljava/net/Proxy;Ljava/lang/String;)V", W + "v1_16_5/migrate/OtherMc1165.newAuthenticationService",
                "1.16.5", "1.17.1", "1.18.2", "1.19.2");
        for (String xy : List.of("X", "Y")) {
            field(state + "lastBrightness" + xy + ":F", W + "v1_16_5/migrate/GlFixed1165.lastBrightness" + xy, "1.16.5");   // 1.16 sent light through the call Forge watched
            field(state + "lastBrightness" + xy + ":F", W + "v1_20_1/migrate/ForgeMembers1201.lastBrightness" + xy, "1.17.1", "1.18.2", "1.19.2", "1.20.1");
            call(state + "$put$lastBrightness" + xy + "(F)V", W + "v1_20_1/migrate/ForgeMembers1201.lastBrightness" + xy, "1.17.1", "1.18.2", "1.19.2", "1.20.1");
        }
        member("net/minecraft/client/KeyMapping.getKeyModifierDefault()Lnet/neoforged/neoforge/client/settings/KeyModifier;", "getDefaultKeyModifier", "1.16.5", "1.17.1");
        member("net/minecraft/client/KeyMapping.hasKeyCodeModifierConflict(Lnet/minecraft/client/KeyMapping;)Z", "hasKeyModifierConflict", "1.16.5", "1.17.1");
        member("net/minecraft/client/renderer/entity/ItemRenderer.ENCHANT_GLINT_LOCATION:Lnet/minecraft/resources/ResourceLocation;", "ENCHANTED_GLINT_ITEM",
                "1.16.5", "1.17.1", "1.18.2", "1.19.2");
    }

    /** Forge 43's bordered boxes with one width for all four borders: NeoForge has both, drawn on a GuiGraphics. */
    @Test
    void boxesWithOneBorderWidthOf1192() {
        String owner = "net/neoforged/neoforge/client/gui/ScreenUtils.blitWithBorder(Lcom/mojang/blaze3d/vertex/PoseStack;";
        call(owner + "Lnet/minecraft/resources/ResourceLocation;IIIIIIIIIF)V", "=args", "1.19.2");
        call(owner + "IIIIIIIIIF)V", "=args", "1.19.2");
    }

    /** Biomes had numbers of their own up to 1.17.1 (Biomes.TO_NAME, the registry's ids); from 1.18 on a registry's ids are its own. */
    @Test
    void biomeNumbersReach1171AndEndThere() {
        String ids = W + "v1_16_5/newbiome/LegacyBiomeIds1165.";
        for (String owner : List.of("IdMap", "Registry", "WritableRegistry", "MappedRegistry")) {
            call("net/minecraft/core/" + owner + ".getId(Ljava/lang/Object;)I", ids + "registryGetId", "1.16.5", "1.17.1");
            call("net/minecraft/core/" + owner + ".byId(I)Ljava/lang/Object;", ids + "registryById", "1.16.5", "1.17.1");
            for (String v : List.of("1.18.1", "1.18.2", "1.19.2")) {
                for (String m : List.of("getId(Ljava/lang/Object;)I", "byId(I)Ljava/lang/Object;")) {
                    Mc1201Tables.Call c = Mc1201Tables.forSource(v).calls.get("net/minecraft/core/" + owner + "." + m);
                    assertTrue(c == null || !c.helper().endsWith("LegacyBiomeIds1165"), v + " " + owner + "." + m);
                }
            }
        }
        call(W + "v1_16_5/world/DataBiomes1165.byId(I)Lnet/minecraft/resources/ResourceKey;", ids + "key", "1.16.5", "1.17.1");
        String getId = "legacyconnector/v1_20_1/net/minecraftforge/registries/ForgeRegistry.getID(Ljava/lang/Object;)I";
        assertEquals(ids + "forgeGetID", ForgeApiRewrites1201.table("1.17.1").get(getId));
        assertEquals(ids + "forgeGetID", ForgeApiRewrites1201.table("1.16.5").get(getId));
        for (String v : List.of("1.18.1", "1.18.2")) assertTrue(!(ids + "forgeGetID").equals(ForgeApiRewrites1201.table(v).get(getId)), v);
        // the way back answers for the same numbers: getKey(getID(biome)) is the biome's key in every version
        String getKey = "legacyconnector/v1_20_1/net/minecraftforge/registries/ForgeRegistry.getKey(I)Lnet/minecraft/resources/ResourceKey;";
        call(getKey, W + "v1_16_5/migrate/LinkGaps1165.registryKeyById", "1.16.5", "1.17.1");
        for (String v : List.of("1.18.1", "1.18.2", "1.19.2")) {
            Mc1201Tables.Call c = Mc1201Tables.forSource(v).calls.get(getKey);
            assertTrue(c == null || !c.helper().endsWith("LinkGaps1165"), v + " getKey(int)");
        }
        call(getKey, W + "v1_20_1/migrate/MemberGaps1201.registryKeyById", "1.20.1");
    }

    /** 1.18 renamed many vanilla biomes: a name read from a data file is looked up under the new one for 1.16.5 and 1.17.1 mods, and only for them. */
    @Test
    void oldBiomeNamesReach1171AndEndThere() {
        String names = W + "v1_16_5/world/BiomeNames1165.", id = "(Lnet/minecraft/resources/ResourceLocation;)";
        for (String owner : List.of("Registry", "WritableRegistry", "MappedRegistry")) {
            for (String m : List.of("getOptional" + id + "Ljava/util/Optional;", "get" + id + "Ljava/lang/Object;", "containsKey" + id + "Z")) {
                String key = "net/minecraft/core/" + owner + "." + m;
                call(key, names + m.substring(0, m.indexOf('(')), "1.16.5", "1.17.1");
                for (String v : List.of("1.18.1", "1.18.2", "1.19.2")) {
                    Mc1201Tables.Call c = Mc1201Tables.forSource(v).calls.get(key);
                    assertTrue(c == null || !c.helper().endsWith("BiomeNames1165"), v + " " + key);
                }
            }
        }
    }

    /** Read with Mojang's names in each version's client. */
    @Test
    void whatTheGameKept() {
        String[] to1192 = {"1.17.1", "1.18.2", "1.19.2"}, to1201 = {"1.17.1", "1.18.2", "1.19.2", "1.20.1"};
        String game = W + "v1_20_1/migrate/GameMembers1201.", structure = "net/minecraft/world/level/levelgen/structure/";
        call("net/minecraft/world/item/trading/MerchantOffer.<init>(Lnet/minecraft/nbt/CompoundTag;)V", "=args", to1201);
        call("net/minecraft/world/entity/npc/VillagerTrades$ItemsAndEmeraldsToItems.<init>(Lnet/minecraft/world/level/ItemLike;ILnet/minecraft/world/item/Item;III)V",
                game + "itemsAndEmeraldsToItems", to1201);
        call("net/minecraft/stats/StatType.getTranslationKey()Ljava/lang/String;", game + "statTypeKey", to1201);
        call("net/minecraft/network/chat/Component$Serializer.fromJson(Lcom/mojang/brigadier/StringReader;)Lnet/minecraft/network/chat/MutableComponent;", game + "componentFromJson",
                to1201);
        call("net/minecraft/client/gui/components/SubtitleOverlay$Subtitle.<init>(Lnet/minecraft/network/chat/Component;Lnet/minecraft/world/phys/Vec3;)V", "=args", to1201);
        call("net/minecraft/world/item/DiggerItem.$get$blocks()Lnet/minecraft/tags/TagKey;", game + "diggerBlocks", "1.18.2", "1.19.2", "1.20.1");
        call("net/minecraft/world/item/DiggerItem.$get$blocks()L" + W + "v1_17_1/migrate/Tag1171;", W + "v1_17_1/migrate/Tags1171.diggerBlocks", "1.17.1");
        call("net/minecraft/world/entity/AreaEffectCloud.$get$potion()Lnet/minecraft/world/item/alchemy/Potion;", W + "v1_20_1/migrate/GapCompat.cloudGetPotion", to1201);
        for (String gift : List.of("ARMORER", "BUTCHER", "CARTOGRAPHER", "CLERIC", "FARMER", "FISHERMAN", "FLETCHER", "LEATHERWORKER", "LIBRARIAN", "MASON", "SHEPHERD", "TOOLSMITH",
                "WEAPONSMITH")) {
            field("net/minecraft/world/level/storage/loot/BuiltInLootTables." + gift + "_GIFT:Lnet/minecraft/resources/ResourceLocation;", "location", to1201);
        }
        call("net/minecraft/client/resources/language/LanguageInfo.<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Z)V", W + "v1_19_2/migrate/ClientMisc1192.newLanguage",
                to1192);
        member("net/minecraft/world/level/biome/Biome.isColdEnoughToSnow(Lnet/minecraft/core/BlockPos;)Z", "coldEnoughToSnow", "1.17.1");
        call("net/minecraft/server/level/ServerLevel.isPositionEntityTicking(Lnet/minecraft/world/level/ChunkPos;)Z", W + "v1_17_1/migrate/Levels1171.entityTicking", "1.17.1");
        for (String piece : List.of("TemplateStructurePiece", "PoolElementStructurePiece", "ScatteredFeaturePiece")) {
            call(structure + piece + ".addAdditionalSaveData(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/nbt/CompoundTag;)V", "=args", "1.17.1");
        }
        call("net/minecraft/world/level/levelgen/synth/PerlinSimplexNoise.<init>(Lnet/minecraft/util/RandomSource;Ljava/util/stream/IntStream;)V", "=args", "1.17.1");
    }

    /** A mod's horse with its own canWearArmor() that also asks the game's: the game's canUseSlot(slot) reaches the first, and the second asks the game's canUseSlot(BODY). */
    @Test
    void aHorsesArmourGoesInTheBodySlot() {
        String horse = "net/minecraft/world/entity/animal/horse/AbstractHorse", slot = "Lnet/minecraft/world/entity/EquipmentSlot;";
        assertEquals("isBodyArmorItem", Mc1201Tables.forSource("1.20.1").members.get(horse + ".isArmor(Lnet/minecraft/world/item/ItemStack;)Z"));
        ClassNode mod = new ClassNode();
        mod.version = Opcodes.V17;
        mod.access = Opcodes.ACC_PUBLIC;
        mod.name = "test/Zebra";
        mod.superName = horse;
        MethodNode old = new MethodNode(Opcodes.ACC_PUBLIC, "canWearArmor", "()Z", null, null);
        old.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        old.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, horse, "canWearArmor", "()Z", false));
        old.instructions.add(new InsnNode(Opcodes.IRETURN));
        old.maxLocals = old.maxStack = 1;
        mod.methods.add(old);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(mod);
        Mc1201Migration.apply(mod, h, Mc1201Tables.forSource("1.17.1"));
        assertTrue(mod.interfaces.contains(W + "v1_20_1/migrate/LegacyHorseArmor1201"), mod.interfaces.toString());
        assertEquals(1, mod.methods.stream().filter(m -> m.name.equals("canUseSlot") && m.desc.equals("(" + slot + ")Z")).count());
        MethodInsnNode up = null;
        for (var in : old.instructions) if (in instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKESPECIAL) up = c;
        assertNotNull(up);
        assertEquals("canUseSlot(" + slot + ")Z", up.name + up.desc);
    }

    @Test
    void optionsDimensionsAndPacks() {
        String[] to1182 = {"1.17.1", "1.18.2"}, to1192 = {"1.17.1", "1.18.2", "1.19.2"};
        for (String[] o : new String[][] {{"AUTO_JUMP", "autoJump"}, {"TOGGLE_CROUCH", "toggleCrouch"}, {"TOGGLE_SPRINT", "toggleSprint"}, {"USE_FULLSCREEN", "useFullscreen"}}) {
            field(W + "v1_16_5/client/Option1165." + o[0] + ":L" + W + "v1_16_5/client/CycleOption1165;", W + "v1_18_2/client/CycleOptions1182." + o[1], to1182);
        }
        call("net/minecraft/client/Options.$get$darkMojangStudiosBackground()Z", W + "v1_18_2/client/Options1182.darkMojangStudiosBackground", to1182);
        call("net/minecraft/client/gui/components/PlayerTabOverlay.render(Lcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/world/scores/Scoreboard;"
                + "Lnet/minecraft/world/scores/Objective;)V", "=args", to1192);
        call("net/minecraft/server/packs/repository/FolderRepositorySource.<init>(Ljava/io/File;Lnet/minecraft/server/packs/repository/PackSource;)V",
                W + "v1_19_2/migrate/FolderSource1192.of", to1192);
        String id = "Lnet/minecraft/resources/ResourceLocation;", type = "net/minecraft/world/level/dimension/DimensionType";
        call("net/minecraft/data/models/BlockModelGenerators.createFenceGate(Lnet/minecraft/world/level/block/Block;" + id + id + id + id
                + ")Lnet/minecraft/data/models/blockstates/BlockStateGenerator;", W + "v1_19_2/migrate/FenceGateModels1192.createFenceGate", to1192);
        call(type + ".create(Ljava/util/OptionalLong;ZZZZDZZZZZIIIL" + W + "v1_17_1/world/BiomeZoomer1171;" + id + id + "F)L" + type + ";",
                W + "v1_16_5/world/DimensionTypes1165.create", "1.17.1");
        call("net/minecraft/world/effect/MobEffectInstance.writeCurativeItems(Lnet/minecraft/nbt/CompoundTag;)V", W + "v1_20_1/migrate/Cures1201.write", "1.17.1", "1.18.2",
                "1.19.2", "1.20.1");
    }

    @Test
    void geodesAndPlacesOfFeatures() {
        String id = "Lnet/minecraft/resources/ResourceLocation;";
        call("net/minecraft/world/level/levelgen/GeodeBlockSettings.<init>(" + "Lnet/minecraft/world/level/levelgen/feature/stateproviders/BlockStateProvider;".repeat(5)
                + "Ljava/util/List;" + id + id + ")V", "=args", "1.17.1");
        call("net/minecraft/world/level/levelgen/feature/FeaturePlaceContext.<init>(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;"
                + "Ljava/util/Random;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/levelgen/feature/configurations/FeatureConfiguration;)V", "=args", "1.17.1");
    }

    @Test
    void screensShadersAndLoggers() {
        String[] all = {"1.17.1", "1.18.2", "1.19.2", "1.20.1"};
        call("net/minecraft/client/gui/screens/inventory/HorseInventoryScreen.<init>(Lnet/minecraft/world/inventory/HorseInventoryMenu;"
                + "Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/entity/animal/horse/AbstractHorse;)V", "=args", all);
        call("net/minecraft/client/renderer/GameRenderer.getRendertypeTranslucentNoCrumblingShader()Lnet/minecraft/client/renderer/ShaderInstance;",
                W + "v1_20_1/migrate/RemovedCoreShadersClient1201.noCrumbling", all);
        String type = "net/minecraft/client/renderer/RenderType.translucentNoCrumbling()Lnet/minecraft/client/renderer/RenderType;";
        call(type, W + "v1_20_1/migrate/RemovedCoreShadersClient1201.translucentNoCrumbling", all);
        call(type, W + "v1_20_1/migrate/RemovedCoreShadersClient1201.translucentNoCrumbling1165", "1.15.2", "1.16.5");
        field("net/minecraft/client/renderer/RenderStateShard.RENDERTYPE_TRANSLUCENT_NO_CRUMBLING_SHADER:Lnet/minecraft/client/renderer/RenderStateShard$ShaderStateShard;",
                "RemovedCoreShadersClient1201.noCrumblingShard", all);
        field("net/minecraft/network/protocol/common/ServerboundCustomPayloadPacket.BRAND:Lnet/minecraft/resources/ResourceLocation;",
                "GameMembers1201.brandChannel", all);
        call("net/neoforged/neoforge/client/ClientHooks.shouldRender(Lnet/minecraft/world/effect/MobEffectInstance;)Z",
                W + "v1_18_2/client/EffectRenderer1182.listed", "1.17.1", "1.18.2");
        String log = "Lorg/apache/logging/log4j/Logger;";
        field("net/minecraft/server/packs/FilePackResources.LOGGER:" + log, W + "v1_16_5/migrate/PackFiles1165.filePackLogger", "1.16.5", "1.17.1");
        field("net/minecraft/client/multiplayer/resolver/ServerAddressResolver.LOGGER:" + log, W + "v1_16_5/migrate/PackFiles1165.addressLogger", "1.17.1");
    }

    /** Forge 37's overworld layers still read the climate lists (its BiomeInitLayer); Forge 40 and 43 have the class and read it nowhere. */
    @Test
    void theClimateListsPlaceBiomesUpTo1171() {
        String lists = "net/minecraftforge/common/BiomeManager";
        for (String v : new String[] {"1.16.5", "1.17.1"}) {
            for (String inner : new String[] {"", "$BiomeType", "$BiomeEntry"})
                assertEquals(W + "v1_16_5/migrate/BiomeManager1165" + inner, Forge1201Transformer.forgeClasses(v).get(lists + inner), v);
        }
        for (String v : new String[] {"1.18.2", "1.19.2"}) org.junit.jupiter.api.Assertions.assertNull(Forge1201Transformer.forgeClasses(v).get(lists), v);
    }

    /** Up to 1.17 a biome had its height and its surface builder in code: they are kept when the biome is built. */
    @Test
    void aBiomeBuiltInCodeKeepsItsGround() {
        String b = "net/minecraft/world/level/biome/Biome$BiomeBuilder.", self = "Lnet/minecraft/world/level/biome/Biome$BiomeBuilder;", t = W + "v1_16_5/world/BiomeTerrain1165.";
        call(b + "build()Lnet/minecraft/world/level/biome/Biome;", t + "build", "1.16.5", "1.17.1");
        for (String value : List.of("depth", "scale")) call(b + value + "(F)" + self, t + value, "1.16.5", "1.17.1");
        String event = W + "v1_18_2/world/BiomeLoading1182.", ids = W + "v1_16_5/world/Biomes1165.";
        for (String value : List.of("Depth", "Scale")) {
            call(event + "get" + value + "()F", ids + "loading" + value, "1.16.5", "1.17.1");
            call(event + "set" + value + "(F)V", ids + "setLoading" + value, "1.16.5", "1.17.1");
        }
        call("net/minecraft/world/level/biome/MobSpawnSettings$Builder.build()Lnet/minecraft/world/level/biome/MobSpawnSettings;",
                W + "v1_16_5/world/BiomeMembers1165.buildSpawns", "1.16.5", "1.17.1");
        String biome = "net/minecraft/world/level/biome/Biome.", kind = "L" + W + "v1_18_2/world/BiomeCategory1182;";
        call(biome + "$get$biomeCategory()" + kind, W + "v1_16_5/world/BiomeMembers1165.biomeCategory", "1.17.1");
        call(biome + "$get$biomeCategory()" + kind, W + "v1_16_5/world/BiomeMembers1165.categoryOf1165", "1.16.5"); // the same, without the later MOUNTAIN
        call(biome + "$set$biomeCategory(" + kind + ")V", W + "v1_16_5/world/BiomeMembers1165.setBiomeCategory", "1.16.5", "1.17.1");
    }

    /** A copied block kept its material until 1.19.2; 1.20.1 has none. */
    @Test
    void copiedPropertiesKeepTheMaterial() {
        String key = "net/minecraft/world/level/block/state/BlockBehaviour$Properties.ofFullCopy(Lnet/minecraft/world/level/block/state/BlockBehaviour;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        String fabric = "net/fabricmc/fabric/api/object/builder/v1/block/FabricBlockSettings.copy" + key.substring(key.indexOf('('));
        for (String v : new String[] {"1.16.5", "1.17.1", "1.18.2"}) assertEquals("copyInPlace", Mc1201Tables.forSource(v).calls.get(key).helperName(), v);
        assertEquals("copy", Mc1201Tables.forSource("1.19.2").calls.get(key).helperName());
        assertEquals("copyProperties", Mc1201Tables.forSource("1.20.1").calls.get(key).helperName());
        assertEquals("org/kylebeep/legacyconnector/v1_15_2/migrate/Blocks1152", Mc1201Tables.forSource("1.15.2").calls.get(key).helper());
        for (String v : new String[] {"fabric-1.18.2", "fabric-1.19.2"}) assertEquals("copy", Mc1201Tables.forSource(v).calls.get(fabric).helperName(), v);
        assertEquals("copyProperties", Mc1201Tables.forSource("fabric-1.20.1").calls.get(fabric).helperName());
    }

    /** 1.17.1 and 1.18.1 name a vegetation patch's tag by its id; 1.19.2 has three helpers for a structure's settings. Read in each version's client. */
    @Test
    void worldGenerationHelpers() {
        call("net/minecraft/world/level/levelgen/feature/configurations/VegetationPatchConfiguration.<init>(Lnet/minecraft/resources/ResourceLocation;"
                + "Lnet/minecraft/world/level/levelgen/feature/stateproviders/BlockStateProvider;Ljava/util/function/Supplier;Lnet/minecraft/world/level/levelgen/placement/CaveSurface;"
                + "Lnet/minecraft/util/valueproviders/IntProvider;FIFLnet/minecraft/util/valueproviders/IntProvider;F)V",
                W + "v1_16_5/world/FeatureConfigs1165.vegetationPatch", "1.17.1", "1.18.1");
        String step = "Lnet/minecraft/world/level/levelgen/GenerationStep$Decoration;";
        for (String args : List.of("Ljava/util/Map;" + step, step, "")) {
            call("net/minecraft/data/worldgen/Structures.structure(Lnet/minecraft/tags/TagKey;" + args + "Lnet/minecraft/world/level/levelgen/structure/TerrainAdjustment;)"
                    + "Lnet/minecraft/world/level/levelgen/structure/Structure$StructureSettings;", W + "v1_19_2/migrate/Worldgen1192.structureSettings", "1.19.2");
        }
    }

    /** What 1.17.1 alone had, read in its client: the growing plant (a block column since 1.18) and the prototype carvers. */
    @Test
    void whatOnly1171Had() {
        Mc1201Tables t = Mc1201Tables.forSource("1.17.1");
        String feature = "net/minecraft/world/level/levelgen/feature/";
        assertEquals(W + "v1_17_1/world/GrowingPlantFeature1171", t.classes.get(feature + "GrowingPlantFeature"));
        assertEquals(W + "v1_17_1/world/GrowingPlantConfiguration1171", t.classes.get(feature + "configurations/GrowingPlantConfiguration"));
        field(feature + "Feature.GROWING_PLANT:L" + feature + "Feature;", W + "v1_17_1/world/GrowingPlantFeature1171.growingPlant", "1.17.1");
        for (String carver : List.of("PROTOTYPE_CAVE", "PROTOTYPE_CANYON", "PROTOTYPE_CREVICE")) {
            field("net/minecraft/data/worldgen/Carvers." + carver + ":Lnet/minecraft/world/level/levelgen/carver/ConfiguredWorldCarver;",
                    W + "v1_16_5/world/VanillaCarvers1165.field", "1.17.1");
        }
    }
}
