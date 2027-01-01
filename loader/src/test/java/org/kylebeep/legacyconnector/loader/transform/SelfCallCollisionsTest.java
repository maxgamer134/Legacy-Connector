package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A mod's own method named like the game method it calls by SRG id (a 1.16 packet subclass's write calling func_148840_b). */
class SelfCallCollisionsTest {
    private static final String GAME_PACKET = "net/minecraft/network/play/server/SSpawnParticlePacket";
    private static final String BUF = "Lnet/minecraft/network/PacketBuffer;";
    private static final String WRITE = "(" + BUF + ")V";
    private static final Function<String, String> SRG = n -> n.equals("func_148840_b") ? "write" : n.equals("func_148837_a") ? "read" : null;

    @Test
    void ownMethodRenamedWithOverridersAndReferencesSrgCallKept() {
        Map<String, byte[]> classes = new HashMap<>();
        // the packet: write(buf) { this.func_148840_b(buf); }, as bagofyurting's OptionalSpawnParticlePacket
        ClassNode packet = cls("mod/Packet", GAME_PACKET);
        packet.methods.add(method("write", WRITE, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Packet", "func_148840_b", WRITE, false), new InsnNode(Opcodes.RETURN)));
        classes.put(packet.name, bytes(packet));
        // a subclass in the jar that overrides the mod's write
        ClassNode sub = cls("mod/SubPacket", "mod/Packet");
        sub.methods.add(method("write", WRITE, new InsnNode(Opcodes.RETURN)));
        classes.put(sub.name, bytes(sub));
        // a caller: p.write(buf) and a method reference Packet::write (the channel's encoder)
        ClassNode caller = cls("mod/Network", "java/lang/Object");
        Handle ref = new Handle(Opcodes.H_INVOKEVIRTUAL, "mod/Packet", "write", WRITE, false);
        Handle meta = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        caller.methods.add(method("send", "(Lmod/SubPacket;" + BUF + ")Ljava/util/function/BiConsumer;",
                new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/SubPacket", "write", WRITE, false),
                new InvokeDynamicInsnNode("accept", "()Ljava/util/function/BiConsumer;", meta,
                        org.objectweb.asm.Type.getType("(Ljava/lang/Object;Ljava/lang/Object;)V"), ref, org.objectweb.asm.Type.getType("(Lmod/Packet;" + BUF + ")V")),
                new InsnNode(Opcodes.ARETURN)));
        classes.put(caller.name, bytes(caller));
        byte[] untouched = bytes(cls("mod/Other", "java/lang/Object"));
        classes.put("mod/Other", untouched);

        SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, SRG, Forge1201Transformer::srgSideType);

        assertEquals(java.util.Set.of("mod/Packet.write" + WRITE, "mod/SubPacket.write" + WRITE), r.renamed());
        ClassNode p = node(classes.get("mod/Packet"));
        assertEquals(List.of("write$mod"), p.methods.stream().map(m -> m.name).toList());
        MethodInsnNode call = calls(p).get(0);
        assertEquals("func_148840_b", call.name, "the SRG call still names the game method");
        assertEquals(List.of("write$mod"), node(classes.get("mod/SubPacket")).methods.stream().map(m -> m.name).toList());
        ClassNode c = node(classes.get("mod/Network"));
        assertEquals("write$mod", calls(c).get(0).name);
        InvokeDynamicInsnNode indy = (InvokeDynamicInsnNode) java.util.Arrays.stream(c.methods.get(0).instructions.toArray())
                .filter(i -> i instanceof InvokeDynamicInsnNode).findFirst().orElseThrow();
        assertEquals("write$mod", ((Handle) indy.bsmArgs[1]).getName(), "the method reference follows");
        assertArrayEquals(untouched, classes.get("mod/Other"));
    }

    @Test
    void anotherJarOfTheSetFollowsTheRenameAndReflectionIsReported() {
        // jar A: the packet, as in the first test; its pass publishes the rename on the class's ClassInfo (what the peer scan does)
        Map<String, byte[]> a = new HashMap<>();
        ClassNode packet = cls("base/Packet", GAME_PACKET);
        packet.methods.add(method("write", WRITE, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "base/Packet", "func_148840_b", WRITE, false), new InsnNode(Opcodes.RETURN)));
        a.put(packet.name, bytes(packet));
        SelfCallCollisions.Result ra = SelfCallCollisions.apply(a, SRG, Forge1201Transformer::srgSideType);
        var info = new org.kylebeep.legacyconnector.loader.shim.ClassInfo("base/Packet", GAME_PACKET, List.of(), Opcodes.ACC_PUBLIC);
        info.selfCallRenamed.addAll(ra.renamedIn("base/Packet"));
        assertEquals(java.util.Set.of("write" + WRITE), info.selfCallRenamed);

        // jar B: an add-on's subclass that overrides write, a caller of base.write, and a reflective lookup by the name "write"
        Map<String, byte[]> b = new HashMap<>();
        ClassNode addon = cls("addon/MyPacket", "base/Packet");
        addon.methods.add(method("write", WRITE, new InsnNode(Opcodes.RETURN)));
        addon.methods.add(method("send", WRITE, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "base/Packet", "write", WRITE, false),
                new org.objectweb.asm.tree.LdcInsnNode("write"), new InsnNode(Opcodes.POP), new InsnNode(Opcodes.RETURN)));
        b.put(addon.name, bytes(addon));
        java.util.List<String> asked = new java.util.ArrayList<>();
        SelfCallCollisions.Result rb = SelfCallCollisions.apply(b, SRG, Forge1201Transformer::srgSideType, name -> {
            asked.add(name);
            return name.equals("base/Packet") ? info : null;
        });

        ClassNode out = node(b.get("addon/MyPacket"));
        assertTrue(out.methods.stream().anyMatch(m -> m.name.equals("write$mod")), "the override follows");
        assertEquals("write$mod", calls(out).get(0).name, "the call follows");
        assertEquals(java.util.Set.of("addon/MyPacket.write" + WRITE), rb.renamed());
        assertEquals(java.util.Set.of("addon/MyPacket: write"), rb.reflected());
        assertFalse(asked.contains(GAME_PACKET), "the game's classes are never asked of the set");
    }

    private static final String EDIT_BOX = "net/minecraft/client/gui/components/EditBox";
    private static final Function<String, String> BOX = Map.of("m_94192_", "moveCursorTo", "m_94196_", "setCursorPosition", "m_179281_", "get")::get;

    /** What a game had that declared the two cursor methods on EditBox and a get() on LazyLoadedValue, each under an id. */
    private static OldGameMethods boxGame() {
        return new OldGameMethods(org.kylebeep.legacyconnector.loader.mapping.SrgMethodOwnersTest.of(BOX, "tsrg2 left right", "a " + EDIT_BOX, "\ta (I)V m_94192_",
                "\tb (I)V m_94196_", "b net/minecraft/util/LazyLoadedValue", "\ta ()Ljava/lang/Object; m_179281_"), n -> n);
    }

    private static SelfCallCollisions.Result separate(Map<String, byte[]> classes) {
        return SelfCallCollisions.apply(classes, BOX, Forge1201Transformer::srgSideType, null, boxGame());
    }

    /** A text field whose setCursorPosition(int) calls the game's moveCursorTo, which calls the game's setCursorPosition (MaFgLib's GuiTextFieldGeneric). */
    private static ClassNode field(String superName) {
        ClassNode field = cls("mod/Field", superName);
        field.methods.add(method("setCursorPosition", "(I)V", new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ILOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Field", "m_94192_", "(I)V", false), new InsnNode(Opcodes.RETURN)));
        return field;
    }

    @Test
    void aMethodOnlyTheGameCallsUnderThatNameIsSeparatedToo() {
        Map<String, byte[]> classes = new HashMap<>();
        // the game class is above through a class of the mod
        classes.put("mod/Base", bytes(cls("mod/Base", EDIT_BOX)));
        ClassNode field = field("mod/Base");
        field.methods.add(method("value", "()Ljava/lang/Object;", new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/util/LazyLoadedValue", "m_179281_", "()Ljava/lang/Object;", false), new InsnNode(Opcodes.ARETURN)));
        classes.put("mod/Field", bytes(field));
        assertTrue(SelfCallCollisions.apply(new HashMap<>(classes), BOX, Forge1201Transformer::srgSideType).isEmpty(), "the class never calls m_94196_ itself");

        SelfCallCollisions.Result r = separate(classes);

        assertEquals(java.util.Set.of("mod/Field.setCursorPosition(I)V"), r.renamed());
        ClassNode out = node(classes.get("mod/Field"));
        assertEquals(List.of("setCursorPosition$mod", "value"), out.methods.stream().map(m -> m.name).toList());
        assertEquals("m_94192_", calls(out).get(0).name);
    }

    @Test
    void whatNoIdStoodForStays() {
        Map<String, byte[]> classes = new HashMap<>();
        ClassNode field = field(EDIT_BOX);
        // another descriptor, a name the game had no id for (Forge's own additions, overridden by name); then a private and a static method
        field.methods.add(method("setCursorPosition", "(J)V", new InsnNode(Opcodes.RETURN)));
        field.methods.add(method("onForgeEvent", "(I)V", new InsnNode(Opcodes.RETURN)));
        classes.put(field.name, bytes(field));
        for (int access : new int[] { Opcodes.ACC_PRIVATE, Opcodes.ACC_STATIC }) {
            ClassNode own = cls("mod/Own" + access, EDIT_BOX);
            own.methods.add(method("setCursorPosition", "(I)V", new InsnNode(Opcodes.RETURN)));
            own.methods.get(0).access = access;
            classes.put(own.name, bytes(own));
        }
        // the same method below a game class that never had it, and in a mixin into the one that did
        ClassNode other = cls("mod/Other", "net/minecraft/client/gui/screens/Screen");
        other.methods.add(method("setCursorPosition", "(I)V", new InsnNode(Opcodes.RETURN)));
        classes.put(other.name, bytes(other));
        ClassNode mixin = cls("mod/BoxMixin", EDIT_BOX);
        mixin.invisibleAnnotations = List.of(new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;"));
        mixin.methods.add(method("setCursorPosition", "(I)V", new InsnNode(Opcodes.RETURN)));
        classes.put(mixin.name, bytes(mixin));
        // more ids than such methods, had they all counted
        ClassNode ids = cls("mod/Ids", "java/lang/Object");
        ids.methods.add(method("a", "(L" + EDIT_BOX + ";)V", new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, EDIT_BOX, "m_179281_", "()V", false), new InsnNode(Opcodes.RETURN)));
        classes.put(ids.name, bytes(ids));

        assertEquals(java.util.Set.of("mod/Field.setCursorPosition(I)V"), separate(classes).renamed());
    }

    /** YACL's settings list (1.20.1): its own setHeight(int) moves the lower edge, for which 1.21.1's list is asked its own setHeight(int), new since 1.20.3. */
    @Test
    void aMethodTheGameGotLaterIsSeparated() {
        String list = "net/minecraft/client/gui/components/ContainerObjectSelectionList", button = "net/minecraft/client/gui/components/AbstractButton";
        OldGameMethods game = new OldGameMethods(org.kylebeep.legacyconnector.loader.mapping.SrgMethodOwnersTest.of(n -> null, "tsrg2 left right"), n -> n,
                OldGameMethods.newSince("1.20.1"));
        assertTrue(game.isNew(List.of(list), "setHeight", "(I)V"));
        assertTrue(game.isNew(List.of(list, "net/minecraft/client/gui/layouts/LayoutElement"), "setHeight", "(I)V"));
        // Forge gave widgets that method already, and a widget's setWidth(int) had an id
        assertFalse(game.isNew(List.of(button), "setHeight", "(I)V"));
        assertFalse(game.isNew(List.of(button), "setWidth", "(I)V"));
        assertFalse(game.isNew(List.of(list, button), "setHeight", "(I)V"), "one of the types above had it");
        assertFalse(game.isNew(List.of(list), "setHeight", "(D)V"));
        // a hook of Forge's that NeoForge kept
        assertFalse(game.isNew(List.of("net/minecraft/world/item/Item"), "onItemUseFirst",
                "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"));

        Map<String, byte[]> classes = new HashMap<>();
        ClassNode own = cls("mod/SettingsList", list);
        own.methods.add(method("setHeight", "(I)V", new InsnNode(Opcodes.RETURN)));
        own.methods.add(method("a", "(Lmod/SettingsList;)V", new VarInsnNode(Opcodes.ALOAD, 1), new InsnNode(Opcodes.ICONST_1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/SettingsList", "setHeight", "(I)V", false), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/SettingsList", "m_94192_", "()V", false), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/SettingsList", "m_94196_", "()V", false), new InsnNode(Opcodes.RETURN)));
        classes.put(own.name, bytes(own));
        SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, BOX, Forge1201Transformer::srgSideType, null, game);
        assertEquals(java.util.Set.of("mod/SettingsList.setHeight(I)V"), r.renamed());
        assertEquals("setHeight$mod", calls(node(classes.get("mod/SettingsList"))).get(0).name);
    }

    /** A 1.19.2 mount: the game's getControllingPassenger() answered an Entity, the mod's a LivingEntity, as 1.21.1's does. */
    @Test
    void anOverrideWithANarrowerResultKeepsItsName() {
        Function<String, String> srg = Map.of("m_6688_", "getControllingPassenger", "m_1_", "a", "m_2_", "b", "m_3_", "c")::get;
        OldGameMethods game = new OldGameMethods(org.kylebeep.legacyconnector.loader.mapping.SrgMethodOwnersTest.of(srg, "tsrg2 left right"), n -> n,
                OldGameMethods.newSince("1.19.2"));
        Map<String, byte[]> classes = new HashMap<>();
        for (String name : List.of("mod/Mount", "mod/Statue")) {
            ClassNode n = cls(name, "net/minecraft/world/entity/animal/Pig");
            n.methods.add(method("getControllingPassenger", "()Lnet/minecraft/world/entity/LivingEntity;", new InsnNode(Opcodes.ACONST_NULL), new InsnNode(Opcodes.ARETURN)));
            if (name.equals("mod/Mount")) {
                n.methods.add(method("m_6688_", "()Lnet/minecraft/world/entity/Entity;", new VarInsnNode(Opcodes.ALOAD, 0),
                        new MethodInsnNode(Opcodes.INVOKEVIRTUAL, name, "getControllingPassenger", "()Lnet/minecraft/world/entity/LivingEntity;", false),
                        new InsnNode(Opcodes.ARETURN)));
                n.methods.get(1).access |= Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC;
            }
            for (String id : List.of("m_1_", "m_2_", "m_3_")) n.methods.add(method(id, "()V", new InsnNode(Opcodes.RETURN)));
            classes.put(name, bytes(n));
        }
        // one below the mount has no bridge of its own
        ClassNode below = cls("mod/BigMount", "mod/Mount");
        below.methods.add(method("getControllingPassenger", "()Lnet/minecraft/world/entity/LivingEntity;", new InsnNode(Opcodes.ACONST_NULL), new InsnNode(Opcodes.ARETURN)));
        classes.put(below.name, bytes(below));
        assertEquals(java.util.Set.of("mod/Statue.getControllingPassenger()Lnet/minecraft/world/entity/LivingEntity;"),
                SelfCallCollisions.apply(classes, srg, Forge1201Transformer::srgSideType, null, game).renamed());
    }

    @Test
    void aVersionBetweenTwoComparedOnesTakesTheLaterOnesRows() {
        assertEquals(OldGameMethods.newSince("1.20.1"), OldGameMethods.newSince("1.19.4"));
        assertEquals(OldGameMethods.newSince("1.16.5"), OldGameMethods.newSince("1.16.1"));
        assertTrue(OldGameMethods.newSince("1.21.1").isEmpty());
    }

    @Test
    void aJarWithMojangsNamesIsLeftAlone() {
        Map<String, byte[]> classes = new HashMap<>();
        ClassNode field = cls("mod/Field", EDIT_BOX);
        field.methods.add(method("setCursorPosition", "(I)V", new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ILOAD, 1),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, EDIT_BOX, "setCursorPosition", "(I)V", false), new InsnNode(Opcodes.RETURN)));
        classes.put(field.name, bytes(field));
        assertTrue(separate(classes).isEmpty(), "an override written with Mojang's names");
        // one id (a string of a coremod) beside as many overrides does not make it a jar with SRG names
        ClassNode text = cls("mod/Text", "java/lang/Object");
        text.methods.add(method("m_94192_", "()V", new InsnNode(Opcodes.RETURN)));
        classes.put(text.name, bytes(text));
        assertTrue(separate(classes).isEmpty());
    }

    @Test
    void aNameForgeDeclaresIsAnOverrideOfForges() {
        Map<String, byte[]> classes = new HashMap<>();
        ClassNode lazy = cls("mod/Lazy", "net/minecraft/util/LazyLoadedValue");
        lazy.interfaces = List.of("net/minecraftforge/common/util/NonNullSupplier");
        lazy.methods.add(method("get", "()Ljava/lang/Object;", new InsnNode(Opcodes.ACONST_NULL), new InsnNode(Opcodes.ARETURN)));
        lazy.methods.add(method("a", "()V", new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Lazy", "m_94192_", "()V", false),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Lazy", "m_94196_", "()V", false), new InsnNode(Opcodes.RETURN)));
        classes.put(lazy.name, bytes(lazy));
        SelfCallCollisions.Result r = separate(classes);
        assertEquals(java.util.Set.of(), r.renamed());
        assertEquals(java.util.Set.of("mod/Lazy.get()Ljava/lang/Object;"), r.kept());
        // without the interface it is the mod's own
        lazy.interfaces = List.of();
        classes.put(lazy.name, bytes(lazy));
        assertEquals(java.util.Set.of("mod/Lazy.get()Ljava/lang/Object;"), separate(classes).renamed());
    }

    @Test
    void methodOfAnOutsideTypeKeepsItsName() {
        Map<String, byte[]> classes = new HashMap<>();
        // write(buf) also implements a library interface: renaming it would break that contract
        ClassNode packet = cls("mod/Packet", GAME_PACKET);
        packet.interfaces.add("lib/Writable");
        packet.methods.add(method("write", WRITE, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Packet", "func_148840_b", WRITE, false), new InsnNode(Opcodes.RETURN)));
        byte[] before = bytes(packet);
        classes.put(packet.name, before);

        SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, SRG, Forge1201Transformer::srgSideType);

        assertTrue(r.renamed().isEmpty());
        assertEquals(java.util.Set.of("mod/Packet.write" + WRITE), r.kept());
        assertArrayEquals(before, classes.get("mod/Packet"));
    }

    @Test
    void aStaticMethodIsRenamedEvenWhenTheClassHasOutsideTypes() {
        Map<String, byte[]> classes = new HashMap<>();
        // static write(buf) of the mod's own beside the game's write it calls by id (an animal's static isFood beside isBreedingItem); the class also
        // implements a library interface, which keeps an instance method's name but cannot be what a static method implements
        ClassNode packet = cls("mod/Packet", GAME_PACKET);
        packet.interfaces.add("lib/Writable");
        MethodNode own = method("write", WRITE, new InsnNode(Opcodes.RETURN));
        own.access |= Opcodes.ACC_STATIC;
        packet.methods.add(own);
        packet.methods.add(method("send", WRITE, new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Packet", "write", WRITE, false),
                new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Packet", "func_148840_b", WRITE, false), new InsnNode(Opcodes.RETURN)));
        classes.put(packet.name, bytes(packet));
        ClassNode user = cls("mod/User", "java/lang/Object");
        user.methods.add(method("use", WRITE, new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Packet", "write", WRITE, false), new InsnNode(Opcodes.RETURN)));
        classes.put(user.name, bytes(user));

        SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, SRG, Forge1201Transformer::srgSideType);

        assertEquals(java.util.Set.of("mod/Packet.write" + WRITE), r.renamed());
        assertTrue(r.kept().isEmpty());
        ClassNode after = node(classes.get("mod/Packet"));
        assertTrue(after.methods.stream().anyMatch(m -> m.name.equals("write" + SelfCallCollisions.SUFFIX) && (m.access & Opcodes.ACC_STATIC) != 0));
        // its static calls follow, in the class and in another class of the jar; the id call stays for the game's method
        assertTrue(calls(after).stream().anyMatch(c -> c.getOpcode() == Opcodes.INVOKESTATIC && c.name.equals("write" + SelfCallCollisions.SUFFIX)));
        assertTrue(calls(after).stream().anyMatch(c -> c.name.equals("func_148840_b")));
        assertTrue(calls(node(classes.get("mod/User"))).stream().allMatch(c -> c.name.equals("write" + SelfCallCollisions.SUFFIX)));
    }

    @Test
    void abstractInterfaceMethodFilledByTheGameKeepsItsName() {
        Map<String, byte[]> classes = new HashMap<>();
        // interface Slave { BlockPos getBlockPos(); } implemented by a tile entity through the game's method (a mod built with Mojang's names)
        String desc = "()Lnet/minecraft/util/math/BlockPos;";
        ClassNode slave = cls("mod/Slave", "java/lang/Object");
        slave.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        slave.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getBlockPos", desc, null, null));
        classes.put(slave.name, bytes(slave));
        ClassNode tile = cls("mod/Tile", "net/minecraft/tileentity/TileEntity");
        tile.interfaces.add("mod/Slave");
        tile.methods.add(method("where", desc, new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Tile", "func_174877_v", desc, false), new InsnNode(Opcodes.ARETURN)));
        byte[] before = bytes(tile);
        classes.put(tile.name, before);

        SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, n -> n.equals("func_174877_v") ? "getBlockPos" : null, Forge1201Transformer::srgSideType);

        assertTrue(r.renamed().isEmpty());
        assertEquals(java.util.Set.of("mod/Slave.getBlockPos" + desc), r.kept());
        assertArrayEquals(before, classes.get("mod/Tile"));
    }

    /** Blood Magic 1.16.5's routing nodes: IRoutingNode.getBlockPos(), answered by each tile with getPos(), whose Mojang name it is. */
    @Test
    void abstractInterfaceMethodFilledByTheModIsSeparated() {
        Map<String, byte[]> classes = routingNodes();
        SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, POS, Forge1201Transformer::srgSideType);

        assertEquals(java.util.Set.of("mod/Node.getBlockPos" + POS_DESC, "mod/Other.getBlockPos" + POS_DESC, "mod/NodeTile.getBlockPos" + POS_DESC,
                "mod/MasterTile.getBlockPos" + POS_DESC), r.renamed(), "with the second interface an implementation fills");
        assertTrue(r.kept().isEmpty());
        assertEquals(List.of("getBlockPos$mod"), node(classes.get("mod/Node")).methods.stream().map(m -> m.name).toList());
        assertEquals("func_174877_v", calls(node(classes.get("mod/NodeTile"))).get(0).name, "the call still names the game method");
        assertEquals("getBlockPos$mod", calls(node(classes.get("mod/User"))).get(0).name, "a call on the interface follows");
    }

    @Test
    void aFamilyOneClassLeavesToTheGameKeepsItsName() {
        Map<String, byte[]> classes = routingNodes();
        ClassNode bare = cls("mod/BareTile", "net/minecraft/tileentity/TileEntity");
        bare.interfaces.add("mod/Other");
        classes.put(bare.name, bytes(bare));
        SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, POS, Forge1201Transformer::srgSideType);
        assertTrue(r.renamed().isEmpty());
        assertEquals(4, r.kept().size());
    }

    /** Plain has the method without the interface, Sub adds the interface and declares nothing: Plain's method is what a call on the interface runs. */
    @Test
    void aClassThatFillsItFromOutsideTheFamilyJoinsIt() {
        Map<String, byte[]> classes = routingNodes();
        ClassNode plain = cls("mod/Plain", "java/lang/Object");
        plain.methods.add(method("getBlockPos", POS_DESC, new InsnNode(Opcodes.ACONST_NULL), new InsnNode(Opcodes.ARETURN)));
        ClassNode sub = cls("mod/Sub", "mod/Plain"), second = cls("mod/SecondPlain", "mod/Plain");
        sub.interfaces.add("mod/Node");
        second.methods.add(method("getBlockPos", POS_DESC, new InsnNode(Opcodes.ACONST_NULL), new InsnNode(Opcodes.ARETURN)));
        for (ClassNode n : List.of(plain, sub, second)) classes.put(n.name, bytes(n));

        SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, POS, Forge1201Transformer::srgSideType);

        assertTrue(r.kept().isEmpty());
        for (String name : List.of("mod/Node", "mod/NodeTile", "mod/Plain", "mod/SecondPlain")) {
            assertEquals(List.of("getBlockPos$mod"), node(classes.get(name)).methods.stream().map(m -> m.name).toList(), name);
        }
    }

    /** A class below that declares nothing owes the method to a library's interface: it could not answer there under the new name. */
    @Test
    void aSubclassWithALibraryInterfaceKeepsTheFamily() {
        Map<String, byte[]> classes = routingNodes();
        ClassNode sub = cls("mod/LibraryTile", "mod/NodeTile");
        sub.interfaces.add("library/Positioned");
        classes.put(sub.name, bytes(sub));
        assertTrue(SelfCallCollisions.apply(classes, POS, Forge1201Transformer::srgSideType).renamed().isEmpty());
    }

    @Test
    void aLambdaOfTheFamilyFollows() {
        Map<String, byte[]> classes = routingNodes();
        ClassNode maker = cls("mod/Maker", "java/lang/Object");
        maker.methods.add(method("node", "()Lmod/Node;", new InvokeDynamicInsnNode("getBlockPos", "()Lmod/Node;",
                new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false)), new InsnNode(Opcodes.ARETURN)));
        classes.put(maker.name, bytes(maker));
        SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, POS, Forge1201Transformer::srgSideType);
        assertTrue(r.renamed().contains("mod/Node.getBlockPos" + POS_DESC));
        assertEquals("getBlockPos$mod", lambda(classes.get("mod/Maker")).name);

        // a lambda of another jar for that interface
        org.kylebeep.legacyconnector.loader.shim.ClassInfo node = org.kylebeep.legacyconnector.loader.shim.ClassInfo.of(node(classes.get("mod/Node")));
        node.selfCallRenamed.addAll(r.renamedIn("mod/Node"));
        Map<String, byte[]> addon = new HashMap<>(Map.of("mod/Maker", bytes(maker)));
        SelfCallCollisions.apply(addon, POS, Forge1201Transformer::srgSideType, Map.of("mod/Node", node)::get);
        assertEquals("getBlockPos$mod", lambda(addon.get("mod/Maker")).name);
    }

    private static InvokeDynamicInsnNode lambda(byte[] b) {
        return (InvokeDynamicInsnNode) java.util.Arrays.stream(node(b).methods.get(0).instructions.toArray()).filter(i -> i instanceof InvokeDynamicInsnNode)
                .findFirst().orElseThrow();
    }

    /** MagicLib's mixin of malilib's text field ({@code @Inject(method = "setCursorPosition")}), in malilib's jar and in another. */
    @Test
    void mixinsOfTheClassFollow() {
        for (boolean another : new boolean[] {false, true}) {
            Map<String, byte[]> field = new HashMap<>();
            ClassNode own = field("net/minecraft/client/gui/components/EditBox");
            // a jar with SRG ids has more of them than such methods
            own.methods.add(method("value", "()Ljava/lang/Object;", new VarInsnNode(Opcodes.ALOAD, 1), new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                    "net/minecraft/util/LazyLoadedValue", "m_179281_", "()Ljava/lang/Object;", false), new InsnNode(Opcodes.ARETURN)));
            field.put(own.name, bytes(own));
            Map<String, byte[]> classes = another ? new HashMap<>() : field;
            ClassNode mixin = mixinOf(own.name);
            classes.put(mixin.name, bytes(mixin));
            Map<String, org.kylebeep.legacyconnector.loader.shim.ClassInfo> set = new HashMap<>();
            if (another) {
                SelfCallCollisions.Result r = separate(field);
                var info = org.kylebeep.legacyconnector.loader.shim.ClassInfo.of(node(field.get(own.name)));
                info.selfCallRenamed.addAll(r.renamedIn(own.name));
                assertTrue(info.selfCallRenamed.contains("setCursorPosition(I)V"));
                set.put(own.name, info);
            }
            SelfCallCollisions.apply(classes, BOX, Forge1201Transformer::srgSideType, set::get, boxGame(),
                    () -> Map.of(mixin.name, Map.of("setCursorPosition(I)V", "Lnet/minecraft/client/gui/components/EditBox;m_94196_(I)V")));
            ClassNode n = node(classes.get(mixin.name));
            assertEquals(List.of("setCursorPosition$mod", "own", "game", "at", "callSetCursorPosition"), n.methods.stream().map(m -> m.name).toList());
            assertEquals(List.of("setCursorPosition$mod"), text(n, 1, "method"));
            assertEquals("setCursorPosition$mod", calls(n).get(0).name, "a call of the shadow");
            assertEquals(List.of("setCursorPosition(I)V"), text(n, 2, "method"), "the refmap says it is the game's");
            assertEquals("L" + own.name + ";setCursorPosition$mod(I)V", ((org.objectweb.asm.tree.AnnotationNode) text(n, 3, "at")).values.get(3));
            assertEquals("setCursorPosition$mod", text(n, 4, "value"));
        }
    }

    /** Ice and Fire's dread mobs: their own getScale(), and Citadel's IAnimatedEntity, which declares none. */
    @Test
    void aLibraryOfTheSetIsAskedWhetherItDeclaresTheMethod() {
        for (String has : List.of("getAnimation", "setCursorPosition", "")) {
            ClassNode own = field("net/minecraft/client/gui/components/EditBox");
            own.interfaces.add("lib/Animated");
            own.methods.add(method("value", "()Ljava/lang/Object;", new VarInsnNode(Opcodes.ALOAD, 1), new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                    "net/minecraft/util/LazyLoadedValue", "m_179281_", "()Ljava/lang/Object;", false), new InsnNode(Opcodes.ARETURN)));
            Map<String, org.kylebeep.legacyconnector.loader.shim.ClassInfo> set = new HashMap<>();
            ClassNode library = cls("lib/Animated", "java/lang/Object");
            library.access |= Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
            library.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, has, "(I)V", null, null));
            if (!has.isEmpty()) set.put(library.name, scanned(library));
            boolean separated = has.equals("getAnimation");

            Map<String, byte[]> classes = new HashMap<>(Map.of(own.name, bytes(own)));
            SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, BOX, Forge1201Transformer::srgSideType, set::get, boxGame());
            assertEquals(separated ? java.util.Set.of(own.name + ".setCursorPosition(I)V") : java.util.Set.of(), r.renamed(), has);

            // the scan of the jar does not know the set; an add-on that calls the method decides the same way
            var info = scanned(own);
            assertEquals(Map.of("setCursorPosition(I)V", java.util.Set.of("lib/Animated")), info.selfCallUndecided);
            set.put(own.name, info);
            ClassNode caller = cls("addon/Caller", "java/lang/Object");
            caller.methods.add(method("call", "(L" + own.name + ";)V", new VarInsnNode(Opcodes.ALOAD, 1), new InsnNode(Opcodes.ICONST_0),
                    new MethodInsnNode(Opcodes.INVOKEVIRTUAL, own.name, "setCursorPosition", "(I)V", false), new InsnNode(Opcodes.RETURN)));
            Map<String, byte[]> addon = new HashMap<>(Map.of(caller.name, bytes(caller)));
            SelfCallCollisions.apply(addon, BOX, Forge1201Transformer::srgSideType, set::get, boxGame());
            assertEquals(separated ? "setCursorPosition$mod" : "setCursorPosition", calls(node(addon.get(caller.name))).get(0).name, has);
        }
    }

    /** The game class is above a class of another jar; when that one declares the method, the mod's overrides it. */
    @Test
    void aGameClassAboveALibrarysClassCountsToo() {
        for (String has : List.of("tick", "setCursorPosition")) {
            ClassNode own = field("lib/BaseField");
            own.methods.add(method("value", "()Ljava/lang/Object;", new VarInsnNode(Opcodes.ALOAD, 1), new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                    "net/minecraft/util/LazyLoadedValue", "m_179281_", "()Ljava/lang/Object;", false), new InsnNode(Opcodes.ARETURN)));
            ClassNode library = cls("lib/BaseField", "net/minecraft/client/gui/components/EditBox");
            library.methods.add(method(has, "(I)V", new InsnNode(Opcodes.RETURN)));
            var set = Map.of(library.name, scanned(library));
            SelfCallCollisions.Result r = SelfCallCollisions.apply(new HashMap<>(Map.of(own.name, bytes(own))), BOX, Forge1201Transformer::srgSideType, set::get, boxGame());
            assertEquals(has.equals("tick") ? java.util.Set.of(own.name + ".setCursorPosition(I)V") : java.util.Set.of(), r.renamed(), has);
        }
    }

    /** An add-on's call of a field whose text box is above a third jar's class: renamed when the field's own jar renames the method. */
    @Test
    void aThirdJarFollowsWhatOnlyTheSetDecides() {
        for (String has : List.of("tick", "setCursorPosition", "absent")) {
            ClassNode own = field("lib/BaseField");
            own.methods.add(method("value", "()Ljava/lang/Object;", new VarInsnNode(Opcodes.ALOAD, 1), new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                    "net/minecraft/util/LazyLoadedValue", "m_179281_", "()Ljava/lang/Object;", false), new InsnNode(Opcodes.ARETURN)));
            ClassNode library = cls("lib/BaseField", "net/minecraft/client/gui/components/EditBox");
            library.methods.add(method(has, "(I)V", new InsnNode(Opcodes.RETURN)));
            Map<String, org.kylebeep.legacyconnector.loader.shim.ClassInfo> set = new HashMap<>(Map.of(own.name, scanned(own)));
            if (!has.equals("absent")) set.put(library.name, scanned(library));
            assertEquals(java.util.Set.of(), set.get(own.name).selfCallRenamed);
            boolean separated = has.equals("tick");

            SelfCallCollisions.Result r = SelfCallCollisions.apply(new HashMap<>(Map.of(own.name, bytes(own))), BOX, Forge1201Transformer::srgSideType, set::get, boxGame());
            assertEquals(separated ? java.util.Set.of(own.name + ".setCursorPosition(I)V") : java.util.Set.of(), r.renamed(), has);

            ClassNode caller = cls("addon/Caller", "java/lang/Object");
            caller.methods.add(method("call", "(L" + own.name + ";)V", new VarInsnNode(Opcodes.ALOAD, 1), new InsnNode(Opcodes.ICONST_0),
                    new MethodInsnNode(Opcodes.INVOKEVIRTUAL, own.name, "setCursorPosition", "(I)V", false), new InsnNode(Opcodes.RETURN)));
            Map<String, byte[]> addon = new HashMap<>(Map.of(caller.name, bytes(caller)));
            SelfCallCollisions.apply(addon, BOX, Forge1201Transformer::srgSideType, set::get, boxGame());
            assertEquals(separated ? "setCursorPosition$mod" : "setCursorPosition", calls(node(addon.get(caller.name))).get(0).name, has);
        }
    }

    /** A class below that only inherits the method answers an interface of the mod with it (JourneyMap's toolbar, a button): the interface is asked under the new name. */
    @Test
    void anInterfaceASubclassFillsWithTheInheritedMethodFollows() {
        Map<String, byte[]> classes = new HashMap<>();
        for (ClassNode n : List.of(fieldOfAJar(), bar(), toolbar("mod/Bar"), barUser())) classes.put(n.name, bytes(n));

        SelfCallCollisions.Result r = separate(classes);

        assertEquals(java.util.Set.of("mod/Field.setCursorPosition(I)V", "mod/Bar.setCursorPosition(I)V"), r.renamed());
        assertEquals("setCursorPosition$mod", node(classes.get("mod/Bar")).methods.get(0).name);
        assertEquals("setCursorPosition$mod", calls(node(classes.get("mod/BarUser"))).get(0).name);
    }

    /** The same with an interface of a library: it keeps the method's name when it declares it, and is no reason to when it does not. */
    @Test
    void aLibrarysInterfaceASubclassFillsWithTheInheritedMethodKeepsIt() {
        for (String has : List.of("tick", "setCursorPosition")) {
            ClassNode library = bar();
            library.name = "lib/Bar";
            library.methods.get(0).name = has;
            var set = Map.of(library.name, scanned(library));
            Map<String, byte[]> classes = new HashMap<>();
            for (ClassNode n : List.of(fieldOfAJar(), toolbar("lib/Bar"))) classes.put(n.name, bytes(n));
            assertTrue(separate(new HashMap<>(classes)).renamed().isEmpty(), "the jar alone does not know the library");
            SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, BOX, Forge1201Transformer::srgSideType, set::get, boxGame());
            assertEquals(has.equals("tick") ? java.util.Set.of("mod/Field.setCursorPosition(I)V") : java.util.Set.of(), r.renamed(), has);
        }
    }

    /** The subclass and its interface in another jar than the renamed method. */
    @Test
    void anInterfaceOfAnotherJarFilledWithARenamedMethodFollows() {
        ClassNode field = fieldOfAJar();
        var set = Map.of(field.name, scanned(field));
        Map<String, byte[]> addon = new HashMap<>();
        for (ClassNode n : List.of(bar(), toolbar("mod/Bar"), barUser())) addon.put(n.name, bytes(n));
        SelfCallCollisions.Result r = SelfCallCollisions.apply(addon, BOX, Forge1201Transformer::srgSideType, set::get, boxGame());
        assertEquals(java.util.Set.of("mod/Bar.setCursorPosition(I)V"), r.renamed());
        assertEquals("setCursorPosition$mod", calls(node(addon.get("mod/BarUser"))).get(0).name);
    }

    private static ClassNode fieldOfAJar() {
        ClassNode field = field(EDIT_BOX);
        field.methods.add(method("value", "()Ljava/lang/Object;", new VarInsnNode(Opcodes.ALOAD, 1), new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                "net/minecraft/util/LazyLoadedValue", "m_179281_", "()Ljava/lang/Object;", false), new InsnNode(Opcodes.ARETURN)));
        return field;
    }

    private static ClassNode bar() {
        ClassNode bar = cls("mod/Bar", "java/lang/Object");
        bar.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        bar.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "setCursorPosition", "(I)V", null, null));
        return bar;
    }

    private static ClassNode toolbar(String bar) {
        ClassNode toolbar = cls("mod/Toolbar", "mod/Field");
        toolbar.interfaces.add(bar);
        return toolbar;
    }

    private static ClassNode barUser() {
        ClassNode user = cls("mod/BarUser", "java/lang/Object");
        user.methods.add(method("move", "(Lmod/Bar;)V", new VarInsnNode(Opcodes.ALOAD, 1), new InsnNode(Opcodes.ICONST_0),
                new MethodInsnNode(Opcodes.INVOKEINTERFACE, "mod/Bar", "setCursorPosition", "(I)V", true), new InsnNode(Opcodes.RETURN)));
        return user;
    }

    /** Without the library nobody can say whose method it is: it keeps its name, and the method and the missing class are named. */
    @Test
    void aMethodKeptForAnAbsentLibraryIsNamed() {
        ClassNode own = field("net/minecraft/client/gui/components/EditBox");
        own.interfaces.add("lib/Animated");
        own.methods.add(method("value", "()Ljava/lang/Object;", new VarInsnNode(Opcodes.ALOAD, 1), new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                "net/minecraft/util/LazyLoadedValue", "m_179281_", "()Ljava/lang/Object;", false), new InsnNode(Opcodes.ARETURN)));
        SelfCallCollisions.Result r = SelfCallCollisions.apply(new HashMap<>(Map.of(own.name, bytes(own))), BOX, Forge1201Transformer::srgSideType, n -> null, boxGame());
        assertEquals(java.util.Set.of(own.name + ".setCursorPosition(I)V"), r.kept());
        assertEquals(java.util.Set.of(own.name + ".setCursorPosition(I)V (lib/Animated)"), r.absent());
    }

    /** The class as the scan of its jar hands it to the others: its {@code methods} name only what the migration tables ask about. */
    private static org.kylebeep.legacyconnector.loader.shim.ClassInfo scanned(ClassNode n) {
        var info = new org.kylebeep.legacyconnector.loader.shim.ClassInfo(n.name, n.superName, List.copyOf(n.interfaces), n.access);
        SelfCallCollisions.publish(info, bytes(n), separate(new HashMap<>(Map.of(n.name, bytes(n)))), BOX, boxGame());
        return info;
    }

    private static Object text(ClassNode n, int method, String key) {
        var values = n.methods.get(method).visibleAnnotations.get(0).values;
        return values.get(values.indexOf(key) + 1);
    }

    private static ClassNode mixinOf(String target) {
        String at = "Lorg/spongepowered/asm/mixin/";
        ClassNode n = cls("other/FieldMixin", "java/lang/Object");
        n.visitAnnotation(at + "Mixin;", false).visit("targets", List.of(target.replace('/', '.')));
        MethodNode shadow = method("setCursorPosition", "(I)V", new InsnNode(Opcodes.RETURN));
        shadow.visitAnnotation(at + "Shadow;", true);
        MethodNode own = method("own", "()V", new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ICONST_0),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, n.name, "setCursorPosition", "(I)V", false), new InsnNode(Opcodes.RETURN));
        own.visitAnnotation(at + "injection/Inject;", true).visit("method", List.of("setCursorPosition"));
        MethodNode game = method("game", "()V", new InsnNode(Opcodes.RETURN));
        game.visitAnnotation(at + "injection/Inject;", true).visit("method", List.of("setCursorPosition(I)V"));
        MethodNode point = method("at", "()V", new InsnNode(Opcodes.RETURN));
        var redirect = point.visitAnnotation(at + "injection/Redirect;", true);
        redirect.visit("method", List.of("other"));
        var where = redirect.visitAnnotation("at", at + "injection/At;");
        where.visit("value", "INVOKE");
        where.visit("target", "L" + target + ";setCursorPosition(I)V");
        MethodNode invoker = method("callSetCursorPosition", "(I)V", new InsnNode(Opcodes.RETURN));
        invoker.visitAnnotation(at + "gen/Invoker;", true);
        n.methods.addAll(List.of(shadow, own, game, point, invoker));
        return n;
    }

    private static final String POS_DESC = "()Lnet/minecraft/util/math/BlockPos;";
    private static final Function<String, String> POS = n -> n.equals("func_174877_v") ? "getBlockPos" : null;

    private static Map<String, byte[]> routingNodes() {
        Map<String, byte[]> classes = new HashMap<>();
        for (String name : List.of("mod/Node", "mod/Other")) {
            ClassNode i = cls(name, "java/lang/Object");
            i.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
            i.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getBlockPos", POS_DESC, null, null));
            classes.put(name, bytes(i));
        }
        for (String name : List.of("mod/NodeTile", "mod/MasterTile")) {
            ClassNode t = cls(name, "net/minecraft/tileentity/TileEntity");
            t.interfaces.add("mod/Node");
            if (name.equals("mod/MasterTile")) t.interfaces.add("mod/Other");
            t.methods.add(method("getBlockPos", POS_DESC, new VarInsnNode(Opcodes.ALOAD, 0),
                    new MethodInsnNode(Opcodes.INVOKEVIRTUAL, name, "func_174877_v", POS_DESC, false), new InsnNode(Opcodes.ARETURN)));
            classes.put(name, bytes(t));
        }
        classes.put("mod/InputTile", bytes(cls("mod/InputTile", "mod/NodeTile")));
        ClassNode user = cls("mod/User", "java/lang/Object");
        user.methods.add(method("where", "(Lmod/Node;)Lnet/minecraft/util/math/BlockPos;", new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEINTERFACE, "mod/Node", "getBlockPos", POS_DESC, true), new InsnNode(Opcodes.ARETURN)));
        classes.put(user.name, bytes(user));
        return classes;
    }

    @Test
    void noCollisionChangesNothing() {
        Map<String, byte[]> classes = new HashMap<>();
        // calls the game's write by id but declares only encode: nothing to separate
        ClassNode packet = cls("mod/Packet", GAME_PACKET);
        packet.methods.add(method("encode", WRITE, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Packet", "func_148840_b", WRITE, false), new InsnNode(Opcodes.RETURN)));
        // a different descriptor is a different method
        packet.methods.add(method("write", "(Ljava/lang/Object;)V", new InsnNode(Opcodes.RETURN)));
        byte[] before = bytes(packet);
        classes.put(packet.name, before);

        SelfCallCollisions.Result r = SelfCallCollisions.apply(classes, SRG, Forge1201Transformer::srgSideType);

        assertTrue(r.isEmpty());
        assertArrayEquals(before, classes.get("mod/Packet"));
        assertFalse(SelfCallCollisions.jdkDeclares("java/lang/Runnable", "write", WRITE, true), "a descriptor with a non-JDK type is no JDK method");
        assertTrue(SelfCallCollisions.jdkDeclares("java/lang/Runnable", "run", "()V", false));
    }

    private static ClassNode cls(String name, String sup) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V1_8;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        return n;
    }

    private static MethodNode method(String name, String desc, org.objectweb.asm.tree.AbstractInsnNode... insns) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        for (var i : insns) m.instructions.add(i);
        m.maxStack = 4;
        m.maxLocals = 4;
        return m;
    }

    private static byte[] bytes(ClassNode n) {
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        return w.toByteArray();
    }

    private static ClassNode node(byte[] b) {
        ClassNode n = new ClassNode();
        new ClassReader(b).accept(n, 0);
        return n;
    }

    private static List<MethodInsnNode> calls(ClassNode n) {
        return n.methods.stream().flatMap(m -> java.util.Arrays.stream(m.instructions.toArray())).filter(i -> i instanceof MethodInsnNode)
                .map(i -> (MethodInsnNode) i).toList();
    }
}
