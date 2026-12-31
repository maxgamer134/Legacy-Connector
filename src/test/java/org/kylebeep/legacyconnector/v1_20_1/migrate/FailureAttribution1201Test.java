package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FailureAttribution1201Test {
    @Test
    void linkFailuresAreTheOnesAMissingApiExplains() {
        assertTrue(FailureAttribution1201.isLinkFailure(new NoSuchMethodError("a.B.c()V")));
        assertTrue(FailureAttribution1201.isLinkFailure(new RuntimeException("wrapped", new NoClassDefFoundError("a/B"))));
        assertTrue(FailureAttribution1201.isLinkFailure(new IllegalAccessError("private field")));
        assertTrue(FailureAttribution1201.isLinkFailure(new ClassNotFoundException("a.B")));
    }

    @Test
    void otherExceptionsAreNotLinkFailures() {
        assertFalse(FailureAttribution1201.isLinkFailure(new NullPointerException()));
        assertFalse(FailureAttribution1201.isLinkFailure(new IllegalStateException("x", new IllegalArgumentException("y"))));
        // a static initializer that threw: the exception inside decides, and so does the later "Could not initialize class"
        assertFalse(FailureAttribution1201.isLinkFailure(new ExceptionInInitializerError(new NullPointerException())));
        assertFalse(FailureAttribution1201.isLinkFailure(new NoClassDefFoundError("Could not initialize class a.B")));
        assertTrue(FailureAttribution1201.isLinkFailure(new ExceptionInInitializerError(new NoSuchFieldError("a.B.c"))));
        // the later one names the failure in words only (JDK 17 and up): a missing class then is one now
        NoClassDefFoundError later = new NoClassDefFoundError("Could not initialize class a.B");
        later.initCause(new ExceptionInInitializerError("Exception java.lang.NoClassDefFoundError: x/Y [in thread \"main\"]"));
        assertTrue(FailureAttribution1201.isLinkFailure(later));
        assertFalse(FailureAttribution1201.isLinkFailure(new ExceptionInInitializerError("Exception java.lang.NullPointerException: x [in thread \"main\"]")));
    }

    @Test
    void describeNamesTheInnermostCause() {
        assertEquals("missing member a.B.c()V", FailureAttribution1201.describe(new RuntimeException(new NoSuchMethodError("a/B.c()V"))));
        assertEquals("NullPointerException: boom", FailureAttribution1201.describe(new IllegalStateException("outer", new NullPointerException("boom"))));
    }

    private static StackTraceElement frame(String module, String cls) {
        return new StackTraceElement("TRANSFORMER", module, "1", cls, "m", "F.java", 1);
    }

    private static <T extends Throwable> T raisedAt(T t, StackTraceElement... frames) {
        t.setStackTrace(frames);
        return t;
    }

    /** In tests the translated mod is the frame's module named legacymod (the game's mod list is not there). */
    private static final java.util.function.Function<StackTraceElement, String> MODULE_OWNER = f -> "legacymod".equals(f.getModuleName()) ? "legacymod" : null;

    /** ModernFix logs new Exception() where a renderer layer is added off the render thread (Nature's Aura's setup): the mod's call went on. */
    @Test
    void aStackMarkerAnotherModLoggedIsNotTheLegacyModsFailure() {
        StackTraceElement renderer = frame("minecraft", "net.minecraft.client.renderer.entity.LivingEntityRenderer");
        StackTraceElement legacy = frame("legacymod", "legacy.mod.ClientProxy");
        assertTrue(FailureAttribution1201.isStackMarker(raisedAt(new Exception(), renderer, legacy), "legacymod", MODULE_OWNER));
        // the mod's own bare exception, a message, a cause or another type: a failure
        assertFalse(FailureAttribution1201.isStackMarker(raisedAt(new Exception(), legacy, renderer), "legacymod", MODULE_OWNER));
        assertFalse(FailureAttribution1201.isStackMarker(raisedAt(new Exception("bad"), renderer, legacy), "legacymod", MODULE_OWNER));
        assertFalse(FailureAttribution1201.isStackMarker(raisedAt(new Exception(new IllegalStateException()), renderer, legacy), "legacymod", MODULE_OWNER));
        assertFalse(FailureAttribution1201.isStackMarker(raisedAt(new NullPointerException(), renderer, legacy), "legacymod", MODULE_OWNER));
    }

    /**
     * A native mod's optional compat looks a member of another mod up by name and logs the failure itself: the legacy mod whose code was running further
     * down the stack (it first touched the class with that compat) is not blamed. A missing implementation, or a lookup by Minecraft code, still counts.
     */
    @Test
    void aNativeModsOwnFailedLookupIsNotTheLegacyModsMissingApi() {
        StackTraceElement jdk = new StackTraceElement("java.lang.invoke.MemberName$Factory", "resolve", null, 1);
        StackTraceElement iris = frame("iris", "net.example.shadows.ShadowRenderer");
        StackTraceElement legacy = frame("legacymod", "legacy.mod.SkyRenderer");
        Throwable lookup = raisedAt(new NoSuchMethodException("no such method"), jdk, iris, legacy);
        lookup.initCause(raisedAt(new NoSuchMethodError("x.Y.z()V"), jdk, jdk, iris, legacy));
        assertTrue(FailureAttribution1201.lookupFailedInNativeMod(lookup));
        assertFalse(FailureAttribution1201.lookupFailedInNativeMod(raisedAt(new NoSuchMethodError("x"), frame("minecraft", "net.minecraft.A"), legacy)));
        assertFalse(FailureAttribution1201.lookupFailedInNativeMod(raisedAt(new AbstractMethodError("x"), iris, legacy)));
    }

    /** One item that became a stand-in on a dedicated server: the message names it, and speaks of the next launch only when the quarantine list is on. */
    @Test
    void aStandInIsNamedAndTheNextLaunchOnlyWithQuarantine() {
        String entry = FailureAttribution1201.standInEntry("Legacy Connector: minecraft:item entry amod:helmet " + FailureAttribution1201.STAND_IN + ": x");
        assertEquals("item amod:helmet", entry);
        assertNull(FailureAttribution1201.standInEntry("Failed to start the minecraft server"));
        assertNull(FailureAttribution1201.standInEntry(null));
        String off = FailureAttribution1201.clientClassMessage("1.20.1", "amod", entry, "loading it needs the client class a.B", false);
        String on = FailureAttribution1201.clientClassMessage("1.20.1", "amod", entry, "loading it needs the client class a.B", true);
        assertTrue(off.contains("item amod:helmet") && on.contains("item amod:helmet"));
        assertFalse(off.contains("next launch") || off.contains("client-only") || off.contains("quarantine"), off);
        assertTrue(on.contains("quarantine.enabled is on") && on.contains("next launch"), on);
        // a mod that failed as a whole: no entry to name, the same rule for the next launch
        assertFalse(FailureAttribution1201.clientClassMessage("1.20.1", "amod", null, "r", false).contains("next launch"));
        assertTrue(FailureAttribution1201.clientClassMessage("1.20.1", "amod", null, "r", true).contains("next launch"));
    }

    @Test
    void aMissingApiSpeaksOfTheNextLaunchOnlyWithQuarantine() {
        String off = FailureAttribution1201.cannotRunMessage("1.20.1", "amod", "missing class a.B", "loading", "c", false);
        String on = FailureAttribution1201.cannotRunMessage("1.20.1", "amod", "missing class a.B", "loading", "c", true);
        assertTrue(off.startsWith("Legacy 1.20.1 mod 'amod' cannot run here: missing class a.B during loading (c)."), off);
        assertFalse(off.contains("next launch"), off);
        assertTrue(on.contains("quarantine.enabled is on") && on.contains("next launch"), on);
    }

    /** A client class refused on a dedicated server makes the mod client-only when the loader reports that the mod did not load. */
    @Test
    void aModTheLoaderCouldNotLoadIsClientOnly() {
        assertTrue(FailureAttribution1201.stopsTheMod("net.neoforged.fml.javafmlmod.FMLModContainer", false, "Failed to create mod instance. ModID: m, class m.M"));
        assertTrue(FailureAttribution1201.stopsTheMod("net.neoforged.fml.ModContainer", false, "Caught exception during event FMLCommonSetupEvent dispatch for modid m"));
        assertTrue(FailureAttribution1201.stopsTheMod("net.minecraft.server.Main", true, "Failed to start the minecraft server"));
        assertTrue(FailureAttribution1201.stopsTheMod(null, false, "Failed to start the minecraft server"));
    }

    /** Single registry entries that got a stand-in, a handler the layer contained, or a part the mod itself gave up: the mod is loaded and stays. */
    @Test
    void aModWithSingleFailedPartsIsNotClientOnly() {
        assertFalse(FailureAttribution1201.stopsTheMod("LegacyConnector/Registry", false,
                "Legacy Connector: minecraft:item entry m:hood could not be created on 1.21.1, a plain stand-in keeps its id so the rest of the mod loads: java.lang"
                        + ".RuntimeException: Attempted to load class net/minecraft/client/model/HumanoidModel for invalid dist DEDICATED_SERVER"));
        assertFalse(FailureAttribution1201.stopsTheMod("LegacyConnector/LoadGuard", false, "Legacy 1.20.1 mod m threw in its FMLCommonSetupEvent handler; the failure is contained"));
        assertFalse(FailureAttribution1201.stopsTheMod("m.compat.Integrations", false, "Optional integration not available"));
        assertFalse(FailureAttribution1201.stopsTheMod(null, false, null));
    }

    @Test
    void noTranslatedModOnTheStackBlamesNobody() {
        // frames of this test run on the app class loader, not FML's TRANSFORMER: no mod is named (a native mod is not either, see ModOwners1201)
        assertNull(ModOwners1201.of(new NullPointerException()));
    }

    /** FML wraps what a mod's listener threw in a ModLoadingException, as the cause of its issue: the missing API behind it is still a missing API. */
    @Test
    void aMissingApiInsideFmlsWrapperIsALinkFailure() {
        NoClassDefFoundError gone = new NoClassDefFoundError("a/B");
        var wrapped = new net.neoforged.fml.ModLoadingException(
                net.neoforged.fml.ModLoadingIssue.error("fml.modloadingissue.errorduringevent", "RegisterEvent").withCause(gone));
        assertTrue(FailureAttribution1201.isLinkFailure(wrapped));
        assertTrue(FailureAttribution1201.isLinkFailure(new RuntimeException("outer", wrapped)));
        var other = new net.neoforged.fml.ModLoadingException(
                net.neoforged.fml.ModLoadingIssue.error("fml.modloadingissue.errorduringevent", "RegisterEvent").withCause(new NullPointerException()));
        assertFalse(FailureAttribution1201.isLinkFailure(other));
    }
}
