package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.kylepitcock.legacyconnector.loader.shim.ClassInfo;

/**
 * A library class that a forward table renames onto a JDK class (Architectury 4's {@code RegistryEntry} becomes {@code java/lang/Object}) is no peer: as one it
 * named itself as its own super class. The 1.18.2 gap survey hung in the peer walk, and the call rows keyed on {@code java/lang/Object} matched nothing.
 */
class PeerClassesJdkTest {
    private static ClassInfo info(String name, String superName) {
        return new ClassInfo(name, superName, List.of(), 0x0001);
    }

    @Test
    void classRenamedOntoAJdkClassIsNoPeer() {
        PeerClasses set = new PeerClasses();
        set.add(List.of(info("java/lang/Object", "java/lang/Object"), info("dev/lib/Thing", "java/lang/Object")));
        assertFalse(set.classes().containsKey("java/lang/Object"));
        assertTrue(set.classes().containsKey("dev/lib/Thing"));
    }

    @Test
    @Timeout(10)
    void peerWalksEndOnASelfLoop() {
        // even with such a peer in the map (an older cache, another source), the walks end
        Mc1201Hierarchy h = new Mc1201Hierarchy().peers(Map.of(
                "java/lang/Object", info("java/lang/Object", "java/lang/Object"),
                "mod/Peer", info("mod/Peer", "java/lang/Object")));
        assertFalse(h.declaredByModOrPeer("mod/Peer", "field", "I"));
        assertFalse(h.inheritsEntityData("mod/Peer", "field", "I"));
    }

    @Test
    void objectStaysTheLastAncestor() {
        Mc1201Hierarchy h = new Mc1201Hierarchy().peers(Map.of("mod/Peer", info("mod/Peer", "java/lang/Object")));
        List<String> ancestors = h.minecraftAncestors("mod/Peer");
        assertEquals("java/lang/Object", ancestors.get(ancestors.size() - 1), "the java/lang/Object call rows reach a peer's calls");
    }
}
