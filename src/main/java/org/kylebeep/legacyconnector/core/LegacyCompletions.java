package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Which of a legacy command's tab completions are offered. 1.7.10 and 1.12.2 asked for them only when Tab was pressed; Brigadier shows them
 * while typing, so answers that never fitted the typed word (a command whose {@code setphase 10 } answers with its subcommands
 * again) are now in plain sight.
 */
public final class LegacyCompletions {
    private LegacyCompletions() {}

    /**
     * @param completions what the command answered for {@code args}
     * @param first what it answers for its first word, still empty; asked only when that word is one of {@code completions}
     * @param sender the sender's name: a list with it is a player list, which may repeat in any position
     */
    public static List<String> fitting(List<?> completions, String[] args, Supplier<? extends List<?>> first, String sender) {
        if (completions == null || completions.isEmpty()) return List.of();
        List<String> all = new ArrayList<>();
        for (Object o : completions) if (o != null) all.add(String.valueOf(o));
        // the subcommands again, after a subcommand: the command ignores which word is being typed
        if (args.length > 1 && all.stream().anyMatch(args[0]::equalsIgnoreCase) && !all.contains(sender) && completions.equals(first.get())) return List.of();
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        var out = new LinkedHashSet<String>();
        for (String s : all) {
            String c = s.toLowerCase(Locale.ROOT);
            // a registry name also completes from its path, as in CommandBase.getListOfStringsMatchingLastWord
            if (c.startsWith(last) || c.startsWith(last, c.indexOf(':') + 1)) out.add(s);
        }
        return List.copyOf(out);
    }
}
