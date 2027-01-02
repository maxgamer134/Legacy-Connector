package org.kylebeep.legacyconnector.loader.tools;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;

class MissingStandInMembersTest {
    private static final String EVENT = "legacyconnector/v1_20_1/x/Packet";
    private static final String SUB = EVENT + "$Sub";
    private static final String OPEN = "legacyconnector/v1_20_1/x/Open";

    private static ShimIndex shim() {
        var classes = new HashMap<String, ClassInfo>();
        var event = new ClassInfo(EVENT, "java/lang/Object", List.of(), 1);
        event.methods.put("getSource()Ljava/util/function/Supplier;", 1);
        classes.put(EVENT, event);
        classes.put(SUB, new ClassInfo(SUB, EVENT, List.of(), 1));
        // above it a class the index does not describe: it may have anything
        classes.put(OPEN, new ClassInfo(OPEN, "some/library/Base", List.of(), 1));
        return new ShimIndex(classes, Map.of());
    }

    private static boolean found(String owner, String name, String desc) {
        return MissingStandInMembers.found(shim(), owner, name, desc, false, new HashSet<>());
    }

    @Test
    void aMemberOfAnotherDescriptorIsMissingThroughASubclassToo() {
        assertTrue(found(SUB, "getSource", "()Ljava/util/function/Supplier;"));
        assertTrue(found(SUB, "hashCode", "()I"));
        assertFalse(found(SUB, "getSource", "()Ljava/lang/Object;"));
        assertTrue(found(OPEN, "anything", "()V"));
    }
}
