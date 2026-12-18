package org.kylepitcock.legacyconnector.loader.transform;

import org.objectweb.asm.ClassReader;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * 1.20.1's {@code MapDecoration} was an open class; for legacy code it is the layer's {@code LegacyMapDecoration} (mc-classes). The runtime registers a
 * 1.21.1 map decoration type per subclass so a record still names its class; this lists the translated jar's subclasses ({@link #RESOURCE}, one binary
 * class name per line). Super classes outside the jar other than the stand-in are not followed (a subclass of another mod's subclass is missed).
 */
public final class MapDecorations1201 {
    public static final String RESOURCE = "META-INF/legacyconnector/map-decorations.txt";
    static final String STAND_IN = "net/minecraft/world/level/saveddata/maps/MapDecoration";

    private MapDecorations1201() {}

    /** The list for the translated classes, or null when the jar has no subclass. */
    public static byte[] scan(Collection<byte[]> classes) {
        Map<String, String> supers = new HashMap<>();
        for (byte[] bytes : classes) {
            try {
                ClassReader r = new ClassReader(bytes);
                supers.put(r.getClassName(), r.getSuperName());
            } catch (RuntimeException e) {
                // an unreadable class has no answer
            }
        }
        TreeSet<String> out = new TreeSet<>();
        for (String c : supers.keySet()) {
            String s = supers.get(c);
            for (int depth = 0; s != null && depth < 32; depth++) {
                if (s.equals(STAND_IN)) {
                    out.add(c.replace('/', '.'));
                    break;
                }
                s = supers.get(s);
            }
        }
        if (out.isEmpty()) return null;
        return (String.join("\n", out) + "\n").getBytes(StandardCharsets.UTF_8);
    }
}
