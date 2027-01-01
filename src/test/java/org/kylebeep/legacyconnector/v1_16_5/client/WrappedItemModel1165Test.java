package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.OneCall1201;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** A mod's model around another one, chosen for an item by its stack: up to Forge 40 the item was drawn from the quads the mod's model makes. */
class WrappedItemModel1165Test implements Opcodes {
    private static final String WRAPPER = "net/neoforged/neoforge/client/model/BakedModelWrapper";
    private static final String QUADS = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Ljava/util/Random;)Ljava/util/List;";

    /** {@code class Repainted extends BakedModelWrapper { getQuads(state, side, random) { ... } }} of a mod of {@code version}. */
    private static BakedModel repainted(String version, BakedModel inner) throws Exception {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "testmod/Repainted" + version.replace('.', '_');
        c.superName = WRAPPER;
        MethodNode make = new MethodNode(ACC_PUBLIC, "<init>", "(Lnet/minecraft/client/resources/model/BakedModel;)V", null, null);
        make.visitVarInsn(ALOAD, 0);
        make.visitVarInsn(ALOAD, 1);
        make.visitMethodInsn(INVOKESPECIAL, WRAPPER, "<init>", "(Lnet/minecraft/client/resources/model/BakedModel;)V", false);
        make.visitInsn(RETURN);
        c.methods.add(make);
        MethodNode quads = new MethodNode(ACC_PUBLIC, "getQuads", QUADS, null, null);
        quads.visitMethodInsn(INVOKESTATIC, "java/util/List", "of", "()Ljava/util/List;", true);
        quads.visitInsn(ARETURN);
        c.methods.add(quads);
        return (BakedModel) OneCall1201.define(version, c).getConstructor(BakedModel.class).newInstance(inner);
    }

    @Test
    void theItemIsDrawnFromTheModsModel() throws Exception {
        GameForTests.boot();
        BakedModel inner = (BakedModel) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {BakedModel.class},
                (p, m, a) -> m.getName().equals("getRenderPasses") ? List.of(p) : m.getName().equals("toString") ? "the wrapped model" : null);
        for (String version : new String[] {"1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2"}) {
            BakedModel model = repainted(version, inner);
            List<BakedModel> passes = model.getRenderPasses(ItemStack.EMPTY, true);
            assertEquals(1, passes.size(), version);
            assertSame(model, passes.get(0), version);
        }
        // Forge 41 handed the passes on
        assertEquals("the wrapped model", repainted("1.20.1", inner).getRenderPasses(ItemStack.EMPTY, true).get(0).toString());
    }
}
