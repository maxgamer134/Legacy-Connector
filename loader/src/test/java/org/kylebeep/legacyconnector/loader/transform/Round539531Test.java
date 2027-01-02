package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * #531 (Electroblob's Wizardry Redux): an arcane workbench block entity that extends {@code BaseContainerBlockEntity} lacks 1.21.1's abstract
 * {@code getItems()}/{@code setItems(NonNullList)}; the class gets both. #519 and #539: call rows for AdvancementTab.getAdvancement, MobBucketItem.getFishType and
 * PotionUtils.addPotionTooltip(List, List, float).
 */
class Round539531Test implements Opcodes {
    private static final String BCBE = "net/minecraft/world/level/block/entity/BaseContainerBlockEntity";

    private static ClassNode cls(String name, String sup) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        return n;
    }

    private static MethodNode find(ClassNode n, String name, String desc) {
        return n.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst().orElse(null);
    }

    private static void apply(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
    }

    @Test
    void containerBlockEntityGetsItemsMethods() {
        ClassNode n = cls("mod/Workbench", BCBE);
        apply(n);
        MethodNode get = find(n, "getItems", "()Lnet/minecraft/core/NonNullList;");
        assertNotNull(get);
        assertNotNull(find(n, "setItems", "(Lnet/minecraft/core/NonNullList;)V"));
        boolean helper = false;
        for (var in : get.instructions) {
            if (in instanceof MethodInsnNode c && c.owner.endsWith("migrate/ContainerItemsCompat") && c.name.equals("items")) helper = true;
        }
        assertEquals(true, helper);
    }

    @Test
    void ownItemsMethodsAreKept() {
        ClassNode n = cls("mod/Workbench", BCBE);
        n.methods.add(new MethodNode(ACC_PROTECTED, "getItems", "()Lnet/minecraft/core/NonNullList;", null, null));
        apply(n);
        assertEquals(1, n.methods.stream().filter(m -> m.name.equals("getItems")).count());
    }

    @Test
    void otherBlockEntitiesAreLeftAlone() {
        ClassNode n = cls("mod/Plain", "net/minecraft/world/level/block/entity/BlockEntity");
        apply(n);
        assertNull(find(n, "getItems", "()Lnet/minecraft/core/NonNullList;"));
    }

    @Test
    void callRowsExist() throws Exception {
        try (var in = ForwardStage.D_1201.open("mc-calls.tsv")) {
            String t = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            org.junit.jupiter.api.Assertions.assertTrue(t.contains("AdvancementTab\tgetAdvancement\t()Lnet/minecraft/advancements/AdvancementHolder;\tRoundCompat\ttabAdvancement"));
            org.junit.jupiter.api.Assertions.assertTrue(t.contains("MobBucketItem\tgetFishType\t()Lnet/minecraft/world/entity/EntityType;\tRoundCompat\tfishType"));
        }
    }

    /** #537: the exact shape of Brutality's DebugRendererMixin: getInstance, astore, aload, checkcast onto the absent accessor, invokeinterface. */
    @Test
    void accessorCallInAMixinClassIsAnsweredByTheRowAndNeverThrows() {
        String acc = "net/bettercombat/mixin/client/MinecraftClientAccessor";
        ClassNode n = cls("mod/DebugRendererMixin", "java/lang/Object");
        n.visibleAnnotations = new java.util.ArrayList<>();
        n.visibleAnnotations.add(new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;"));
        MethodNode m = new MethodNode(ACC_PRIVATE, "hook", "()V", null, null);
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/client/Minecraft", "getInstance", "()Lnet/minecraft/client/Minecraft;", false));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ASTORE, 1));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, acc));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, acc, "getEntityRenderDispatcher", "()Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;", true));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(POP));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 2;
        n.methods.add(m);
        apply(n);
        java.util.Set<String> jar = java.util.Set.of(n.name);
        ForeignMixinRef1201.apply(n, jar, java.util.Set.of(), x -> false);
        boolean row = false;
        for (var in : m.instructions) {
            if (in instanceof MethodInsnNode c && c.name.equals("minecraftEntityRenderDispatcher")) row = true;
            if (in instanceof org.objectweb.asm.tree.TypeInsnNode t && (t.getOpcode() == CHECKCAST || t.desc.equals("java/lang/NoClassDefFoundError")))
                throw new AssertionError("left " + t.desc);
            if (in instanceof org.objectweb.asm.tree.InsnNode i && i.getOpcode() == ATHROW) throw new AssertionError("throw left");
        }
        assertEquals(true, row);
    }

    /** #541: Alex's Mobs' book screen overrides Citadel's String getTextFileDirectory; Citadel 2.7 asks for a ResourceLocation. */
    @Test
    void citadelBookTextDirectoryGetsABridge() {
        ClassNode n = cls("mod/Book", "com/github/alexthe666/citadel/client/gui/GuiBasicBook");
        MethodNode own = new MethodNode(ACC_PUBLIC, "getTextFileDirectory", "()Ljava/lang/String;", null, null);
        own.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("mod:book/x/"));
        own.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        own.maxStack = 1;
        own.maxLocals = 1;
        n.methods.add(own);
        apply(n);
        MethodNode bridge = find(n, "getTextFileDirectory", "()Lnet/minecraft/resources/ResourceLocation;");
        assertNotNull(bridge);
        boolean helper = false;
        for (var in : bridge.instructions) if (in instanceof MethodInsnNode c && c.name.equals("locationOf")) helper = true;
        assertEquals(true, helper);
    }

    /** A 1.14 One Probe block provider names itself with a String; 1.21.1's is asked for an id. */
    @Test
    void oneProbeBlockProviderIdGetsABridge() {
        ClassNode n = cls("mod/Probe", "java/lang/Object");
        n.interfaces.add("mcjty/theoneprobe/api/IProbeInfoProvider");
        MethodNode own = new MethodNode(ACC_PUBLIC, "getID", "()Ljava/lang/String;", null, null);
        own.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("mod:probe"));
        own.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        own.maxStack = 1;
        own.maxLocals = 1;
        n.methods.add(own);
        apply(n);
        assertNotNull(find(n, "getID", "()Lnet/minecraft/resources/ResourceLocation;"));
    }
}
