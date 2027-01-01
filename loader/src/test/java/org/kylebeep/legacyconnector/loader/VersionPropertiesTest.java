package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/** FMLModContainer.bindMetadata: a mod's version is the annotation's, else that of version.properties, else that of mcmod.info. */
class VersionPropertiesTest {
    private static String version(String annotation, String... properties) {
        LegacyModDecl decl = new LegacyModDecl();
        decl.legacyId = "example";
        decl.version = annotation;
        Properties versions = properties.length == 0 ? null : new Properties();
        for (String line : properties) versions.setProperty(line.split("=")[0], line.split("=")[1]);
        LegacyJarInspector.applyVersionProperties(decl, versions);
        LegacyJarInspector.applyMcModInfo(decl, JsonParser.parseString("{\"modid\":\"example\",\"version\":\"7.1\"}").getAsJsonObject());
        return decl.version;
    }

    @Test
    void theFileComesBetweenTheAnnotationAndMcmodInfo() {
        assertEquals("3.3", version("", "example.version=3.3"));
        assertEquals("3.3", version(null, "example.version=3.3"));
        assertEquals("2.0", version("2.0", "example.version=3.3"));
    }

    @Test
    void withoutALineForTheModMcmodInfoCounts() {
        assertEquals("7.1", version("", "other.version=3.3"));
        assertEquals("7.1", version(""));
    }
}
