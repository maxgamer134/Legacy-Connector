package org.kylebeep.legacyconnector.core.worldgen;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * What one hosted version's population of one chunk has sent so far. The old game sent its terrain events in one fixed order while it made the chunk. The game's
 * features are made first now and ask in the order they stand in the biome, the rest goes out when they stand. So a version writes its order down once, as a
 * method that walks through all steps, and that method runs with either view: the early one ({@link #early}) sends what stood before a question a feature is
 * about to ask, the whole one sends what is left. Every step goes out once, whoever comes first, and both draw from one random.
 */
public final class EventOrder {
    /** The steps that are no question with an answer; the questions are the version's own event types. */
    public enum Step {
        PRE, LAKE, LAVA_LAKE, POPULATED, DECORATE_PRE, ORE_PRE, ORE_POST,
        /** 1.12.2's mesa asked for gold a second time, for the veins it has more of. */
        MORE_GOLD
    }

    private static final class State {
        final Map<Object, Boolean> sent = new HashMap<>();
        /** Names of what went out before the game was closed ({@link #name}). */
        final Set<String> names = new HashSet<>();
        Predicate<Object> elsewhere = step -> false;
        Random random;
    }

    private final State state;
    /** The steps this view may send; null for all. */
    private final Predicate<Object> only;

    public EventOrder() {
        this(new State(), null);
    }

    private EventOrder(State state, Predicate<Object> only) {
        this.state = state;
        this.only = only;
    }

    /** One that leaves out what went out elsewhere. */
    public static EventOrder without(Predicate<Object> sent) {
        EventOrder out = new EventOrder();
        out.state.elsewhere = sent;
        return out;
    }

    /** The view for a question that comes early: it sends the {@code steps} only. */
    public EventOrder early(Predicate<Object> steps) {
        return new EventOrder(state, steps);
    }

    /** Whether this is the pass that sends all that is left. */
    public boolean whole() {
        return only == null;
    }

    /** Whether the step is to be sent now; it counts as sent from here on, also when a handler fails or comes back here. */
    public boolean due(Object step) {
        if (only != null && !only.test(step) || sent(step)) return false;
        state.sent.put(step, false);
        return true;
    }

    /** Asks a question that is due. */
    public void ask(Object question, BooleanSupplier allowed) {
        if (due(question)) answer(question, !allowed.getAsBoolean());
    }

    void answer(Object question, boolean denied) {
        state.sent.put(question, denied);
    }

    boolean sent(Object step) {
        return state.sent.containsKey(step) || state.elsewhere.test(step) || !state.names.isEmpty() && state.names.contains(name(step));
    }

    /** Whether a mod denied the question; null when it was not asked. */
    Boolean denied(Object question) {
        Boolean denied = state.sent.get(question);
        return denied != null ? denied : sent(question) ? Boolean.FALSE : null;
    }

    /** The random of the chunk's population, which goes on where the last step left it. */
    public Random random(Supplier<Random> first) {
        if (state.random == null) state.random = first.get();
        return state.random;
    }

    /** What went out, for a chunk that is saved before its population is done. */
    List<String> names() {
        Set<String> out = new java.util.TreeSet<>(state.names);
        for (Object step : state.sent.keySet()) out.add(name(step));
        return List.copyOf(out);
    }

    void restore(String name) {
        state.names.add(name);
    }

    /** Two events have a type of the same name ({@code ICE}), so the event is named too. */
    private static String name(Object step) {
        if (!(step instanceof Enum<?> e)) return step.toString();
        Class<?> type = e.getDeclaringClass(), event = type.getDeclaringClass();
        return (event == null ? type : event).getSimpleName() + "." + e.name();
    }
}
