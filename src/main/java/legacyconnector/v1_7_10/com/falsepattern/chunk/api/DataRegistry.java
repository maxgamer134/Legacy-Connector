package legacyconnector.v1_7_10.com.falsepattern.chunk.api;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState;

/** ChunkAPI: the list of the data managers, filled in the init phase. */
public class DataRegistry {
    private static final Map<String, OrderedManager> BY_NAME = new ConcurrentHashMap<>();
    private static final SortedMap<OrderedManager, DataManager> MANAGERS = new ConcurrentSkipListMap<>();

    public static void registerDataManager(DataManager manager) throws IllegalStateException, IllegalArgumentException {
        registerDataManager(manager, 0);
    }

    public static void registerDataManager(DataManager manager, int ordering) throws IllegalStateException, IllegalArgumentException {
        if (Loader.instance().getLoaderState() != LoaderState.INITIALIZATION) {
            throw new IllegalStateException("ChunkDataManager registration is not allowed at this time! Please register your ChunkDataManager in the init phase.");
        }
        mcc$add(manager, ordering);
    }

    /** {@link #registerDataManager} past its phase check. */
    static synchronized void mcc$add(DataManager manager, int ordering) {
        String name = manager.domain() + ":" + manager.id();
        if (BY_NAME.containsKey(name)) throw new IllegalArgumentException("ChunkDataManager " + manager + " has a duplicate id!");
        OrderedManager place = new OrderedManager(ordering, name);
        BY_NAME.put(name, place);
        MANAGERS.put(place, manager);
    }

    public static void disableDataManager(String domain, String id) throws IllegalStateException {
        if (Loader.instance().getLoaderState() != LoaderState.POSTINITIALIZATION) {
            throw new IllegalStateException("ChunkDataManager disabling is not allowed at this time! Please disable any ChunkDataManagers in the postInit phase.");
        }
        mcc$remove(domain + ":" + id);
    }

    static synchronized void mcc$remove(String name) {
        OrderedManager place = BY_NAME.remove(name);
        if (place != null) MANAGERS.remove(place);
    }

    public static Set<String> getRegisteredManagers() {
        return Collections.unmodifiableSet(BY_NAME.keySet());
    }

    public static SortedSet<OrderedManager> getRegisteredManagersOrdered() {
        return Collections.unmodifiableSortedSet(new TreeSet<>(MANAGERS.keySet()));
    }

    /** In their order. */
    public static List<DataManager> mcc$managers() {
        return List.copyOf(MANAGERS.values());
    }
}
