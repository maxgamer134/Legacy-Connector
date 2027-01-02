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

    private InvokeDynamicInsnNode apply(LegacyVersion version, String type, String name, String desc, Handle body) {
        return apply(version.id(), type, name, desc, body);
    }

    private InvokeDynamicInsnNode apply(String chain, String type, String name, String desc, Handle body) {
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
        Mc1201Migration.apply(node, h, Mc1201Tables.loadChain(ForwardStage.chainFrom(chain)));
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

    /** The sprite supplier got a parameter and another method name; the recipe placer gets the item where it took an iterator. */
    @Test
    void aSpriteSupplierAndARecipePlacerWrittenAsLambdas() {
        var sprite = apply(LegacyVersion.V1_20_1, "net/minecraft/client/renderer/texture/atlas/SpriteSource$SpriteSupplier", "get", "()Ljava/lang/Object;", null);
        assertEquals("apply", sprite.name);
        assertEquals("(Ljava/lang/Object;)Ljava/lang/Object;", ((Type) sprite.bsmArgs[0]).getDescriptor());
        var placer = apply(LegacyVersion.V1_20_1, "net/minecraft/recipebook/PlaceRecipe", "addItemToSlot", "(Ljava/util/Iterator;IIII)V", null);
        assertEquals("(Ljava/lang/Object;IIII)V", ((Type) placer.bsmArgs[0]).getDescriptor());
        assertTrue(calls(adapter(placer), "org/kylebeep/legacyconnector/v1_20_1/migrate/OverrideBridges1201", "iteratorOf"));
    }

    /** Fabric's data pack reload events of 1.16 handed the reloaded server data, where the resource manager is handed now. */
    @Test
    void theReloadEventOfFabric1165IsHandedTheServerData() {
        String data = "org/kylebeep/legacyconnector/v1_16_5/migrate/ServerResources1165";
        var reload = apply("fabric-1.16.5", "net/fabricmc/fabric/api/event/lifecycle/v1/ServerLifecycleEvents$EndDataPackReload", "endDataPackReload",
                "(Lnet/minecraft/server/MinecraftServer;L" + data + ";Z)V", null);
        assertEquals("(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/server/packs/resources/CloseableResourceManager;Z)V",
                ((Type) reload.bsmArgs[0]).getDescriptor());
        assertTrue(calls(adapter(reload), data, "ofManager"));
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

    /** A reference to a method that takes Objects ({@code factory::apply}) was handed the int boxed by the metafactory; the adapter boxes it too. */
    @Test
    void anIntForAGenericParameterIsBoxed() {
        node.version = Opcodes.V17;
        node.name = "dev/example/Mod";
        node.superName = "java/lang/Object";
        node.interfaces = new ArrayList<>();
        String factory = "net/fabricmc/fabric/api/screenhandler/v1/ExtendedScreenHandlerType$ExtendedFactory", function = "org/apache/commons/lang3/function/TriFunction";
        String old = "(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/network/FriendlyByteBuf;)Lnet/minecraft/world/inventory/AbstractContainerMenu;";
        var lambda = new InvokeDynamicInsnNode("create", "(L" + function + ";)L" + factory + ";",
                new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                                + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                Type.getMethodType(old), new Handle(Opcodes.H_INVOKEINTERFACE, function, "apply",
                        "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true), Type.getMethodType(old));
        site.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        site.instructions.add(lambda);
        site.instructions.add(new InsnNode(Opcodes.POP));
        site.instructions.add(new InsnNode(Opcodes.RETURN));
        site.maxStack = 1;
        node.methods.add(site);
        Mc1201Migration.apply(node, new Mc1201Hierarchy().add(node), Mc1201Tables.loadChain(ForwardStage.chainFrom("fabric-1.20.1")));
        MethodNode adapter = adapter(lambda);
        assertTrue(calls(adapter, "java/lang/Integer", "valueOf"));
        // and the Object it answers is cast to what the interface returns, or the class does not verify
        var cast = (org.objectweb.asm.tree.TypeInsnNode) adapter.instructions.getLast().getPrevious();
        assertEquals("net/minecraft/world/inventory/AbstractContainerMenu", cast.desc);
    }
}
