package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** An add-on written for GeckoLib's 1.20.1 build against the installed 4.9: its calls and overrides of the changed renderer methods, and the asked armor model. */
class GeckoLibRows1201Test implements Opcodes {
    private static final String R = "software/bernie/geckolib/renderer/", OBJECT = R + "GeoObjectRenderer", DYED = R + "specialty/DyeableGeoArmorRenderer";
    private static final String POSE = "Lcom/mojang/blaze3d/vertex/PoseStack;", BUFFERS = "Lnet/minecraft/client/renderer/MultiBufferSource;";
    private static final String VERTICES = "Lcom/mojang/blaze3d/vertex/VertexConsumer;", STACK = "Lnet/minecraft/world/item/ItemStack;";
    private static final String DRAW = "(" + POSE + "Lsoftware/bernie/geckolib/animatable/GeoAnimatable;" + BUFFERS + "Lnet/minecraft/client/renderer/RenderType;" + VERTICES + "I";
    private static final String ASK = "(Lnet/minecraft/world/entity/LivingEntity;" + STACK + "Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/client/model/HumanoidModel;)";
    private static final String CUBES = "(" + POSE + "Lsoftware/bernie/geckolib/cache/object/GeoBone;" + VERTICES + "II";

    private static ClassNode addon(String superName) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.name = "made/up/Look";
        n.superName = superName;
        return n;
    }

    /** The calls that stand in {@code made/up/Look} after the migration, for one call of the add-on with its receiver and arguments. */
    private static List<String> call(String source, int op, String owner, String name, String desc) {
        ClassNode n = addon("java/lang/Object");
        Type[] args = Type.getArgumentTypes(desc);
        StringBuilder own = new StringBuilder("(");
        if (op != INVOKESTATIC) own.append('L').append(owner).append(';');
        for (Type a : args) own.append(a.getDescriptor());
        MethodNode m = new MethodNode(ACC_STATIC, "ask", own.append(")V").toString(), null, null);
        int at = 0;
        for (Type a : Type.getArgumentTypes(m.desc)) {
            m.instructions.add(new VarInsnNode(a.getOpcode(ILOAD), at));
            at += a.getSize();
        }
        m.instructions.add(new MethodInsnNode(op, owner, name, desc, op == INVOKEINTERFACE));
        if (Type.getReturnType(desc) != Type.VOID_TYPE) m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        migrate(n, source);
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc);
        return out;
    }

    private static void migrate(ClassNode n, String source) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
    }

    private static final List<String> SOURCES = List.of("1.16.5", "1.18.2", "1.19.2", "1.20.1");

    @Test
    void anObjectIsDrawnWithThePartialTick() {
        for (String source : SOURCES) assertEquals(List.of("GeckoClientCompat.frameTime()F", "GeoObjectRenderer.render" + DRAW + "F)V"),
                call(source, INVOKEVIRTUAL, OBJECT, "render", DRAW + ")V"), source);
    }

    @Test
    void anOwnObjectRendererIsAsked() {
        for (String source : SOURCES) {
            ClassNode n = addon(OBJECT);
            MethodNode m = new MethodNode(ACC_PUBLIC, "render", DRAW + ")V", null, null);
            m.instructions.add(new InsnNode(RETURN));
            m.maxLocals = 7;
            n.methods.add(m);
            migrate(n, source);
            assertTrue(n.methods.stream().anyMatch(x -> x.name.equals("render") && x.desc.equals(DRAW + "F)V")), source);
        }
    }

    @Test
    void aDyedArmorRendererKeepsItsOwnCubes() {
        for (String source : SOURCES) {
            ClassNode n = addon(DYED);
            MethodNode m = new MethodNode(ACC_PUBLIC, "renderCubesOfBone", CUBES + "FFFF)V", null, null);
            m.instructions.add(new InsnNode(RETURN));
            m.maxLocals = 10;
            n.methods.add(m);
            migrate(n, source);
            assertTrue(n.methods.stream().anyMatch(x -> x.name.equals("renderCubesOfBone") && x.desc.equals(CUBES + "I)V")), source);
        }
    }

    @Test
    void theTopBonesAndAModelByItsText() {
        for (String source : SOURCES) {
            assertEquals(List.of("BakedGeoModel.topLevelBones()Ljava/util/List;"),
                    call(source, INVOKEVIRTUAL, "software/bernie/geckolib/cache/object/BakedGeoModel", "getBones", "()Ljava/util/List;"), source);
            assertEquals(List.of("GeckoClientCompat.modelId(Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;",
                    "GeoModel.getBakedModel(Lnet/minecraft/resources/ResourceLocation;)Lsoftware/bernie/geckolib/cache/object/BakedGeoModel;"),
                    call(source, INVOKEVIRTUAL, "software/bernie/geckolib/model/GeoModel", "getBakedGeoModel", "(Ljava/lang/String;)Lsoftware/bernie/geckolib/cache/object/BakedGeoModel;"), source);
        }
    }

    @Test
    void theArmorModelOfAnItemIsAskedThroughTheHelper() {
        String items = "net/neoforged/neoforge/client/extensions/common/IClientItemExtensions", model = "Lnet/minecraft/client/model/Model;";
        for (String source : SOURCES) {
            assertEquals(List.of("GeckoClientRenderProviders.askedHumanoid(L" + items + ";" + ASK.substring(1) + "Lnet/minecraft/client/model/HumanoidModel;"),
                    call(source, INVOKEINTERFACE, items, "getHumanoidArmorModel", ASK + "Lnet/minecraft/client/model/HumanoidModel;"), source);
            assertEquals(List.of("GeckoClientRenderProviders.askedGeneric(L" + items + ";" + ASK.substring(1) + model),
                    call(source, INVOKEINTERFACE, items, "getGenericArmorModel", ASK + model), source);
            assertEquals(List.of("GeckoClientRenderProviders.hookedArmorModel" + ASK + model),
                    call(source, INVOKESTATIC, "net/neoforged/neoforge/client/ClientHooks", "getArmorModel", ASK + model), source);
        }
    }
}
