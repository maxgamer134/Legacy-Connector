package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.ArrayDeque;
import java.util.Queue;

/** What {@code laterpost.LaterPostMixin} put off. */
public final class LaterPosts {
    public static final Queue<Runnable> WAITING = new ArrayDeque<>();

    private LaterPosts() {}
}
