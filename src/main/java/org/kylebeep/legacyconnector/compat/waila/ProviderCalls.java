package org.kylebeep.legacyconnector.compat.waila;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.slf4j.LoggerFactory;

/** Asks one mod's Waila provider at a time, as Waila's {@code MetaDataProvider} did. Names no class of the client or of Jade: a server asks for data too. */
public final class ProviderCalls {
    /** What Waila wrote for a provider that failed. */
    public static final String ERROR = "<ERROR>";

    private static final Set<Class<?>> FAILED = ConcurrentHashMap.newKeySet();

    private ProviderCalls() {}

    /** One provider's turn with the list. One that throws costs its own lines only, and is named in the log once. */
    public static List<String> ask(List<String> tip, Object provider, UnaryOperator<List<String>> question) {
        try {
            List<String> out = question.apply(tip);
            return out == null ? tip : out;
        } catch (RuntimeException | LinkageError e) {
            failed(provider, e);
            List<String> out = tip;
            try {
                out.add(ERROR);
            } catch (UnsupportedOperationException fixed) {
                out = new ArrayList<>(tip);
                out.add(ERROR);
            }
            return out;
        }
    }

    /** One provider's answer that is no list; {@code otherwise} for one that throws. */
    public static <T> T ask(Object provider, T otherwise, Supplier<T> question) {
        try {
            return question.get();
        } catch (RuntimeException | LinkageError e) {
            failed(provider, e);
            return otherwise;
        }
    }

    /** Names a failed provider in the log, once. */
    public static void failed(Object provider, Throwable e) {
        if (FAILED.add(provider.getClass()))
            LoggerFactory.getLogger("LegacyConnector/Waila").warn("Waila provider {} failed: {}", provider.getClass().getName(), e.toString(), e);
    }
}
