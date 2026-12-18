package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** MCP class names inside descriptors (Mixin {@code @At} targets, refmap values) are renamed like bare class names. */
class Mcp1165DescriptorNamesTest {
    private final Mcp1165Names names = new Mcp1165Names(
            Map.of("net/minecraft/entity/LivingEntity", "net/minecraft/world/entity/LivingEntity",
                    "net/minecraft/util/math/BlockPos", "net/minecraft/core/BlockPos",
                    "net/minecraft/world/World", "net/minecraft/world/level/Level"),
            Map.of("func_184210_p", "stopRiding"));

    @Test
    void atTargetDescriptorIsRenamed() {
        assertEquals("Lnet/minecraft/world/entity/LivingEntity;stopRiding()V",
                names.renameString("Lnet/minecraft/entity/LivingEntity;func_184210_p()V"));
    }

    @Test
    void parameterDescriptorsAfterPrimitivesAndArraysAreRenamed() {
        assertEquals("(ILnet/minecraft/core/BlockPos;[Lnet/minecraft/world/level/Level;Z)V",
                names.renameString("(ILnet/minecraft/util/math/BlockPos;[Lnet/minecraft/world/World;Z)V"));
        assertEquals("Lnet/minecraft/world/level/Level;", names.renameString("Lnet/minecraft/world/World;"));
        assertEquals("[[Lnet/minecraft/world/level/Level;", names.renameString("[[Lnet/minecraft/world/World;"));
    }

    @Test
    void bareAndDottedNamesStillRename() {
        assertEquals("net.minecraft.world.entity.LivingEntity", names.renameString("net.minecraft.entity.LivingEntity"));
        assertEquals("net/minecraft/core/BlockPos", names.renameString("net/minecraft/util/math/BlockPos"));
    }

    @Test
    void namesInsideOtherWordsAndPackagesStayAsTheyAre() {
        assertEquals("shadowLnet/minecraft/world/World;", names.renameString("shadowLnet/minecraft/world/World;"));
        assertEquals("a/Lnet/minecraft/world/World;", names.renameString("a/Lnet/minecraft/world/World;"));
        assertEquals("XYnet/minecraft/world/World", names.renameString("XYnet/minecraft/world/World"));
    }
}
