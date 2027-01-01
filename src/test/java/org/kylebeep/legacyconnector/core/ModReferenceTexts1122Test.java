package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.TimeValues;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.DefaultArtifactVersion;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.VersionParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What a mod writes about other mods: version texts FML refused, ids in upper case. And values of an animation that hold no number. */
class ModReferenceTexts1122Test {
    @TempDir
    static java.nio.file.Path gameDir;

    private List<LegacyModRecord> mods;
    private List<LegacyModRecord> before;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void emptyGame() throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
        org.kylebeep.legacyconnector.GameForTests.boot(); // the parser asks which side it runs on
        var field = LegacyMods.class.getDeclaredField("MODS");
        field.setAccessible(true);
        mods = (List<LegacyModRecord>) field.get(null);
        before = new ArrayList<>(mods);
        mods.clear();
    }

    @AfterEach
    void restore() {
        mods.clear();
        mods.addAll(before);
        ModOrderForTests.forget();
    }

    private static LegacyModRecord madeFor(String source) {
        var meta = new JsonObject();
        meta.addProperty("modernId", "some");
        meta.addProperty("sourceVersion", source);
        return new LegacyModRecord("1.12.2", "some", "example.Main", null, null, meta);
    }

    private static boolean holds(String reference, String id) {
        return VersionParser.parseVersionReference(reference).containsVersion(new DefaultArtifactVersion(id, "2"));
    }

    @Test
    void idsAreComparedAsWritten() {
        assertTrue(holds("ic2@[1,3)", "ic2"));
        assertFalse(holds("IC2@[1,3)", "ic2"));
        mods.add(madeFor("1.11.2"));
        assertFalse(holds("IC2@[1,3)", "ic2"));
    }

    @Test
    void besideAnOlderJarInAnyCase() {
        for (String source : List.of("1.8.9", "1.9.4", "1.10.2")) {
            mods.clear();
            mods.add(madeFor(source));
            assertTrue(holds("IC2@[1,3)", "ic2"), source);
            assertFalse(holds("IC2@[3,4)", "ic2"), source);
            assertFalse(holds("IC2@[1,3)", "other"), source);
        }
    }

    @Test
    void aVersionThatCannotBeReadIsLeftOut1122() {
        var md = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata();
        md.modId = "some";
        String text = "required-after:a@[1,2);after:b@1@2;after:c@[1,2;before:d";
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.MetadataCollection.mcc$bindDependencies(md, text, true);
        assertEquals("[a@[1,2)]", legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata.mcc$get$requiredMods(md).toString());
        assertEquals("[a@[1,2)]", md.dependencies.toString());
        assertEquals("[d]", md.dependants.toString());
        // a mod that reads such a string itself is told
        var parser = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.DependencyParser("some",
                legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT);
        assertThrows(RuntimeException.class, () -> parser.parseDependencies(text));
    }

    @Test
    void aVersionThatCannotBeReadIsLeftOut1710() {
        var md = new legacyconnector.v1_7_10.cpw.mods.fml.common.ModMetadata();
        md.modId = "some";
        String text = "required-after:a@[1,2);after:b@1@2;after:c@[1,2;before:d";
        legacyconnector.v1_7_10.cpw.mods.fml.common.MetadataCollection.mcc$bindDependencies(md, text, true);
        assertEquals("[a@[1,2)]", md.requiredMods.toString());
        assertEquals("[a@[1,2)]", md.dependencies.toString());
        assertEquals("[d]", md.dependants.toString());
        assertThrows(RuntimeException.class, () -> legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance()
                .computeDependencies(text, new java.util.HashSet<>(), new ArrayList<>(), new ArrayList<>()));
    }

    /** NaN is not equal to NaN, yet the value is itself. */
    @Test
    void aValueOfAnAnimationEqualsItself() {
        var none = new TimeValues.ConstValue(Float.NaN);
        var changing = new TimeValues.VariableValue(Float.NaN);
        assertTrue(none.equals(none));
        assertTrue(changing.equals(changing));
        assertFalse(none.equals(new TimeValues.ConstValue(Float.NaN)));
        assertFalse(changing.equals(new TimeValues.VariableValue(Float.NaN)));
    }

    @Test
    void madeUpValuesAreEqualByTheirParts() {
        var two = new TimeValues.ConstValue(2);
        var three = new TimeValues.ConstValue(3);
        assertEquals(new TimeValues.CompositionValue(two, three), new TimeValues.CompositionValue(new TimeValues.ConstValue(2), three));
        assertNotEquals(new TimeValues.CompositionValue(two, three), new TimeValues.CompositionValue(three, two));
        assertEquals(new TimeValues.SimpleExprValue("+", ImmutableList.of(two)), new TimeValues.SimpleExprValue("+", ImmutableList.of(new TimeValues.ConstValue(2))));
        assertNotEquals(new TimeValues.SimpleExprValue("+", ImmutableList.of(two)), new TimeValues.SimpleExprValue("-", ImmutableList.of(two)));
        var known = ImmutableMap.<String, legacyconnector.v1_12_2.net.minecraftforge.common.animation.ITimeValue>of("a", two, "b", new TimeValues.ConstValue(2), "c", three);
        assertEquals(new TimeValues.ParameterValue("a", known::get), new TimeValues.ParameterValue("b", known::get));
        assertNotEquals(new TimeValues.ParameterValue("a", known::get), new TimeValues.ParameterValue("c", known::get));
        assertEquals(two.hashCode(), new TimeValues.ParameterValue("a", known::get).hashCode());
    }
}
