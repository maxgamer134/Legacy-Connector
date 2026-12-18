package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@link HandlerArgs}: a 1.19.2 handler of {@code ClientLanguage.loadFrom} gets its language list turned back into LanguageInfos at its start. */
class HandlerArgsTest {
    private static final String TARGET = "net/minecraft/client/resources/language/ClientLanguage";
    private static final String HANDLER_DESC = "(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/List;Z"
            + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V";
    private static final String HELPER = "org/kylepitcock/legacyconnector/v1_19_2/migrate/ClientMisc1192";

    private static ClassNode mixin(String selector, int access) {
        ClassNode node = new ClassNode();
        node.name = "mod/mixins/LanguageMixin";
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("value", List.of(Type.getObjectType(TARGET))));
        node.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        MethodNode m = new MethodNode(access, "onLoad", HANDLER_DESC, null, null);
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", List.of(selector)));
        m.visibleAnnotations = new ArrayList<>(List.of(inject));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        return node;
    }

    private static List<String[]> rows() {
        return List.<String[]>of(new String[] {TARGET, "loadFrom", "1", "Ljava/util/List;", HELPER, "languageInfos"});
    }

    @Test
    void staticHandlerConvertsItsListParameter() {
        ClassNode node = mixin("loadFrom", Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
        assertEquals(1, HandlerArgs.apply(node, rows()));
        AbstractInsnNode first = node.methods.get(0).instructions.getFirst();
        assertEquals(1, ((VarInsnNode) first).var, "slot of the list in a static handler");
        MethodInsnNode call = (MethodInsnNode) first.getNext();
        assertEquals(HELPER, call.owner);
        assertEquals("(Ljava/util/List;)Ljava/util/List;", call.desc);
        assertEquals(Opcodes.ASTORE, call.getNext().getOpcode());
    }

    @Test
    void instanceHandlerAndFullSelector() {
        ClassNode node = mixin("Lnet/minecraft/client/resources/language/ClientLanguage;loadFrom(Lnet/minecraft/server/packs/resources/ResourceManager;"
                + "Ljava/util/List;Z)Lnet/minecraft/client/resources/language/ClientLanguage;", Opcodes.ACC_PRIVATE);
        assertEquals(1, HandlerArgs.apply(node, rows()));
        assertEquals(2, ((VarInsnNode) node.methods.get(0).instructions.getFirst()).var, "slot of the list after this and the manager");
    }

    @Test
    void otherMethodsAreLeftAlone() {
        ClassNode node = mixin("getOrDefault", Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
        assertEquals(0, HandlerArgs.apply(node, rows()));
        assertTrue(node.methods.get(0).instructions.getFirst() instanceof InsnNode);
    }
}
