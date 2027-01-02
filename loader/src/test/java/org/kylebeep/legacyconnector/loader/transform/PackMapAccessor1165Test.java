package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.ACC_ABSTRACT;
import static org.objectweb.asm.Opcodes.ACC_INTERFACE;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.V17;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Repurposed Structures 3.4.7 and Integrated Dungeons (1.16.5) read {@code SimpleReloadableResourceManager.namespacedPacks} through an {@code @Accessor}
 * when the server starts. The field is gone, so the accessor was removed and the read answered an empty map: the next line used a null manager.
 */
class PackMapAccessor1165Test {
    private static final String MANAGER = "net/minecraft/server/packs/resources/ReloadableResourceManager";

    @Test
    void theOldPackMapIsReadThroughTheHelperAndTheMixinLeaves() {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        c.name = "test/ResourceManagerAccessor";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "mod$getFallbacks", "()Ljava/util/Map;", null, null);
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        a.values = new ArrayList<>(List.of("value", "namespacedPacks"));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        c.methods.add(m);

        Mixin1201.Stats st = new Mixin1201.Stats();
        assertEquals(1, Mixin1201.standInRetypedAccessors(c, MANAGER, new Mc1201Hierarchy(), Mc1201Tables.forSource("1.16.5"), st));
        assertTrue(c.methods.isEmpty());
        String retyped = st.retypedAccessors.get("test/ResourceManagerAccessor.mod$getFallbacks()Ljava/util/Map;").toString();
        assertTrue(retyped.contains("Resources1165") && retyped.contains("namespacedPacks"), retyped);
        // the object the mod passes at server start is not a ReloadableResourceManager: the cast must be to the interface
        assertTrue(retyped.contains("target=net/minecraft/server/packs/resources/ResourceManager,"), retyped);
    }

    /** Passable Foliage's block state mixin calls Forge's {@code IForgeBlockState.getBlockState()} on itself; the soft link answered null. */
    @Test
    void theForgeBlockStateExtensionAnswersItself() {
        var call = Mc1201Tables.forSource("1.16.5").calls.get(
                "net/neoforged/neoforge/common/extensions/IBlockStateExtension.getBlockState()Lnet/minecraft/world/level/block/state/BlockState;");
        assertTrue(call != null && call.toString().contains("self"), String.valueOf(call));
    }
}
