package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge 1.20.1's {@code SpriteContents(name, frameSize, image, animation, ForgeTextureMetadata)}: the custom loader in the metadata is the layer's business
 * (ForgeSpriteLoaders1201), the contents are the 1.21.1 ones with the animation as resource metadata. A subclass's {@code super(...)} call (a sprite
 * loader's own contents class) links as well as a {@code new}.
 */
class ForgeSpriteContentsRow1201Test implements Opcodes {
    private static final String CONTENTS = "net/minecraft/client/renderer/texture/SpriteContents";
    private static final String OLD = "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/resources/metadata/animation/FrameSize;"
            + "Lcom/mojang/blaze3d/platform/NativeImage;Lnet/minecraft/client/resources/metadata/animation/AnimationMetadataSection;"
            + "Llegacyconnector/v1_20_1/net/minecraftforge/client/textures/ForgeTextureMetadata;)V";
    private static final String NEW = "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/resources/metadata/animation/FrameSize;"
            + "Lcom/mojang/blaze3d/platform/NativeImage;Lnet/minecraft/server/packs/resources/ResourceMetadata;)V";

    @Test
    void theSuperCallOfAContentsSubclassTakesResourceMetadata() {
        ClassNode sub = new ClassNode();
        sub.version = V17;
        sub.access = ACC_PUBLIC;
        sub.name = "test/CourtFloorContents";
        sub.superName = CONTENTS;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", OLD, null, null);
        sub.methods.add(init);
        for (int i = 0; i <= 5; i++) init.instructions.add(new VarInsnNode(ALOAD, i));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, CONTENTS, "<init>", OLD, false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxLocals = 6;
        init.maxStack = 6;
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(sub);
        Mc1201Migration.apply(sub, h);
        MethodInsnNode sup = null;
        boolean meta = false;
        for (AbstractInsnNode in : init.instructions) {
            if (in instanceof MethodInsnNode c && c.owner.equals(CONTENTS) && c.name.equals("<init>")) sup = c;
            if (in instanceof MethodInsnNode c && c.name.equals("spriteMeta")) meta = true;
        }
        assertNotNull(sup);
        assertEquals(NEW, sup.desc);
        assertEquals(true, meta, "the animation becomes resource metadata");
    }
}
