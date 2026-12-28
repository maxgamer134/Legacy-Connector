package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.Arrays;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.Test;

/** A legacy mod walking {@code Registry}'s fields for the registry keys (KubeJS's registry type wrappers) finds the keys 1.19.3 moved out. */
class MovedRegistryFieldsTest {

    @Test
    void registrysDeclaredFieldsCarryTheMovedKeysWithTheirGenericTypes() throws Exception {
        Field[] fields = ReflectionCompat.getDeclaredFields(Registry.class);
        Field entityTypes = Arrays.stream(fields).filter(f -> ResourceKey.class.equals(f.getType()) && Modifier.isStatic(f.getModifiers())
                && f.getGenericType() instanceof ParameterizedType p && p.getActualTypeArguments()[0] instanceof ParameterizedType reg
                && reg.getActualTypeArguments()[0] instanceof ParameterizedType et && et.getRawType() == EntityType.class).findFirst().orElseThrow();
        assertTrue(((ResourceKey<?>) entityTypes.get(null)).identifier().getPath().equals("entity_type"));
        assertTrue(Arrays.stream(ReflectionCompat.getFields(Registry.class)).anyMatch(f -> f.equals(entityTypes)), "getFields lists them too");
        // the forward pipeline's rewrite of the calls (forge-call-rewrites.tsv) answers the same
        assertTrue(Arrays.asList(legacyconnector.v1_20_1.Early1201.classGetDeclaredFields(Registry.class)).contains(entityTypes));
        assertTrue(Arrays.asList(legacyconnector.v1_20_1.Early1201.classGetFields(Registry.class)).contains(entityTypes));
    }

    @Test
    void otherClassesAreLeftAlone() {
        Field[] own = String.class.getDeclaredFields();
        assertEquals(own.length, ReflectionCompat.getDeclaredFields(String.class).length);
        Field[] none = new Field[0];
        assertSame(none, ReflectionCompat.withMovedRegistryFields(Runnable.class, none));
    }
}
