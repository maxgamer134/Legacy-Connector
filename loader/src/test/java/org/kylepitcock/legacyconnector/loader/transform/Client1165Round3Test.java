package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** 1.16.5 rendering and client, round 3 (stage A1 rows): ModelRenderer fields, the ClientLevel constructor, MapRenderer, models built in code. */
class Client1165Round3Test {
    private static final String MIGRATE = "org/kylepitcock/legacyconnector/v1_16_5/migrate/";
    private static final String PART = "net/minecraft/client/model/geom/ModelPart";

    private static ClassNode modClass(String name) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = name;
        node.superName = "java/lang/Object";
        return node;
    }

    private static List<MethodInsnNode> calls(MethodNode m) {
        return Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i).toList();
    }

    private static void migrate(ClassNode node) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.load(ForwardStage.A1_1165));
    }

    /** A static method {@code (receiver, args...)} that makes one call on the receiver with its arguments. */
    private static MethodNode forward(String receiver, int opcode, String owner, String name, String desc, int returnOpcode) {
        String params = (receiver == null ? "" : "L" + receiver + ";") + desc.substring(1, desc.indexOf(')'));
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "run", "(" + params + ")" + Type.getReturnType(desc).getDescriptor(), null, null);
        int slot = 0;
        if (receiver != null) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, slot++));
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, false));
        m.instructions.add(new InsnNode(returnOpcode));
        m.maxStack = slot;
        m.maxLocals = slot;
        return m;
    }

    @Test
    void partFieldReadsBecomeLiveListViews() {
        ClassNode node = modClass("mod/PartWalker");
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "walk", "(L" + PART + ";)V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, PART, "cubes", "Lit/unimi/dsi/fastutil/objects/ObjectList;"));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, PART, "children", "Lit/unimi/dsi/fastutil/objects/ObjectList;"));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        migrate(node);
        List<MethodInsnNode> c = calls(m);
        // cubes: the part's own list made mutable once (RemovedFields1165, also behind mixin accessors); children: Parts1165's live view
        assertEquals(List.of("partCubes", "children"), c.stream().map(x -> x.name).toList());
        assertEquals("org/kylepitcock/legacyconnector/v1_16_5/client/RemovedFields1165", c.get(0).owner);
        assertEquals(MIGRATE + "Parts1165", c.get(1).owner);
        assertTrue(c.stream().allMatch(x -> x.getOpcode() == Opcodes.INVOKESTATIC), "static helpers");
        assertTrue(Arrays.stream(m.instructions.toArray()).noneMatch(i -> i instanceof FieldInsnNode), "no field read is left");
    }

    @Test
    void legacyClientLevelConstructorGetsTheHolderAndBothDistances() {
        String old = "(Lnet/minecraft/client/multiplayer/ClientPacketListener;Lnet/minecraft/client/multiplayer/ClientLevel$ClientLevelData;"
                + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/level/dimension/DimensionType;ILjava/util/function/Supplier;"
                + "Lnet/minecraft/client/renderer/LevelRenderer;ZJ)V";
        String level = "net/minecraft/client/multiplayer/ClientLevel";
        ClassNode node = modClass("mod/PreviewWorld");
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "make", old.replace(")V", ")L" + level + ";"), null, null);
        m.instructions.add(new TypeInsnNode(Opcodes.NEW, level));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        int slot = 0;
        for (Type t : Type.getArgumentTypes(old)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, level, "<init>", old, false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = slot + 2;
        m.maxLocals = slot;
        node.methods.add(m);
        migrate(node);
        List<MethodInsnNode> c = calls(m);
        MethodInsnNode init = c.stream().filter(x -> x.name.equals("<init>")).findFirst().orElseThrow();
        assertEquals("(Lnet/minecraft/client/multiplayer/ClientPacketListener;Lnet/minecraft/client/multiplayer/ClientLevel$ClientLevelData;"
                + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/Holder;IILjava/util/function/Supplier;Lnet/minecraft/client/renderer/LevelRenderer;ZJ)V",
                init.desc);
        assertTrue(c.stream().anyMatch(x -> x.owner.equals(MIGRATE + "ClientWorld1165") && x.name.equals("dimensionHolder")), "the type becomes a holder");
    }

    @Test
    void mapRendererCallsOfTheDataAloneFindTheMapId() {
        String renderer = "net/minecraft/client/gui/MapRenderer";
        String desc = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
                + "Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;ZI)V";
        ClassNode node = modClass("mod/FrameRenderer");
        MethodNode m = forward(renderer, Opcodes.INVOKEVIRTUAL, renderer, "render", desc, Opcodes.RETURN);
        node.methods.add(m);
        migrate(node);
        MethodInsnNode call = calls(m).get(0);
        assertEquals(MIGRATE + "ClientWorld1165", call.owner);
        assertEquals("render", call.name);
        assertEquals("(L" + renderer + ";" + desc.substring(1), call.desc);
    }

    @Test
    void vanillaModelsBuiltInCodeTakeTheVanillaLayerRoot() {
        ClassNode node = modClass("mod/WingsLayer");
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "wings", "()Lnet/minecraft/client/model/ElytraModel;", null, null);
        m.instructions.add(new TypeInsnNode(Opcodes.NEW, "net/minecraft/client/model/ElytraModel"));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "net/minecraft/client/model/ElytraModel", "<init>", "()V", false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 2;
        node.methods.add(m);
        migrate(node);
        List<MethodInsnNode> c = calls(m);
        assertEquals(List.of("elytraRoot", "<init>"), c.stream().map(x -> x.name).toList());
        assertEquals("(L" + PART + ";)V", c.get(1).desc);
    }

    @Test
    void skullsSoundsAndChatIdsReachTheirHelpers() {
        ClassNode node = modClass("mod/Mixed");
        MethodNode skull = new MethodNode(Opcodes.ACC_STATIC, "skull", "(IIII)Lnet/minecraft/client/model/SkullModel;", null, null);
        skull.instructions.add(new TypeInsnNode(Opcodes.NEW, "net/minecraft/client/model/SkullModel"));
        skull.instructions.add(new InsnNode(Opcodes.DUP));
        for (int i = 0; i < 4; i++) skull.instructions.add(new VarInsnNode(Opcodes.ILOAD, i));
        skull.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "net/minecraft/client/model/SkullModel", "<init>", "(IIII)V", false));
        skull.instructions.add(new InsnNode(Opcodes.ARETURN));
        skull.maxStack = 6;
        skull.maxLocals = 4;
        node.methods.add(skull);
        String sound = "net/minecraft/client/resources/sounds/EntityBoundSoundInstance";
        String old = "(Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFLnet/minecraft/world/entity/Entity;)V";
        MethodNode bound = new MethodNode(Opcodes.ACC_STATIC, "bound", old.replace(")V", ")L" + sound + ";"), null, null);
        bound.instructions.add(new TypeInsnNode(Opcodes.NEW, sound));
        bound.instructions.add(new InsnNode(Opcodes.DUP));
        int slot = 0;
        for (Type t : Type.getArgumentTypes(old)) {
            bound.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        bound.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, sound, "<init>", old, false));
        bound.instructions.add(new InsnNode(Opcodes.ARETURN));
        bound.maxStack = slot + 2;
        bound.maxLocals = slot;
        node.methods.add(bound);
        String chat = "net/minecraft/client/gui/components/ChatComponent";
        MethodNode remove = forward(chat, Opcodes.INVOKEVIRTUAL, chat, "removeById", "(I)V", Opcodes.RETURN);
        remove.name = "remove";
        node.methods.add(remove);
        migrate(node);
        assertEquals(List.of("skullRoot", "<init>"), calls(skull).stream().map(x -> x.name).toList());
        assertEquals("(IIII)Lnet/minecraft/client/model/geom/ModelPart;", calls(skull).get(0).desc);
        MethodInsnNode init = calls(bound).stream().filter(x -> x.name.equals("<init>")).findFirst().orElseThrow();
        assertEquals("(Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFLnet/minecraft/world/entity/Entity;J)V", init.desc);
        assertTrue(calls(bound).stream().anyMatch(x -> x.name.equals("soundSeed")), "the seed comes from the helper");
        assertEquals(MIGRATE + "Chat1165", calls(remove).get(0).owner);
    }

    @Test
    void itemPropertyCallsGetASeedAndKnownStateIsABlockChange() {
        String fn = "net/minecraft/client/renderer/item/ItemPropertyFunction";
        String desc = "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/world/entity/LivingEntity;)F";
        ClassNode node = modClass("mod/Props");
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "run", "(L" + fn + ";" + desc.substring(1), null, null);
        for (int i = 0; i < 4; i++) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, fn, "call", desc, true));
        m.instructions.add(new InsnNode(Opcodes.FRETURN));
        m.maxStack = 4;
        m.maxLocals = 4;
        node.methods.add(m);
        String level = "net/minecraft/client/multiplayer/ClientLevel";
        MethodNode known = forward(level, Opcodes.INVOKEVIRTUAL, level, "setKnownState",
                "(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V", Opcodes.RETURN);
        known.name = "known";
        node.methods.add(known);
        migrate(node);
        MethodInsnNode call = calls(m).stream().filter(x -> x.name.equals("call")).findFirst().orElseThrow();
        assertEquals(desc.replace(";)F", ";I)F"), call.desc);
        assertTrue(call.itf && call.getOpcode() == Opcodes.INVOKEINTERFACE, "still the interface call");
        assertTrue(calls(m).stream().anyMatch(x -> x.name.equals("noSeed")), "the seed comes from the helper");
        assertEquals(MIGRATE + "ClientWorld1165", calls(known).get(0).owner);
    }

    @Test
    void inventoryClickKeepsItsResultAndRenamedForgeMembersResolve() {
        String gameMode = "net/minecraft/client/multiplayer/MultiPlayerGameMode";
        String desc = "(IIILnet/minecraft/world/inventory/ClickType;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/item/ItemStack;";
        ClassNode node = modClass("mod/SlotClicker");
        MethodNode click = forward(gameMode, Opcodes.INVOKEVIRTUAL, gameMode, "handleInventoryMouseClick", desc, Opcodes.ARETURN);
        node.methods.add(click);
        String key = "net/minecraft/client/KeyMapping";
        MethodNode modifier = forward(key, Opcodes.INVOKEVIRTUAL, key, "getKeyModifierDefault", "()Lnet/neoforged/neoforge/client/settings/KeyModifier;",
                Opcodes.ARETURN);
        modifier.name = "modifier";
        node.methods.add(modifier);
        migrate(node);
        MethodInsnNode c = calls(click).get(0);
        assertEquals(MIGRATE + "ClientCalls1165", c.owner);
        assertEquals("(L" + gameMode + ";" + desc.substring(1), c.desc);
        assertEquals("getDefaultKeyModifier", calls(modifier).get(0).name);
    }
}
