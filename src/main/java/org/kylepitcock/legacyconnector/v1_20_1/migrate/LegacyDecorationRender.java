package org.kylepitcock.legacyconnector.v1_20_1.migrate;

/**
 * Forge 1.20.1's {@code MapDecoration.render(int index)}, put back on 1.21.1's record ({@code MapDecoration1201Mixin}): a mod's subclass draws itself
 * and answers true, or answers false for the icon of its type. {@link MapDecorations1201} asks it from a NeoForge map decoration renderer.
 */
public interface LegacyDecorationRender {
    boolean render(int index);
}
