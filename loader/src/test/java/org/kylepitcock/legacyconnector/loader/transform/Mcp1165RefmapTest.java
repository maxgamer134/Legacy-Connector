package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** A 1.16 mixin's MCP-named annotation strings take the values of its (renamed) refmap, as Mixin read them in Forge 1.16.5. */
class Mcp1165RefmapTest {
    private static final String MIXIN = "a/mod/mixin/PlayerMixin";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";
    private static final String ACCESSOR = "Lorg/spongepowered/asm/mixin/gen/Accessor;";

    private final Mcp1165Names names = new Mcp1165Names(
            Map.of("net/minecraft/client/entity/player/ClientPlayerEntity", "net/minecraft/client/player/LocalPlayer",
                    "net/minecraft/inventory/EquipmentSlotType", "net/minecraft/world/entity/EquipmentSlot",
                    "net/minecraft/item/ItemStack", "net/minecraft/world/item/ItemStack"),
            Map.of("func_70636_d", "aiStep", "func_184582_a", "getItemBySlot", "field_71071_by", "inventory"));

    @Test
    void selectorsTargetsAndAccessorsTakeTheRefmapValues() {
        Map<String, byte[]> classes = new HashMap<>();
        classes.put(MIXIN, mixinClass());
        Map<String, byte[]> resources = new HashMap<>();
        String atKey = "Lnet/minecraft/client/entity/player/ClientPlayerEntity;getItemStackFromSlot(Lnet/minecraft/inventory/EquipmentSlotType;)Lnet/minecraft/item/ItemStack;";
        resources.put("mod.refmap.json", ("{\"mappings\":{\"" + MIXIN + "\":{"
                + "\"livingTick\":\"Lnet/minecraft/client/entity/player/ClientPlayerEntity;func_70636_d()V\","
                + "\"" + atKey + "\":\"Lnet/minecraft/client/entity/player/ClientPlayerEntity;func_184582_a(Lnet/minecraft/inventory/EquipmentSlotType;)Lnet/minecraft/item/ItemStack;\","
                + "\"inventory\":\"field_71071_by:Lnet/minecraft/entity/player/PlayerInventory;\"}}}").getBytes(StandardCharsets.UTF_8));

        names.renameJar(classes, resources);

        ClassNode node = new ClassNode();
        new ClassReader(classes.get(MIXIN)).accept(node, 0);
        MethodNode handler = node.methods.stream().filter(m -> m.name.equals("onTick")).findFirst().orElseThrow();
        AnnotationNode inject = handler.visibleAnnotations.get(0);
        assertEquals(List.of("aiStep()V"), value(inject, "method"));
        AnnotationNode at = (AnnotationNode) ((List<?>) value(inject, "at")).get(0);
        assertEquals("Lnet/minecraft/client/player/LocalPlayer;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;",
                value(at, "target"));
        assertEquals("INVOKE", value(at, "value"));
        MethodNode getter = node.methods.stream().filter(m -> m.name.equals("getInventory")).findFirst().orElseThrow();
        assertEquals("inventory", value(getter.visibleAnnotations.get(0), "value"));
    }

    @Test
    void stringsWithoutRefmapEntriesAndSameValuesStay() {
        Map<String, String> refmap = Map.of("tick", "tick", "render", "Lsome/Owner;render(F)V");
        assertNull(Mcp1165Names.refmapped(INJECT, "method", "tick", refmap));
        assertNull(Mcp1165Names.refmapped(INJECT, "method", "other", refmap));
        assertEquals("render(F)V", Mcp1165Names.refmapped(INJECT, "method", "render", refmap));
        assertEquals("Lsome/Owner;render(F)V", Mcp1165Names.refmapped(AT, "target", "render", refmap));
        assertEquals("aiStep", Mcp1165Names.refmapped(ACCESSOR, "value", "x", Map.of("x", "Lsome/Owner;aiStep:I")));
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (a.values.get(i).equals(key)) return a.values.get(i + 1);
        return null;
    }

    private static byte[] mixinClass() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, MIXIN, null, "java/lang/Object", null);
        cw.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false).visitEnd();
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PRIVATE, "onTick", "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        AnnotationVisitor inject = mv.visitAnnotation(INJECT, true);
        AnnotationVisitor methods = inject.visitArray("method");
        methods.visit(null, "livingTick");
        methods.visitEnd();
        AnnotationVisitor ats = inject.visitArray("at");
        AnnotationVisitor at = ats.visitAnnotation(null, AT);
        at.visit("value", "INVOKE");
        at.visit("target", "Lnet/minecraft/client/entity/player/ClientPlayerEntity;getItemStackFromSlot(Lnet/minecraft/inventory/EquipmentSlotType;)Lnet/minecraft/item/ItemStack;");
        at.visitEnd();
        ats.visitEnd();
        inject.visitEnd();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 2);
        mv.visitEnd();
        MethodVisitor get = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getInventory", "()Ljava/lang/Object;", null, null);
        AnnotationVisitor acc = get.visitAnnotation(ACCESSOR, true);
        acc.visit("value", "inventory");
        acc.visitEnd();
        get.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }
}
