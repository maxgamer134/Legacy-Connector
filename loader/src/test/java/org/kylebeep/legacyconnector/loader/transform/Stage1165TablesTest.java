package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** The tables of forward stage A1 (1.16.5 to 1.17.1): rows parse, and every helper row names a static helper method of the descriptor the rewrite calls. */
class Stage1165TablesTest {
    /** Compiled classes of the runtime (the root project's javac output); the helper checks are skipped when they were not built. */
    private static final Path CLASSES = Path.of("..", "build", "classes", "java", "main");

    private static List<String[]> rows(String file) throws IOException {
        List<String[]> out = new ArrayList<>();
        try (InputStream in = ForwardStage.A1_1165.open(file)) {
            if (in == null) return out;
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (l.isBlank() || l.startsWith("#")) continue;
                out.add(l.strip().split("\t", -1));
            }
        }
        return out;
    }

    private final Map<String, Set<String>> statics = new HashMap<>();

    private Set<String> staticsOf(String cls) {
        return statics.computeIfAbsent(cls, c -> {
            Path f = CLASSES.resolve(c + ".class");
            Set<String> out = new HashSet<>();
            if (!Files.exists(f)) return out;
            try {
                new ClassReader(Files.readAllBytes(f)).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                        if ((access & Opcodes.ACC_STATIC) != 0) out.add(name + desc);
                        return null;
                    }
                }, ClassReader.SKIP_CODE);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            return out;
        });
    }

    /** A hand-curated class row wins over the generated row for the same 1.16 class, even when the generated one stands below it. */
    @Test
    void handClassRowsWinOverGeneratedOnes() {
        Mc1201Tables t = Mc1201Tables.load(ForwardStage.A1_1165);
        assertEquals("org/kylebeep/legacyconnector/v1_16_5/migrate/AlphaStateShard1165", t.classes.get("net/minecraft/client/renderer/RenderStateShard$AlphaStateShard"));
        assertEquals("org/kylebeep/legacyconnector/v1_16_5/migrate/TickableBlockEntity1165", t.classes.get("net/minecraft/world/level/block/entity/TickableBlockEntity"));
    }

    /** The wide rows of 2026-12-17: option fields, level and AI reshapes, the scheduled tick stand-ins and the dimension type keys, over the whole chain. */
    @Test
    void wideRowsCompose() {
        Mc1201Tables t = Mc1201Tables.forSource("1.16.5");
        String options = "org/kylebeep/legacyconnector/v1_16_5/client/Options1165";
        assertEquals(options, t.calls.get("net/minecraft/client/Options.$get$renderDistance()I").helper());
        assertEquals("setLocationFromBoundingbox", t.calls.get("net/minecraft/world/entity/Entity.setLocationFromBoundingbox()V").helperName());
        assertEquals("setFov", t.calls.get("net/minecraft/client/Options.$set$fov(D)V").helperName());
        assertEquals("withUnderlined", t.calls.get("net/minecraft/network/chat/Style.setUnderlined(Ljava/lang/Boolean;)Lnet/minecraft/network/chat/Style;").helperName());
        assertEquals("=args", t.calls.get("net/minecraft/world/entity/ai/goal/TemptGoal.<init>(Lnet/minecraft/world/entity/PathfinderMob;DZLnet/minecraft/world/item/crafting/Ingredient;)V").helper());
        assertEquals("net/minecraft/server/packs/resources/ReloadableResourceManager", t.classes.get("net/minecraft/server/packs/resources/SimpleReloadableResourceManager"));
        assertEquals("org/kylebeep/legacyconnector/v1_16_5/client/NarratorChatListener1165", t.classes.get("net/minecraft/client/gui/chat/NarratorChatListener"));
        String ticks = "org/kylebeep/legacyconnector/v1_17_1/migrate/ServerTickList1171";
        assertEquals(ticks, t.classes.get("net/minecraft/world/level/ServerTickList"));
        assertEquals("serverBlockTicks", t.calls.get("net/minecraft/server/level/ServerLevel.getBlockTicks()L" + ticks + ";").helperName());
        assertEquals("net/minecraft/world/level/dimension/BuiltinDimensionTypes.OVERWORLD",
                t.fields.get("net/minecraft/world/level/dimension/DimensionType.OVERWORLD_LOCATION:Lnet/minecraft/resources/ResourceKey;").newName());
        assertEquals("NO_CREATIVE_OR_SPECTATOR", t.fields.get("net/minecraft/world/entity/EntitySelector.ATTACK_ALLOWED:Ljava/util/function/Predicate;").newName());
    }

    @Test
    void blockAndItemMembersCompose() {
        Mc1201Tables t = Mc1201Tables.forSource("1.16.5");
        String state = "net/minecraft/world/level/block/state/BlockState";
        String blocks = "org/kylebeep/legacyconnector/v1_16_5/migrate/Blocks1165";
        assertEquals(blocks, t.calls.get(state + ".getExpDrop(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;II)I").helper());
        assertEquals("canBeReplacedByLeaves", t.calls.get(state + ".canBeReplacedByLeaves(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z").helperName());
        assertEquals("onCaughtFire", t.calls.get(state + ".catchFire(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;"
                + "Lnet/minecraft/world/entity/LivingEntity;)V").helperName());
        String block = "net/minecraft/world/level/block/Block";
        String expDrop = block + ".getExpDrop(L" + state + ";Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;II)I";
        assertEquals("expDrop", t.calls.get(expDrop).helperName());
        assertEquals("expDropDefault", t.calls.get(expDrop + "@special").helperName());
        assertEquals("=args", t.calls.get(block + ".spawnAfterBreak(L" + state + ";Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/world/item/ItemStack;)V@special").helper());
        assertEquals("org/kylebeep/legacyconnector/v1_16_5/migrate/Items1165",
                t.calls.get("net/minecraft/world/item/ItemStack.isShield(Lnet/minecraft/world/entity/LivingEntity;)Z").helper());
        assertEquals("level", t.calls.get("net/minecraft/world/level/BaseSpawner.getLevel()Lnet/minecraft/world/level/Level;").helperName());
        assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals(block) && b.oldName().equals("catchFire") && b.newName().equals("onCaughtFire")));
        assertEquals("org/kylebeep/legacyconnector/v1_16_5/migrate/Items1165.random",
                t.fields.get("net/minecraft/world/item/Item.random:Ljava/util/Random;").post());
    }

    @Test
    void otherMinecraftMembersCompose() {
        Mc1201Tables t = Mc1201Tables.forSource("1.16.5");
        String menu = "net/minecraft/world/inventory/AbstractContainerMenu";
        assertEquals("=args", t.calls.get(menu + ".setItem(ILnet/minecraft/world/item/ItemStack;)V").helper());
        assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals(menu) && b.oldName().equals("setItem") && b.newDesc().equals("(IILnet/minecraft/world/item/ItemStack;)V")
                && b.args().equals(List.of("org/kylebeep/legacyconnector/v1_16_5/migrate/Menus1165.slotWithState@this+0+1", "2"))));
        String bucket = "net/minecraft/world/item/BucketItem";
        assertEquals("=args", t.calls.get(bucket + ".checkExtraContent(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/BlockPos;)V").helper());
        assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals(bucket) && b.oldName().equals("checkExtraContent") && b.args().equals(List.of("1", "2", "3"))));
        assertEquals("org/kylebeep/legacyconnector/v1_16_5/migrate/FishBucketItem1165", t.classes.get("net/minecraft/world/item/FishBucketItem"));
        assertEquals("changedDurability", t.calls.get("net/minecraft/advancements/critereon/ItemDurabilityTrigger$TriggerInstance.changedDurability("
                + "Lnet/minecraft/advancements/critereon/ContextAwarePredicate;Lnet/minecraft/advancements/critereon/ItemPredicate;"
                + "Lnet/minecraft/advancements/critereon/MinMaxBounds$Ints;)Lnet/minecraft/advancements/critereon/ItemDurabilityTrigger$TriggerInstance;").helperName());
        assertEquals("rotLerp", t.calls.get("net/minecraft/util/Mth.rotlerp(FFF)F").helperName());
        assertEquals("predicateOf", t.calls.get("net/minecraft/advancements/critereon/ItemPredicate$Builder.of(Lnet/minecraft/world/level/ItemLike;)"
                + "Lnet/minecraft/advancements/critereon/ItemPredicate$Builder;").helperName());
        assertEquals("=args", t.calls.get("net/minecraft/world/item/BannerPatternItem.<init>(Lnet/minecraft/world/level/block/entity/BannerPattern;"
                + "Lnet/minecraft/world/item/Item$Properties;)V").helper());
        assertEquals("org/kylebeep/legacyconnector/v1_16_5/world/WorldgenData1165.processorList", t.fields.get("net/minecraft/data/worldgen/ProcessorLists.ZOMBIE_PLAINS:"
                + "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureProcessorList;").post());
        Mc1201Tables a2 = Mc1201Tables.forSource("1.17.1");
        assertEquals("tagValue", a2.calls.get("net/minecraft/world/item/crafting/Ingredient$TagValue.<init>("
                + "Lorg/kylebeep/legacyconnector/v1_17_1/migrate/Tag1171;)V").helperName());
    }

    @Test
    void roundFourWideRowsCompose() {
        Mc1201Tables t = Mc1201Tables.forSource("1.16.5");
        String hooks = "org/kylebeep/legacyconnector/v1_16_5/migrate/Hooks1165";
        // overrides NeoForge never calls are marked for the layer; their super calls get Forge 36's default
        assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals("net/minecraft/world/item/Item") && b.oldName().equals("isShield")
                && ("mark:" + hooks + "$Shield").equals(b.ret())));
        assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals("net/minecraft/world/effect/MobEffect") && b.oldName().equals("shouldRenderInvText")
                && ("mark:" + hooks + "$EffectText").equals(b.ret())));
        assertTrue(t.bridges.stream().anyMatch(b -> b.oldName().equals("onUsingTick") && ("mark:" + "org/kylebeep/legacyconnector/v1_19_2/migrate/UsingTick1192").equals(b.ret())));
        assertEquals("isShieldDefault", t.calls.get("net/minecraft/world/item/Item.isShield(Lnet/minecraft/world/item/ItemStack;"
                + "Lnet/minecraft/world/entity/LivingEntity;)Z@special").helperName());
        // removed or retyped members, which mods' mixin accessors also reach through these rows
        String spawner = "net/minecraft/world/level/BaseSpawner";
        assertEquals("isNearPlayer", t.calls.get(spawner + ".isNearPlayer()Z").helperName());
        assertEquals("setSpawnPotentials", t.calls.get(spawner + ".$set$spawnPotentials(Ljava/util/List;)V").helperName());
        assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals(spawner) && b.oldName().equals("broadcastEvent") && b.args().equals(List.of("2"))));
        // a mod's own spawner subclass implemented getLevel()/getPos() in 1.16: the class is marked, and the call helpers ask it before NeoForge's owner
        for (String own : List.of("getLevel", "getPos"))
            assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals(spawner) && b.oldName().equals(own)
                    && ("mark:org/kylebeep/legacyconnector/v1_16_5/migrate/Spawner1165$Own" + own.substring(3)).equals(b.ret())), own);
        assertEquals("setMobLootTable", t.calls.get("net/minecraft/world/entity/Mob.$set$lootTable(Lnet/minecraft/resources/ResourceLocation;)V").helperName());
        assertEquals("setFlyingSpeed", t.calls.get("net/minecraft/world/entity/LivingEntity.$set$flyingSpeed(F)V").helperName());
        // killed (void) is killedEntity (boolean): the call drops the answer, an override answers true
        var killed = t.calls.get("net/minecraft/world/entity/Entity.killed(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V");
        assertEquals("=ret", killed.helper());
        assertEquals("killedEntity", killed.helperName());
        assertTrue(t.bridges.stream().anyMatch(b -> b.oldName().equals("killed") && "const:true".equals(b.ret())));
        // banner patterns made in code and the hero gift map become data of the generated pack
        String banner = "net/minecraft/world/level/block/entity/BannerPattern";
        assertEquals("byHash", t.calls.get(banner + ".byHash(Ljava/lang/String;)L" + banner + ";").helperName());
        assertEquals("org/kylebeep/legacyconnector/v1_16_5/migrate/BannerData1165", t.calls.get(banner + ".getHashname()Ljava/lang/String;").helper());
        assertEquals("org/kylebeep/legacyconnector/v1_16_5/migrate/DataMaps1165.gifts",
                t.fields.get("net/minecraft/world/entity/ai/behavior/GiveGiftToHero.gifts:Ljava/util/Map;").post());
        // a custom stat made after 1.21.1 froze the stat registry: every Forge source version reaches the one helper that registers late
        String stat = "net/minecraft/stats/Stats.makeCustomStat(Ljava/lang/String;Lnet/minecraft/stats/StatFormatter;)Lnet/minecraft/resources/ResourceLocation;";
        for (String source : List.of("1.16.5", "1.18.2", "1.19.2", "1.20.1")) assertEquals("Tail.makeCustomStat", ForgeApiRewrites1201.table(source).get(stat), source);
        Mc1201Tables a2 = Mc1201Tables.forSource("1.17.1");
        assertEquals("itemWrappers", a2.calls.get("net/minecraft/tags/ItemTags.getWrappers()Ljava/util/List;").helperName());
    }

    @Test
    void tablesParse() throws IOException {
        assertTrue(rows("mc-calls.tsv").stream().allMatch(r -> r.length >= 5), "mc-calls.tsv rows need five columns");
        assertTrue(rows("mc-bridges.tsv").stream().allMatch(r -> r.length == 8), "mc-bridges.tsv rows need eight columns");
        assertTrue(rows("forge-call-rewrites.tsv").stream().allMatch(r -> r.length == 2), "forge-call-rewrites.tsv rows need two columns");
        assertTrue(rows("forge-members.tsv").stream().allMatch(r -> r.length == 4), "forge-members.tsv rows need four columns");
        // a hand row wins over the generated row for the same class
        assertEquals(1, rows("mc-classes.tsv").stream()
                .filter(r -> r[0].equals("net/minecraft/world/level/block/entity/TickableBlockEntity") && r.length > 2 && r[2].equals("hand")).count());
    }

    @Test
    void helperRowsPointAtHelperMethods() throws IOException {
        if (!Files.isDirectory(CLASSES)) return;
        List<String> bad = new ArrayList<>();
        for (String[] r : rows("mc-calls.tsv")) {
            if (r[3].startsWith("=") || r[1].equals("<init>")) continue;
            String desc = r[2].replace("@special", "").replace("@default", "").replace("@virtual", "");
            String method = r[4];
            Set<String> declared = staticsOf(r[3]);
            if (declared.isEmpty()) {
                bad.add(r[0] + "." + r[1] + desc + ": no helper class " + r[3]);
                continue;
            }
            if (r.length > 5 && r[5].startsWith("(")) {
                if (!declared.contains(method + r[5])) bad.add(r[0] + "." + r[1] + desc + " -> " + r[3] + "." + method + r[5]);
                continue;
            }
            if (!declared.contains(method + "(L" + r[0] + ";" + desc.substring(1)) && !declared.contains(method + desc)) {
                bad.add(r[0] + "." + r[1] + desc + " -> " + r[3] + "." + method);
            }
        }
        for (String[] r : rows("forge-call-rewrites.tsv")) {
            int dot = r[0].indexOf('.');
            int paren = r[0].indexOf('(');
            String owner = r[0].substring(0, dot);
            String desc = r[0].substring(paren);
            String helper = r[1].substring(0, r[1].lastIndexOf('.'));
            String method = r[1].substring(r[1].lastIndexOf('.') + 1);
            Set<String> declared = staticsOf(helper);
            if (!declared.contains(method + "(L" + owner + ";" + desc.substring(1)) && !declared.contains(method + desc)) {
                bad.add(r[0] + " -> " + r[1]);
            }
        }
        assertTrue(bad.isEmpty(), "stage A1 helper rows without a helper method of the descriptor the rewrite calls:\n" + String.join("\n", bad));
    }

    /**
     * A mod's own block renderer dispatcher (a rendering library's) overrides 1.16's renderModel, which 1.21.1's section compiler never calls: the bridge from
     * renderBatched hands it the 1.16 random (the layer is Render1165's); its super call is marked and reaches Minecraft's renderBatched.
     */
    @Test
    void aModsBlockRendererDispatcherOverrideIsBridged() throws IOException {
        Mc1201Tables t = Mc1201Tables.forSource("1.16.5");
        String dispatcher = "net/minecraft/client/renderer/block/BlockRenderDispatcher";
        assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals(dispatcher) && b.oldName().equals("renderModel") && b.newName().equals("renderBatched")
                && b.newDesc().endsWith("Lnet/minecraft/client/renderer/RenderType;)V")
                && b.args().equals(List.of("0", "1", "2", "3", "4", "5", "org/kylebeep/legacyconnector/v1_18_2/migrate/Random1182.random@6", "7"))));
        // a super.renderModel needs no row of its own: SuperCalls marks it, and the bridge passes it on to Minecraft's renderBatched
        assertTrue(rows("mc-calls.tsv").stream().noneMatch(r -> r[0].equals(dispatcher) && r[1].equals("renderModel") && r[2].endsWith("@special")));
    }
}
