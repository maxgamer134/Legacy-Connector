package org.kylebeep.legacyconnector.core.save;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** The steps from every earlier number to {@link #target}. A chain with a {@link #problems problem} changes no world. */
public final class SaveChain {
    public final int target;
    private final Map<Integer, SaveStep> steps = new TreeMap<>();
    private final List<String> problems = new ArrayList<>();

    public SaveChain(int target, List<SaveStep> all) {
        this.target = target;
        Set<String> ids = new HashSet<>();
        if (target < 0) problems.add("the number " + target + " is below 0");
        for (SaveStep step : all) {
            String name = step.id() + " (" + step.from() + " -> " + step.to() + ")";
            if (step.id() == null || !step.id().matches("[a-z0-9-]+")) problems.add(name + " has no proper name");
            else if (!ids.add(step.id())) problems.add("two steps are called " + step.id());
            if (step.work() == null) problems.add(name + " does nothing");
            if (step.from() < 0) problems.add(name + " starts below 0");
            if (step.to() <= step.from()) problems.add(name + " does not lead forward");
            if (step.to() > target) problems.add(name + " leads past " + target);
            SaveStep other = steps.putIfAbsent(step.from(), step);
            if (other != null) problems.add((other.to() == step.to() ? "double: " : "conflict: ") + other.id() + " and " + step.id() + " both start at " + step.from());
        }
        // a world can have any number up to today's, so each needs a way on, not only those another step leads to
        for (int from = 0; from < target; from++) if (!steps.containsKey(from)) problems.add("gap: no step starts at " + from);
    }

    public List<String> problems() {
        return List.copyOf(problems);
    }

    /** The steps for data in the form of {@code from}, in their order; none for today's. */
    public List<SaveStep> path(int from) {
        if (from == target) return List.of(); // also when the steps do not fit together: this world needs none
        if (!problems.isEmpty()) throw new IllegalStateException("the steps do not fit together: " + String.join("; ", problems));
        if (from < 0 || from > target) throw new IllegalArgumentException("no steps from " + from + " to " + target);
        List<SaveStep> out = new ArrayList<>();
        for (int at = from; at < target; at = steps.get(at).to()) out.add(steps.get(at));
        return out;
    }
}
