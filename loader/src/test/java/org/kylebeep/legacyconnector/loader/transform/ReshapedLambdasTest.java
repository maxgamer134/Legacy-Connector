package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Lambdas and method references for game interfaces whose method another version reshaped: the class bridges do not reach them, the lib-lambdas.tsv rows do. */
class ReshapedLambdasTest {
    private static final String SOURCE = "org/kylebeep/legacyconnector/v1_19_2/migrate/RepositorySource1192";
    private static final String CONSTRUCTOR = "org/kylebeep/legacyconnector/v1_19_2/migrate/PackConstructor1192";
    private static final String PACK = "net/minecraft/server/packs/repository/Pack";
    private static final String OLD_PACK = "(Ljava/lang/String;ZLjava/util/function/Supplier;Lnet/minecraft/server/packs/PackResources;"
            + "Lnet/minecraft/server/packs/metadata/pack/PackMetadataSection;L" + PACK + "$Position;";

    private final ClassNode node = new ClassNode();
    private final MethodNode site = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "make", "()V", null, null);

    private ClassNode peer;

    private InvokeDynamicInsnNode apply(LegacyVersion version, String type, String name, String desc, Handle body) {
        node.version = Opcodes.V1_8;
        node.name = "dev/example/Mod";
        node.superName = "java/lang/Object";
        node.access = Opcodes.ACC_PUBLIC;
        node.interfaces = new ArrayList<>();
        Handle factory = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        var lambda = new InvokeDynamicInsnNode(name, "()L" + type + ";", factory, Type.getMethodType(desc),
                body != null ? body : new Handle(Opcodes.H_INVOKESTATIC, node.name, "body", desc, false), Type.getMethodType(desc));
        site.instructions.add(lambda);
        site.instructions.add(new InsnNode(Opcodes.POP));
        site.instructions.add(new InsnNode(Opcodes.RETURN));
        site.maxStack = 1;
        node.methods.add(site);
        var h = new Mc1201Hierarchy().add(node);
        if (peer != null) h.add(peer);
        Mc1201Migration.apply(node, h, Mc1201Tables.loadChain(ForwardStage.chainFrom(version.id())));
        return lambda;
    }

    private MethodNode adapter(InvokeDynamicInsnNode lambda) {
        Handle to = (Handle) lambda.bsmArgs[1];
        return node.methods.stream().filter(m -> m.name.equals(to.getName()) && m.desc.equals(to.getDesc())).findFirst().orElseThrow();
    }

    private static boolean calls(MethodNode m, String owner, String name) {
        for (var in : m.instructions) if (in instanceof MethodInsnNode c && c.owner.equals(owner) && c.name.equals(name)) return true;
        return false;
    }

    /** A 1.13 block colour is asked with a level reader; the chunk hands a view that is none. */
    @Test
    void aBlockColourIsAskedWithAReader() {
        String state = "(Lnet/minecraft/world/level/block/state/BlockState;", rest = "Lnet/minecraft/core/BlockPos;I)I";
        var lambda = apply(LegacyVersion.V1_13_2, "net/minecraft/client/color/block/BlockColor", "getColor", state + "Lnet/minecraft/world/level/LevelReader;" + rest, null);
        assertEquals(Type.getMethodType(state + "Lnet/minecraft/world/level/BlockAndTintGetter;" + rest), lambda.bsmArgs[0]);
        assertTrue(calls(adapter(lambda), "org/kylebeep/legacyconnector/v1_13_2/migrate/ClientWorld1132", "reader"));
    }

    @Test
    void aPackFinderIsHandedItsMap() {
        for (LegacyVersion version : new LegacyVersion[] {LegacyVersion.V1_14_4, LegacyVersion.V1_15_2}) {
            var test = new ReshapedLambdasTest();
            var lambda = test.apply(version, SOURCE, "loadPacks", "(Ljava/util/Map;L" + CONSTRUCTOR + ";)V", null);
            assertEquals(Type.getMethodType("(Ljava/util/function/Consumer;L" + CONSTRUCTOR + ";)V"), lambda.bsmArgs[0], version.toString());
            assertTrue(calls(test.adapter(lambda), "org/kylebeep/legacyconnector/v1_15_2/migrate/Packs1152", "map"));
            assertTrue(calls(test.adapter(lambda), "dev/example/Mod", "body"));
        }
    }

    @Test
    void aPackConstructorReferenceGetsTheOpenedPack() {
        String modern = "(Ljava/lang/String;Lnet/minecraft/network/chat/Component;ZLjava/util/function/Supplier;Lnet/minecraft/server/packs/metadata/pack/PackMetadataSection;L"
                + PACK + "$Position;L" + PACK + "Source;Z)L" + PACK + ";";
        for (LegacyVersion version : new LegacyVersion[] {LegacyVersion.V1_15_2, LegacyVersion.V1_16_5}) {
            var test = new ReshapedLambdasTest();
            String args = OLD_PACK + (version == LegacyVersion.V1_16_5 ? "L" + PACK + "Source;" : "") + ")";
            var lambda = test.apply(version, CONSTRUCTOR, "create", args + "L" + PACK + ";", new Handle(Opcodes.H_NEWINVOKESPECIAL, PACK, "<init>", args + "V", false));
            assertEquals(Type.getMethodType(modern), lambda.bsmArgs[0], version.toString());
            MethodNode adapter = test.adapter(lambda);
            assertTrue(calls(adapter, "org/kylebeep/legacyconnector/v1_16_5/migrate/Packs1165", "open"));
            assertTrue(calls(adapter, "org/kylebeep/legacyconnector/v1_1" + (version == LegacyVersion.V1_16_5 ? "6_5/migrate/Packs1165" : "5_2/migrate/Packs1152"), "newPack"));
        }
    }

    @Test
    void aResourceProviderKeepsItsAnswer() {
        String provider = "net/minecraft/server/packs/resources/ResourceProvider";
        for (LegacyVersion version : new LegacyVersion[] {LegacyVersion.V1_17_1, LegacyVersion.V1_18_2}) {
            var test = new ReshapedLambdasTest();
            var lambda = test.apply(version, provider, "getResource", "(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/server/packs/resources/Resource;", null);
            String old = "org/kylebeep/legacyconnector/v1_18_2/migrate/Resources1182$Provider1182";
            assertEquals("()L" + old + ";", lambda.desc, version.toString());
            var wrap = (MethodInsnNode) lambda.getNext();
            assertEquals("org/kylebeep/legacyconnector/v1_18_2/migrate/Resources1182.provider(L" + old + ";)L" + provider + ";", wrap.owner + "." + wrap.name + wrap.desc);
        }
    }

    @Test
    void aDrawableAndASoundListenerFollowTheirInterface() {
        var drawable = apply(LegacyVersion.V1_19_2, "net/minecraft/client/gui/components/Renderable", "render", "(Lcom/mojang/blaze3d/vertex/PoseStack;IIF)V", null);
        assertEquals(Type.getMethodType("(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"), drawable.bsmArgs[0]);
        assertTrue(calls(adapter(drawable), "org/kylebeep/legacyconnector/v1_19_2/migrate/Gui1192", "pose"));
        for (LegacyVersion version : new LegacyVersion[] {LegacyVersion.V1_19_2, LegacyVersion.V1_20_1}) {
            String heard = "(Lnet/minecraft/client/resources/sounds/SoundInstance;Lnet/minecraft/client/sounds/WeighedSoundEvents;";
            var listener = new ReshapedLambdasTest().apply(version, "net/minecraft/client/sounds/SoundEventListener", "onPlaySound", heard + ")V", null);
            assertEquals(Type.getMethodType(heard + "F)V"), listener.bsmArgs[0], version.toString());
        }
    }

    private static final String STATE = "Lnet/minecraft/world/level/block/state/BlockState;", POS = "Lnet/minecraft/core/BlockPos;";

    @Test
    void aBlockColourABiomeSourceATooltipAndALootEntryFollowTheirInterface() {
        String[][] all = {
                {"1.13.2", "net/minecraft/client/color/block/BlockColor", "getColor", "(" + STATE + "Lnet/minecraft/world/level/LevelReader;" + POS + "I)I",
                        "(" + STATE + "Lnet/minecraft/world/level/BlockAndTintGetter;" + POS + "I)I", "org/kylebeep/legacyconnector/v1_13_2/migrate/ClientWorld1132", "reader"},
                {"1.15.2", BIOMES, "getNoiseBiome", "(III)Lnet/minecraft/world/level/biome/Biome;", "(III)Lnet/minecraft/core/Holder;", BIOMES_1165, "holderOf"},
                {"1.16.5", BIOMES, "getNoiseBiome", "(III)Lnet/minecraft/world/level/biome/Biome;", "(III)Lnet/minecraft/core/Holder;", BIOMES_1165, "holderOf"},
                {"1.17.1", BIOMES, "getNoiseBiome", "(III)Lnet/minecraft/world/level/biome/Biome;", "(III)Lnet/minecraft/core/Holder;", BIOMES_1165, "holderOf"},
                {"1.19.2", "net/minecraft/client/OptionInstance$TooltipSupplier", "apply", "(Ljava/lang/Object;)Ljava/lang/Object;",
                        "(Ljava/lang/Object;)Lnet/minecraft/client/gui/components/Tooltip;", "org/kylebeep/legacyconnector/v1_19_2/client/OptionTooltips1192", "tooltip"},
                {"1.14.4", ENTRY, "build", OLD_ENTRY, NEW_ENTRY, "org/kylebeep/legacyconnector/v1_20_1/migrate/LootCompat", "functionArray"},
                {"1.20.1", ENTRY, "build", OLD_ENTRY, NEW_ENTRY, "org/kylebeep/legacyconnector/v1_20_1/migrate/LootCompat", "functionArray"}};
        for (String[] a : all) {
            var test = new ReshapedLambdasTest();
            var lambda = test.apply(java.util.Arrays.stream(LegacyVersion.values()).filter(v -> v.id().equals(a[0])).findFirst().orElseThrow(), a[1], a[2], a[3], null);
            assertEquals(Type.getMethodType(a[4]), lambda.bsmArgs[0], a[0] + " " + a[1]);
            assertTrue(calls(test.adapter(lambda), a[5], a[6]), a[0] + " " + a[1]);
        }
    }

    private static final String BIOMES = "net/minecraft/world/level/biome/BiomeManager$NoiseBiomeSource", BIOMES_1165 = "org/kylebeep/legacyconnector/v1_16_5/world/Biomes1165";
    private static final String LOOT = "net/minecraft/world/level/storage/loot/", ENTRY = LOOT + "entries/LootPoolSingletonContainer$EntryConstructor";
    private static final String OLD_ENTRY = "(II[L" + LOOT + "predicates/LootItemCondition;[L" + LOOT + "functions/LootItemFunction;)L" + LOOT + "entries/LootPoolSingletonContainer;";
    private static final String NEW_ENTRY = "(IILjava/util/List;Ljava/util/List;)L" + LOOT + "entries/LootPoolSingletonContainer;";

    /** {@code interface SinkBehavior extends CauldronInteraction}: a lambda of the mod's interface implements the game's method. */
    @Test
    void aLambdaOfAModsOwnInterfaceFollowsTheGamesAboveIt() {
        String game = "net/minecraft/core/cauldron/CauldronInteraction", place = "(" + STATE + "Lnet/minecraft/world/level/Level;" + POS
                + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/";
        for (boolean ownMethod : new boolean[] {false, true}) {
            ClassNode own = new ClassNode();
            own.version = Opcodes.V1_8;
            own.name = "dev/example/Sink";
            own.superName = "java/lang/Object";
            own.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
            own.interfaces = new ArrayList<>(java.util.List.of(game));
            if (ownMethod) own.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "interact", place + "InteractionResult;", null, null));
            var test = new ReshapedLambdasTest();
            test.peer = own;
            var lambda = test.apply(LegacyVersion.V1_17_1, own.name, "interact", place + "InteractionResult;", null);
            assertEquals(Type.getMethodType(place + (ownMethod ? "InteractionResult;" : "ItemInteractionResult;")), lambda.bsmArgs[0]);
            assertEquals("()Ldev/example/Sink;", lambda.desc);
        }
    }

    @Test
    void aBlockEntityModifierTypeGivesItsMapCodec() {
        String type = "net/minecraft/world/level/levelgen/structure/templatesystem/rule/blockentity/RuleBlockEntityModifierType";
        var lambda = apply(LegacyVersion.V1_20_1, type, "codec", "()Lcom/mojang/serialization/Codec;", null);
        assertEquals("()Ljava/util/function/Supplier;", lambda.desc);
        assertTrue(calls(site, "org/kylebeep/legacyconnector/v1_20_1/migrate/EntityCompat", "codecTypeLambda"));
    }

    /** The stitcher's callback goes with the sprite info of its version: 1.16's own stand-in, 1.17 to 1.19.2 the one of 1.19.2. */
    @Test
    void theStitchersCallbackTakesTheInfoOfItsVersion() {
        for (LegacyVersion version : new LegacyVersion[] {LegacyVersion.V1_15_2, LegacyVersion.V1_16_5, LegacyVersion.V1_17_1, LegacyVersion.V1_18_2, LegacyVersion.V1_19_2}) {
            var classes = Mc1201Tables.loadChain(ForwardStage.chainFrom(version.id())).classes;
            boolean first = version == LegacyVersion.V1_15_2 || version == LegacyVersion.V1_16_5;
            String sprite = "net/minecraft/client/renderer/texture/";
            assertEquals("org/kylebeep/legacyconnector/" + (first ? "v1_16_5/client/SpriteInfo1165" : "v1_19_2/migrate/LegacySpriteInfo1192"),
                    classes.get(sprite + "TextureAtlasSprite$Info"), version.toString());
            assertEquals("org/kylebeep/legacyconnector/" + (first ? "v1_16_5/client/SpriteLoader1165" : "v1_19_2/migrate/LegacyStitcherLoader1192"),
                    classes.get(sprite + "Stitcher$SpriteLoader"), version.toString());
        }
    }
}
