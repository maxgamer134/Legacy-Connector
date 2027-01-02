package org.kylebeep.legacyconnector.core.degraded;

/** A modern block, item, entity, block entity, menu or screen that stands for a mod's object: {@link Gaps} judges the mod's class, not the host's. */
public interface GapSubject {
    /** The mod's object, or null when there is none (yet). Must not create anything. */
    Object gapSubject();

    /** The class whose methods the game should reach when something is done to {@code modern}. */
    static Class<?> classOf(Object modern) {
        try {
            Object own = modern instanceof GapSubject s ? s.gapSubject() : null;
            return own != null ? own.getClass() : modern.getClass();
        } catch (Throwable e) {
            Gaps.failed(e);
            return modern.getClass();
        }
    }
}
