package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_20_1.migrate.StageModelView1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A translated mod's listener of a render event that hands it the frame's pose stack ({@code RenderLivingEvent}, {@code RenderPlayerEvent},
 * {@code RenderLevelStageEvent}, {@code RenderHighlightEvent}, GUI events through their {@code GuiGraphics}...) that returns with pose entries still
 * pushed: the game's own renderer then ended the frame with "Pose stack not empty" (ATM 7 client run, after the entity pass). The entries the listener
 * left are popped and the mod and event named once. Client only: the caller asks on the client.
 * <p>
 * A {@code Pre} event with a {@code Post} beside it ({@code RenderGuiLayerEvent.Pre}/{@code Post}, {@code RenderLivingEvent.Pre}/{@code Post}...) is a
 * pair: Forge let a listener push in {@code Pre} and pop in {@code Post} (a minimap scales the layer it draws around). What the mod's {@code Pre}
 * listener leaves is kept, and its {@code Post} listener is balanced against the depth before {@code Pre}. Popping it after {@code Pre} made the
 * {@code Post} pop one entry too many, and a later frame found the stack empty (ATM 9 client run). The stack is measured by depth, never by the identity
 * of its top entry (renderers pool popped entries). A listener that pops below where it started is named once and left as it is; nothing here reads an
 * empty stack.
 */
public final class EventPoseGuard {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Render");
    private static final Map<Class<?>, Method> ACCESSORS = new ConcurrentHashMap<>();
    private static final Method NONE;
    private static final Set<String> LEAKED = ConcurrentHashMap.newKeySet();
    /** A pair's Post class for each Pre class (null: not a pair), and the depth each mod's Pre listener started from, per mod, pair and stack. */
    private static final Map<Class<?>, Optional<Class<?>>> POST_OF = new ConcurrentHashMap<>();
    private static final ThreadLocal<Map<String, Deque<Integer>>> OPEN_PRE = ThreadLocal.withInitial(HashMap::new);
    /** Pre events whose Post never came (a cancelled Pre) are forgotten past this many per mod and pair. */
    private static final int MAX_OPEN = 64;

    static {
        try {
            NONE = Object.class.getMethod("hashCode");
        } catch (NoSuchMethodException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private EventPoseGuard() {}

    /** The event's pose stack and its depth before the listener, or null when the event carries none (or an empty one). */
    public static Object[] before(Object event) {
        PoseStack pose = poseOf(event);
        if (pose == null) return null;
        int depth = depth(pose);
        if (depth <= 0) return null;
        // the listener may ask for the pose with the model view as it was up to 1.20.1
        if (event instanceof RenderLevelStageEvent stage) return StageModelView1201.enter(pose, depth, stage);
        return new Object[] {pose, depth};
    }

    /** Pops what the listener left above the depth {@link #before} saw (for a pair, what the mod's Pre and Post listeners left together). */
    public static void after(Object[] state, String modId, Object event) {
        if (state == null) return;
        if (state.length > 2) StageModelView1201.leave(state);
        PoseStack pose = (PoseStack) state[0];
        int start = (Integer) state[1];
        Class<?> type = event.getClass();
        if (postOf(type) != null) {
            // a Pre listener: what it leaves is the Post listener's to pop
            if (depth(pose) != start) {
                Deque<Integer> open = OPEN_PRE.get().computeIfAbsent(pairKey(modId, type, pose), k -> new ArrayDeque<>());
                if (open.size() >= MAX_OPEN) open.removeFirst();
                open.addLast(start);
            }
            return;
        }
        if (type.getSimpleName().equals("Post") && type.getEnclosingClass() != null) {
            Deque<Integer> open = OPEN_PRE.get().get(pairKey(modId, preOf(type), pose));
            if (open != null && !open.isEmpty()) start = open.removeLast();
        }
        int depth = depth(pose);
        if (depth == start) return;
        if (depth < start) {
            if (LEAKED.add(modId + " " + type.getName() + " under"))
                LOG.warn("Legacy Connector: {}'s listener of {} returned with {} pose entr{} fewer than it started with; left as it is (logged once)", modId,
                        type.getSimpleName(), start - depth, start - depth == 1 ? "y" : "ies");
            return;
        }
        int popped = 0;
        while (depth(pose) > start && depth(pose) > 1) {
            pose.popPose();
            popped++;
        }
        if (LEAKED.add(modId + " " + type.getName()))
            LOG.warn("Legacy Connector: {}'s listener of {} returned with {} pose entr{} still pushed; popped (logged once)", modId,
                    type.getSimpleName(), popped, popped == 1 ? "y" : "ies");
    }

    static int depth(PoseStack pose) {
        return pose.poseStack.size();
    }

    /** The Post class beside a Pre event class, or null. */
    static Class<?> postOf(Class<?> type) {
        return POST_OF.computeIfAbsent(type, t -> {
            Class<?> outer = t.getEnclosingClass();
            if (outer == null || !t.getSimpleName().equals("Pre")) return Optional.empty();
            for (Class<?> c : outer.getDeclaredClasses()) if (c.getSimpleName().equals("Post")) return Optional.of(c);
            return Optional.empty();
        }).orElse(null);
    }

    private static Class<?> preOf(Class<?> post) {
        for (Class<?> c : post.getEnclosingClass().getDeclaredClasses()) if (c.getSimpleName().equals("Pre")) return c;
        return post;
    }

    private static String pairKey(String modId, Class<?> pre, PoseStack pose) {
        return modId + " " + pre.getEnclosingClass().getName() + " " + System.identityHashCode(pose);
    }

    static PoseStack poseOf(Object event) {
        Method m = ACCESSORS.computeIfAbsent(event.getClass(), EventPoseGuard::accessor);
        if (m == NONE) return null;
        try {
            Object out = m.invoke(event);
            if (out instanceof PoseStack p) return p;
            if (out instanceof net.minecraft.client.gui.GuiGraphics g) return g.pose();
            return null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Method accessor(Class<?> type) {
        for (String name : new String[] {"getPoseStack", "getGuiGraphics"}) {
            try {
                Method m = Declared.publicMethod(type, name);
                Class<?> r = m.getReturnType();
                if (PoseStack.class.isAssignableFrom(r) || net.minecraft.client.gui.GuiGraphics.class.isAssignableFrom(r)) return m;
            } catch (NoSuchMethodException ignored) {
                // next
            }
        }
        return NONE;
    }
}
