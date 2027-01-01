package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class OldSprite1192PassTest implements Opcodes {
    private static ClassNode sprite(String ctor) {
        ClassNode n = new ClassNode();
        n.name = "mod/CloudSprite";
        n.superName = OldSprite1192Pass.SPRITE;
        MethodNode init = new MethodNode(ACC_PROTECTED, "<init>", "()V", null, null);
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, OldSprite1192Pass.SPRITE, "<init>", ctor, false));
        init.instructions.add(new InsnNode(RETURN));
        MethodNode upload = new MethodNode(ACC_PROTECTED, "upload", "(II[Lcom/mojang/blaze3d/platform/NativeImage;)V", null, null);
        upload.instructions.add(new MethodInsnNode(INVOKESPECIAL, OldSprite1192Pass.SPRITE, "upload", "(II[Lcom/mojang/blaze3d/platform/NativeImage;)V", false));
        upload.instructions.add(new InsnNode(RETURN));
        n.methods.add(init);
        n.methods.add(upload);
        return n;
    }

    @Test
    void aSpriteBuiltWith1192sConstructorExtendsTheLayersBase() {
        for (String ctor : new String[] {OldSprite1192Pass.OLD_CTOR, OldSprite1192Pass.CTOR}) {
            ClassNode n = sprite(ctor);
            assertEquals(2, OldSprite1192Pass.apply(n));
            assertEquals(OldSprite1192Pass.BASE, n.superName);
            MethodInsnNode init = (MethodInsnNode) n.methods.get(0).instructions.getFirst();
            assertEquals(OldSprite1192Pass.BASE, init.owner);
            assertEquals(OldSprite1192Pass.CTOR, init.desc);
            assertEquals(OldSprite1192Pass.BASE, ((MethodInsnNode) n.methods.get(1).instructions.getFirst()).owner, "super.upload goes to the base");
        }
    }

    @Test
    void aSpriteOfTheNewShapeIsLeft() {
        ClassNode n = sprite("(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/renderer/texture/SpriteContents;IIII)V");
        assertEquals(0, OldSprite1192Pass.apply(n));
        assertEquals(OldSprite1192Pass.SPRITE, n.superName);
    }

    @Test
    void aSpritesOwnAnimationBuiltWith1192sConstructorExtendsTheLayersAnimation() {
        // Fusion's scrolling texture: new AnimatedTexture(sprite, emptyList(), 1, null) as a subclass overriding tick()
        for (String interp : new String[] {"Lorg/kylebeep/legacyconnector/v1_16_5/client/InterpolationData1165;",
                "Lnet/minecraft/client/renderer/texture/SpriteContents$InterpolationData;"}) {
            ClassNode n = new ClassNode();
            n.name = "mod/ScrollingAnimation";
            n.superName = OldSprite1192Pass.ANIMATION;
            MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "(Lmod/ScrollingSprite;)V", null, null);
            init.instructions.add(new MethodInsnNode(INVOKESPECIAL, OldSprite1192Pass.ANIMATION, "<init>",
                    "(Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;Ljava/util/List;I" + interp + ")V", false));
            init.instructions.add(new InsnNode(RETURN));
            n.methods.add(init);
            assertEquals(1, OldSprite1192Pass.apply(n));
            assertEquals(OldSprite1192Pass.ANIMATION_BASE, n.superName);
            MethodInsnNode call = (MethodInsnNode) init.instructions.getFirst();
            assertEquals(OldSprite1192Pass.ANIMATION_BASE, call.owner);
            assertEquals(OldSprite1192Pass.ANIMATION_CTOR, call.desc);
        }
        // a 1.20.1-shaped subclass (no sprite argument) is left alone
        ClassNode modern = new ClassNode();
        modern.name = "mod/Other";
        modern.superName = OldSprite1192Pass.ANIMATION;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, OldSprite1192Pass.ANIMATION, "<init>",
                "(Lnet/minecraft/client/renderer/texture/SpriteContents;Ljava/util/List;IZ)V", false));
        init.instructions.add(new InsnNode(RETURN));
        modern.methods.add(init);
        assertEquals(0, OldSprite1192Pass.apply(modern));
        assertEquals(OldSprite1192Pass.ANIMATION, modern.superName);
    }

    /** A jar's own frame blending: every ordinary class names the layer's base, the jar's mixins keep the game's class they apply to. */
    @Test
    void ownFrameBlendingMovesToTheLayersBaseThroughoutTheJar() {
        String game = "L" + OldSprite1192Pass.INTERPOLATION + ";", layer = "L" + OldSprite1192Pass.INTERPOLATION_BASE + ";";
        ClassNode own = new ClassNode();
        own.version = V17;
        own.name = "mod/OwnBlend";
        own.superName = OldSprite1192Pass.INTERPOLATION;
        ClassNode user = new ClassNode();
        user.version = V17;
        user.name = "mod/Sprite";
        user.superName = "java/lang/Object";
        user.methods.add(new MethodNode(ACC_ABSTRACT, "animation", "(" + game + ")V", null, null));
        ClassNode mixin = new ClassNode();
        mixin.version = V17;
        mixin.name = "mod/BlendMixin";
        mixin.superName = "java/lang/Object";
        mixin.methods.add(new MethodNode(ACC_ABSTRACT, "self", "()" + game, null, null));
        var a = new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new java.util.ArrayList<>(java.util.List.of("value", new java.util.ArrayList<>(java.util.List.of(org.objectweb.asm.Type.getType(game)))));
        mixin.invisibleAnnotations = new java.util.ArrayList<>(java.util.List.of(a));
        var nodes = new java.util.ArrayList<>(java.util.List.of(own, user, mixin));
        assertEquals(2, OldSprite1192Pass.ownInterpolation(nodes));
        assertEquals(OldSprite1192Pass.INTERPOLATION_BASE, nodes.get(0).superName);
        assertEquals("(" + layer + ")V", nodes.get(1).methods.get(0).desc);
        assertEquals("()" + game, nodes.get(2).methods.get(0).desc);
        assertEquals(0, OldSprite1192Pass.ownInterpolation(new java.util.ArrayList<>(java.util.List.of(user, mixin))), "a jar without such a class");
    }

    /** 1.17 gave the blend's upload the animation; 1.16's takes nothing. Each jar's subclass of it (Fusion's textures) gets the base with its own version's members. */
    @Test
    void aSubclassOfTheBlendGetsTheBaseOfItsOwnVersion() {
        String blend = "net/minecraft/client/renderer/texture/TextureAtlasSprite$InterpolationData";
        for (String source : new String[] {"1.15.2", "1.16.5"})
            assertEquals("org/kylebeep/legacyconnector/v1_16_5/client/InterpolationData1165", Mc1201Tables.forSource(source).classes.get(blend), source);
        for (String source : new String[] {"1.17.1", "1.18.2"})
            assertEquals("org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyInterpolationData1192", Mc1201Tables.forSource(source).classes.get(blend), source);
    }
}
