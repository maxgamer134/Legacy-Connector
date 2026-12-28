package org.kylebeep.legacyconnector.compat.forestry.housing;

import com.google.common.collect.ImmutableSet;
import forestry.api.IForestryApi;
import forestry.api.core.IError;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.forestry.api.core.IErrorLogic;
import legacyconnector.v1_7_10.forestry.api.core.IErrorState;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.compat.forestry.base.IErrorLogicBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IErrorStateBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IErrorStateRegistryBase;

/**
 * Error states: modern Forestry's errors appear to legacy code as error states named like Forestry 4.x's ({@code forestry:no_queen} is
 * {@code Forestry:noQueen}); states a legacy mod registers live only on the legacy side (modern errors are fixed before legacy mods load).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class Errors {
    private Errors() {}

    private static final Map<Identifier, ModernState> BY_MODERN = new ConcurrentHashMap<>();
    /** Legacy-only states get ids above modern Forestry's. */
    private static final short LEGACY_ID_BASE = 1000;

    /** A modern error as a legacy error state. */
    public static final class ModernState extends IErrorStateBase {
        final IError error;
        final String name;

        ModernState(IError error) {
            this.error = error;
            this.name = legacyName(error.getId());
        }

        @Override public short getID() { return IForestryApi.INSTANCE.getErrorManager().getNumericId(error); }
        @Override public String getUniqueName() { return name; }
        @Override public String getDescription() { return error.getDescriptionTranslationKey(); }
        @Override public String getHelp() { return error.getHelpTranslationKey(); }
        @Override public String toString() { return name; }
    }

    static String legacyName(Identifier id) {
        StringBuilder sb = new StringBuilder();
        boolean up = false;
        for (char c : id.getPath().toCharArray()) {
            if (c == '_') {
                up = true;
            } else {
                sb.append(up ? Character.toUpperCase(c) : c);
                up = false;
            }
        }
        String ns = id.getNamespace().equals("forestry") ? "Forestry" : id.getNamespace();
        return ns + ":" + sb;
    }

    public static IErrorState legacy(IError error) {
        return error == null ? null : BY_MODERN.computeIfAbsent(error.getId(), k -> new ModernState(error));
    }

    // ---- registry ----

    public static final class Registry extends IErrorStateRegistryBase {
        private final Map<String, IErrorState> byName = new LinkedHashMap<>();
        private final Map<Short, IErrorState> byId = new LinkedHashMap<>();
        private short next = LEGACY_ID_BASE;
        private boolean modernLoaded;

        private synchronized void loadModern() {
            if (modernLoaded) return;
            try {
                for (IError e : IForestryApi.INSTANCE.getErrorManager().getErrors()) {
                    IErrorState s = legacy(e);
                    byName.putIfAbsent(s.getUniqueName(), s);
                    byId.putIfAbsent(s.getID(), s);
                }
                modernLoaded = true;
            } catch (RuntimeException ignored) {
                // error manager not set up yet: try again on the next lookup
            }
        }

        @Override
        public synchronized void registerErrorState(IErrorState state) {
            if (state == null) return;
            byName.putIfAbsent(state.getUniqueName(), state);
            short id = state.getID();
            if (id <= 0 || byId.containsKey(id)) id = next++;
            byId.putIfAbsent(id, state);
        }

        @Override public synchronized void addAlias(IErrorState state, String name) { if (state != null && name != null) byName.putIfAbsent(name, state); }

        @Override
        public synchronized IErrorState getErrorState(short id) {
            loadModern();
            return byId.get(id);
        }

        @Override
        public synchronized IErrorState getErrorState(String name) {
            loadModern();
            return byName.get(name);
        }

        @Override
        public synchronized Set getErrorStates() {
            loadModern();
            return new LinkedHashSet<>(byId.values());
        }

        @Override public IErrorLogic createErrorLogic() { return new LegacyLogic(); }
    }

    // ---- error logic ----

    /** Forestry 4.x ErrorLogic: the set of active states. */
    public static final class LegacyLogic extends IErrorLogicBase {
        final Set<IErrorState> states = Collections.synchronizedSet(new LinkedHashSet<>());

        @Override
        public boolean setCondition(boolean condition, IErrorState state) {
            if (state == null) return condition;
            if (condition) states.add(state);
            else states.remove(state);
            return condition;
        }

        @Override public boolean contains(IErrorState state) { return states.contains(state); }
        @Override public boolean hasErrors() { return !states.isEmpty(); }
        @Override public void clearErrors() { states.clear(); }
        @Override public ImmutableSet getErrorStates() { synchronized (states) { return ImmutableSet.copyOf(states); } }

        @Override
        public void writeData(DataOutputStream out) {
            try {
                synchronized (states) {
                    out.writeShort(states.size());
                    for (IErrorState s : states) out.writeShort(s.getID());
                }
            } catch (IOException ignored) {
                // in-memory stream
            }
        }

        @Override
        public void readData(DataInputStream in) {
            try {
                states.clear();
                int n = in.readShort();
                var reg = legacyconnector.v1_7_10.forestry.api.core.ForestryAPI.errorStateRegistry;
                for (int i = 0; i < n; i++) {
                    IErrorState s = reg.getErrorState(in.readShort());
                    if (s != null) states.add(s);
                }
            } catch (IOException ignored) {
                // in-memory stream
            }
        }
    }

    /** A legacy error logic as a modern one: what modern Forestry's logic reports lands in the legacy housing's error logic. */
    public static forestry.api.core.IErrorLogic modern(IErrorLogic legacy) {
        if (legacy == null) return null;
        if (legacy instanceof ModernBacked m) return m.modern;
        return new forestry.api.core.IErrorLogic() {
            @Override public boolean setCondition(boolean condition, IError error) { return legacy.setCondition(condition, Errors.legacy(error)); }
            @Override public boolean contains(IError error) { return legacy.contains(Errors.legacy(error)); }
            @Override public boolean hasErrors() { return legacy.hasErrors(); }
            @Override public void clearErrors() { legacy.clearErrors(); }

            @Override
            public Set<IError> getErrors() {
                Set<IError> out = new HashSet<>();
                for (Object s : legacy.getErrorStates()) if (s instanceof ModernState m) out.add(m.error);
                return out;
            }
        };
    }

    /** A modern error logic as a legacy one (for a modern housing seen by legacy code). */
    static final class ModernBacked extends IErrorLogicBase {
        final forestry.api.core.IErrorLogic modern;

        ModernBacked(forestry.api.core.IErrorLogic modern) {
            this.modern = modern;
        }

        @Override
        public boolean setCondition(boolean condition, IErrorState state) {
            if (state instanceof ModernState m) return modern.setCondition(condition, m.error);
            return condition;
        }

        @Override public boolean contains(IErrorState state) { return state instanceof ModernState m && modern.contains(m.error); }
        @Override public boolean hasErrors() { return modern.hasErrors(); }
        @Override public void clearErrors() { modern.clearErrors(); }

        @Override
        public ImmutableSet getErrorStates() {
            ImmutableSet.Builder b = ImmutableSet.builder();
            for (IError e : modern.getErrors()) b.add(legacy(e));
            return b.build();
        }
    }

    public static IErrorLogic legacy(forestry.api.core.IErrorLogic modern) {
        return modern == null ? null : new ModernBacked(modern);
    }

    static String text(String key) {
        return StatCollector.translateToLocal(key);
    }
}
