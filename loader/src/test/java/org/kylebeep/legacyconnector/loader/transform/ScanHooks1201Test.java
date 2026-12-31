package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A 1.20.1 mod's hook on the reading of a data folder waits for the folder's former name. */
class ScanHooks1201Test implements Opcodes {
    private static final String METHOD = "scanDirectory(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/lang/String;Lcom/google/gson/Gson;Ljava/util/Map;)V";
    private static final String HANDLER = "(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/lang/String;Lcom/google/gson/Gson;Ljava/util/Map;"
            + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";

    private static ClassNode mixin(String selector, String desc) {
        ClassNode node = new ClassNode();
        node.name = "com/example/mixin/Reader";
        MethodNode m = new MethodNode(ACC_PRIVATE | ACC_STATIC, "change", desc, null, null);
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", List.of(selector)));
        m.visibleAnnotations = new ArrayList<>(List.of(inject));
        m.instructions.add(new InsnNode(RETURN));
        node.methods.add(m);
        return node;
    }

    @Test
    void theHandlerGetsTheFormerNameAndItsChangesAreTakenBack() {
        ClassNode node = mixin(METHOD, HANDLER);
        assertEquals(1, ScanHooks1201.apply(node, ScanHooks1201.TARGET));
        List<String> did = new ArrayList<>();
        for (AbstractInsnNode in : node.methods.get(0).instructions) {
            if (in instanceof MethodInsnNode c) did.add(c.name);
            else if (in instanceof VarInsnNode v) did.add((v.getOpcode() == ASTORE ? "to " : "") + v.var);
        }
        assertEquals(List.of("1", "folder", "to 1", "3", "1", "enter", "to 3", "3", "exit"), did);
        assertEquals(0, ScanHooks1201.apply(node, ScanHooks1201.TARGET), "once");
    }

    @Test
    void otherHooksStayAsTheyAre() {
        assertEquals(0, ScanHooks1201.apply(mixin("prepare", HANDLER), ScanHooks1201.TARGET));
        assertEquals(0, ScanHooks1201.apply(mixin(METHOD, "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V"), ScanHooks1201.TARGET));
        assertEquals(0, ScanHooks1201.apply(mixin(METHOD, HANDLER), "net/minecraft/world/item/crafting/RecipeManager"));
    }
}
