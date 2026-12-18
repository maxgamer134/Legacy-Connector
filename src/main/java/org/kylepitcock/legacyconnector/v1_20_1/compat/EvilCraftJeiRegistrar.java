package org.kylepitcock.legacyconnector.v1_20_1.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * EvilCraft (1.20.1) compat, isolated: the server sends the spirit furnace recipes to the client when a player logs in, and the client hands them to
 * {@code JEIEvilCraftConfig.SPIRIT_FURNACE_RECIPES_REGISTRAR}, which JEI's {@code registerRecipes} sets. On 1.21.1 those packets can be handled before JEI
 * has started; the registrar was still null and the handler threw (the recipes were lost for that session). Lists that arrive before JEI are kept here and
 * handed to the registrar as JEI sets it, inside its {@code registerRecipes}, where the registration takes them. Loader side:
 * {@code compat/EvilCraftJeiRegistrar1201}. Remove with both when EvilCraft is native.
 */
public final class EvilCraftJeiRegistrar {
    private static final List<Object> PENDING = new ArrayList<>();

    private EvilCraftJeiRegistrar() {}

    /** The registrar the client handler reads: JEI's, or one that keeps the list for JEI while JEI has not started. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Consumer orPending(Consumer registrar) {
        if (registrar != null) return registrar;
        return list -> {
            synchronized (PENDING) {
                PENDING.add(list);
            }
        };
    }

    /** JEI sets the registrar (in its registerRecipes): the lists that came first go to it now. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Consumer registered(Consumer registrar) {
        if (registrar == null) return null;
        List<Object> waiting;
        synchronized (PENDING) {
            waiting = new ArrayList<>(PENDING);
            PENDING.clear();
        }
        for (Object list : waiting) registrar.accept(list);
        return registrar;
    }
}
