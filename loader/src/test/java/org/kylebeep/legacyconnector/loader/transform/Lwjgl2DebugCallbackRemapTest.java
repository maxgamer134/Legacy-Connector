package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.McpMappings;

/** LWJGL 2 classes a 1.7.10 mod names go to the shim, the ones LWJGL 3 still has stay. */
class Lwjgl2DebugCallbackRemapTest {
    private static final LegacyRemapper REMAPPER = new LegacyRemapper(LegacyVersion.V1_7_10, McpMappings.forVersion(LegacyVersion.V1_7_10), null, null);

    @Test
    void debugCallbacksAndArbBufferObjectsAreRelocated() {
        for (String name : new String[] {"KHRDebug", "KHRDebugCallback", "KHRDebugCallback$Handler", "GL43", "ARBDebugOutput", "ARBDebugOutputCallback$Handler",
                "AMDDebugOutput", "AMDDebugOutputCallback", "ARBBufferObject"}) {
            assertTrue(REMAPPER.relocatedForVersion("org/lwjgl/opengl/" + name), name);
        }
    }

    @Test
    void the1122LaneHasThemToo() {
        LegacyRemapper r = new LegacyRemapper(LegacyVersion.V1_12_2, McpMappings.forVersion(LegacyVersion.V1_12_2), null, null);
        for (String name : new String[] {"KHRDebug", "ARBDebugOutputCallback$Handler", "AMDDebugOutput", "ARBBufferObject"}) {
            assertTrue(r.relocatedForVersion("org/lwjgl/opengl/" + name), name);
        }
        assertFalse(r.relocatedForVersion("org/lwjgl/opengl/ARBVertexBufferObject"));
    }

    @Test
    void classesOfLwjgl3Stay() {
        for (String name : new String[] {"GL20", "GLDebugMessageCallback"}) {
            assertFalse(REMAPPER.relocatedForVersion("org/lwjgl/opengl/" + name), name);
        }
    }

    /** The core profile has none of their fixed-function calls: a mod that reached the driver's would end the game. */
    @Test
    void fixedFunctionClassesAreRelocatedForEveryShimVersion() {
        for (LegacyVersion version : new LegacyVersion[] {LegacyVersion.V1_4_7, LegacyVersion.V1_5_2, LegacyVersion.V1_6_4, LegacyVersion.V1_7_10}) {
            LegacyRemapper r = new LegacyRemapper(version, McpMappings.forVersion(version), null, null);
            for (String name : new String[] {"GL12", "GL30", "GL13", "GL14", "ARBMultitexture", "ARBTransposeMatrix", "ARBVertexBufferObject", "ARBWindowPos", "EXTSecondaryColor", "EXTFogCoord",
                    "EXTCompiledVertexArray"}) {
                assertTrue(r.relocatedForVersion("org/lwjgl/opengl/" + name), version + " " + name);
            }
        }
    }
}
