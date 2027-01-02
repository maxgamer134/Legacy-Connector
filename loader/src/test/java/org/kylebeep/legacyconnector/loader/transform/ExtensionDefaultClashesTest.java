package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.objectweb.asm.Opcodes.ACC_ABSTRACT;
import static org.objectweb.asm.Opcodes.ACC_INTERFACE;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.V17;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Every default method a bundled extension library (Porting Lib of 1.18.2, 1.19.2 and 1.20.1, as Create for Fabric carries it) mixes into a game type that
 * 1.21.1 already gives a default of the same name and descriptor: found by reading the three jars against the game. Each needs an explicit method in the
 * mixin, or the first call throws "Conflicting default methods". The ones on game interfaces come through interface mixins ({@code LevelReader.isAreaLoaded},
 * which only runs with a player near, so a server without one never met it).
 */
class ExtensionDefaultClashesTest {
    /** Target, kind of the mixin, method; {@code $M} is net/minecraft, {@code $C} com/mojang, {@code $BS} the block state class. */
    private static final String CLASHES = """
            $C/blaze3d/vertex/PoseStack class pushTransformation(L$C/math/Transformation;)V
            $C/blaze3d/vertex/VertexConsumer interface applyBakedLighting(ILjava/nio/ByteBuffer;)I
            $C/blaze3d/vertex/VertexConsumer interface misc(L$C/blaze3d/vertex/VertexFormatElement;[I)L$C/blaze3d/vertex/VertexConsumer;
            $C/blaze3d/vertex/VertexConsumer interface putBulkData(L$C/blaze3d/vertex/PoseStack$Pose;L$M/client/renderer/block/model/BakedQuad;FFFFIIZ)V
            $C/math/Transformation class blockCenterToCorner()L$C/math/Transformation;
            $C/math/Transformation class blockCornerToCenter()L$C/math/Transformation;
            $C/math/Transformation class isIdentity()Z
            $C/math/Transformation class transformNormal(Lorg/joml/Vector3f;)V
            $M/client/renderer/DimensionSpecialEffects class adjustLightmapColors(L$M/client/multiplayer/ClientLevel;FFFFIILorg/joml/Vector3f;)V
            $M/client/renderer/DimensionSpecialEffects class renderSnowAndRain(L$M/client/multiplayer/ClientLevel;IFL$M/client/renderer/LightTexture;DDD)Z
            $M/client/renderer/DimensionSpecialEffects class tickRain(L$M/client/multiplayer/ClientLevel;IL$M/client/Camera;)Z
            $M/data/tags/TagsProvider$TagAppender class addTags([L$M/tags/TagKey;)L$M/data/tags/TagsProvider$TagAppender;
            $M/server/level/ServerPlayer class canRiderInteract()Z
            $M/world/effect/MobEffect class getSortOrder(L$M/world/effect/MobEffectInstance;)I
            $M/world/entity/Entity class canRiderInteract()Z
            $M/world/entity/LivingEntity class canRiderInteract()Z
            $M/world/entity/player/Player class isCloseEnough(L$M/world/entity/Entity;D)Z
            $M/world/item/Item class createEntity(L$M/world/level/Level;L$M/world/entity/Entity;L$M/world/item/ItemStack;)L$M/world/entity/Entity;
            $M/world/item/Item class getCreatorModId(L$M/world/item/ItemStack;)Ljava/lang/String;
            $M/world/item/Item class hasCustomEntity(L$M/world/item/ItemStack;)Z
            $M/world/item/Item class onLeftClickEntity(L$M/world/item/ItemStack;L$M/world/entity/player/Player;L$M/world/entity/Entity;)Z
            $M/world/level/Level class getPartEntities()Ljava/util/Collection;
            $M/world/level/LevelReader interface isAreaLoaded(L$M/core/BlockPos;I)Z
            $M/world/level/block/Block class getStateAtViewpoint(L$BS;L$M/world/level/BlockGetter;L$M/core/BlockPos;L$M/world/phys/Vec3;)L$BS;
            $M/world/level/block/Block class hidesNeighborFace(L$M/world/level/BlockGetter;L$M/core/BlockPos;L$BS;L$BS;L$M/core/Direction;)Z
            $M/world/level/block/Block class onTreeGrow(L$BS;L$M/world/level/LevelReader;Ljava/util/function/BiConsumer;L$M/util/RandomSource;L$M/core/BlockPos;L$M/world/level/levelgen/feature/configurations/TreeConfiguration;)Z
            $M/world/level/block/Block class supportsExternalFaceHiding(L$BS;)Z
            $M/world/level/block/entity/BlockEntity class onLoad()V
            $BS class canEntityDestroy(L$M/world/level/BlockGetter;L$M/core/BlockPos;L$M/world/entity/Entity;)Z
            $BS class canStickTo(L$BS;)Z
            $BS class getStateAtViewpoint(L$M/world/level/BlockGetter;L$M/core/BlockPos;L$M/world/phys/Vec3;)L$BS;
            $BS class hidesNeighborFace(L$M/world/level/BlockGetter;L$M/core/BlockPos;L$BS;L$M/core/Direction;)Z
            $BS class isSlimeBlock()Z
            $BS class isStickyBlock()Z
            $BS class onDestroyedByPlayer(L$M/world/level/Level;L$M/core/BlockPos;L$M/world/entity/player/Player;ZL$M/world/level/material/FluidState;)Z
            $BS class onTreeGrow(L$M/world/level/LevelReader;Ljava/util/function/BiConsumer;L$M/util/RandomSource;L$M/core/BlockPos;L$M/world/level/levelgen/feature/configurations/TreeConfiguration;)Z
            $BS class supportsExternalFaceHiding()Z
            """;

    @Test
    void everyClashGetsAnExplicitMethod() {
        List<String> unresolved = new ArrayList<>();
        int checked = 0;
        for (String line : CLASHES.strip().split("\n")) {
            String[] f = full(line.strip()).split(" ");
            int paren = f[2].indexOf('(');
            ClassNode library = node("test/lib/Extensions", ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
            library.methods.add(new MethodNode(ACC_PUBLIC, f[2].substring(0, paren), f[2].substring(paren), null, null));
            ClassNode mixin = node("test/lib/mixin/TargetMixin", f[1].equals("interface") ? ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT : ACC_PUBLIC);
            mixin.interfaces.add(library.name);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(library);
            h.add(mixin);
            if (Mixin1201.resolveDefaultConflicts(mixin, f[0], h) != 1) unresolved.add(line.strip());
            checked++;
        }
        assertEquals(List.of(), unresolved);
        assertEquals(37, checked);
    }

    @Test
    void anInterfaceMixinOnAClassGetsNothing() {
        ClassNode library = node("test/lib/Extensions", ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        library.methods.add(new MethodNode(ACC_PUBLIC, "onLoad", "()V", null, null));
        ClassNode mixin = node("test/lib/mixin/TargetMixin", ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        mixin.interfaces.add(library.name);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(library);
        h.add(mixin);
        assertEquals(0, Mixin1201.resolveDefaultConflicts(mixin, "net/minecraft/world/level/block/entity/BlockEntity", h));
    }

    /** Porting Lib's step height against the layer's {@code ForgeStepHeight1201}, which every entity has: no game interface declares it. */
    @Test
    void aClashWithADefaultOfTheLayerGetsAnExplicitMethodToo() {
        ClassNode library = node("test/lib/Extensions", ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        library.methods.add(new MethodNode(ACC_PUBLIC, "getStepHeight", "()F", null, null));
        for (String target : List.of("net/minecraft/world/entity/Entity", "net/minecraft/server/level/ServerPlayer")) {
            ClassNode mixin = node("test/lib/mixin/TargetMixin", ACC_PUBLIC);
            mixin.interfaces.add(library.name);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(library);
            h.add(mixin);
            assertEquals(1, Mixin1201.resolveDefaultConflicts(mixin, target, h), target);
        }
    }

    private static String full(String row) {
        return row.replace("$BS", "net/minecraft/world/level/block/state/BlockState").replace("$M/", "net/minecraft/").replace("$C/", "com/mojang/");
    }

    private static ClassNode node(String name, int access) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = access;
        n.name = name;
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>();
        return n;
    }
}
