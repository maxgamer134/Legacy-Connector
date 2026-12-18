package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** A failure in a mixin handler merged into a game class is the mixin's mod, not the host's (the runner leaves that mod out). */
class ModOwners1201Test {
    @Test
    void mergedLambdaNamesTheMod() {
        assertEquals("hexcasting", ModOwners1201.mixinModCandidate("mde6cfe6$hexcasting$lambda$onLoadResources$0$2"));
    }

    @Test
    void injectorHandlersNameTheMod() {
        assertEquals("create", ModOwners1201.mixinModCandidate("handler$zza00f$create$onTick"));
        assertEquals("some_mod", ModOwners1201.mixinModCandidate("wrapOperation$bcd012$some_mod$wrap"));
        assertEquals("moonlight", ModOwners1201.mixinModCandidate("redirect$fab123$moonlight$getStack"));
    }

    @Test
    void ordinaryNamesAreNotHandlers() {
        assertNull(ModOwners1201.mixinModCandidate("loadResources"));
        assertNull(ModOwners1201.mixinModCandidate("lambda$loadResources$3"));
        assertNull(ModOwners1201.mixinModCandidate("access$000"));
        assertNull(ModOwners1201.mixinModCandidate("mcc$get$functions"));
        assertNull(ModOwners1201.mixinModCandidate(null));
    }

    @Test
    void unloadedIdsAreNotAttributed() {
        // no mod list in a unit test: the checked form answers null rather than a guess
        assertNull(ModOwners1201.ofMixinMethod("mde6cfe6$hexcasting$lambda$onLoadResources$0$2"));
    }

    @Test void aNativeModsMixinIsNotATranslatedMod() {
        // HBM's NeoForge mixin merged into ChunkGenerator while a 1.12.2 world generator failed: not a translated mod's code
        assertNull(ModOwners1201.ofMixinMethod("wrapOperation$fgd000$hbm$impactDecoration", id -> false));
        assertEquals("create", ModOwners1201.ofMixinMethod("handler$zza00f$create$onTick", "create"::equals));
    }

    @Test
    void stackFrameFallbackRecognizesTranslatedMixin() {
        var frame = new StackTraceElement("TRANSFORMER", "minecraft", "1.0", "net.minecraft.client.Minecraft",
                "wrapOperation$bcd012$somemod$reload", "Minecraft.java", 1);
        assertEquals("somemod", ModOwners1201.ofMixinMethod(frame.getMethodName(), "somemod"::equals));
    }
}
