package org.kylebeep.legacyconnector.v1_14_4.curios;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Curios 1.x's {@code CurioIMCMessage}: a 1.14 or 1.15 mod sends one ({@code register_type}, {@code modify_type}) to ask for a slot. Curios 9 asks every such
 * message for its payload and passes over what is not its own {@code SlotTypeMessage}, so the payload notes itself here and
 * {@code CuriosSlots1201} writes the slot's data files. The slot is read when the data is, after the mod has set the size.
 */
public final class CurioImc1144 {
    private static final Map<String, CurioImc1144> SENT = new ConcurrentHashMap<>();

    private final String identifier;
    private int size = 1;
    private boolean enabled = true;
    private boolean hidden;

    public CurioImc1144(String identifier) {
        this.identifier = identifier;
        SENT.merge(identifier, this, (old, now) -> {
            now.size = Math.max(old.size, now.size);
            return now;
        });
    }

    /** The slots asked for, each with the size its messages wanted. */
    public static Map<String, Integer> slots() {
        Map<String, Integer> out = new java.util.TreeMap<>();
        SENT.values().forEach(m -> {
            if (m.enabled) out.put(m.identifier, m.size);
        });
        return out;
    }

    public String getIdentifier() {
        return identifier;
    }

    public int getSize() {
        return size;
    }

    public CurioImc1144 setSize(int size) {
        this.size = Math.max(1, size);
        return this;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** A slot that is not enabled is one no player has until a mod unlocks it. */
    public CurioImc1144 setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public boolean isHidden() {
        return hidden;
    }

    public CurioImc1144 setHidden(boolean hidden) {
        this.hidden = hidden;
        return this;
    }
}
