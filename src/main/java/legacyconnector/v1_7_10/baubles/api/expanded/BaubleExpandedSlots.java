package legacyconnector.v1_7_10.baubles.api.expanded;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.baubles.api.BaubleType;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState;

/**
 * Baubles Expanded's slot registry: mods name kinds of slots and ask for slots of them while they pre-initialize. The Baubles view begins with
 * the same eight places in every pack (0 amulet, 1-2 ring, 3 belt, 4 head, 5 body, 6 charm, 7 trinket), what mods ask for follows. In the
 * original only the first four are there from the start: a head, body, charm or trinket slot a mod asks for is first the one that is there anyway.
 */
public class BaubleExpandedSlots {
    public static final int slotLimit = 20;
    /** Bytes a packet needs for a slot number. */
    public static final int maxSlotIdBytes = 1;

    public static final String invalidType = "";
    public static final String unknownType = "unknown";
    public static final String ringType = "ring";
    public static final String amuletType = "amulet";
    public static final String beltType = "belt";
    public static final String universalType = "universal";
    public static final String headType = "head";
    public static final String bodyType = "body";
    public static final String charmType = "charm";
    public static final String capeType = "cape";
    public static final String shieldType = "shield";
    public static final String quiverType = "quiver";
    public static final String gauntletType = "gauntlet";
    public static final String earringType = "earring";
    public static final String wingsType = "wings";
    /** The layer's own kind, not one of Baubles Expanded. */
    public static final String trinketType = "trinket";

    /** The places every pack has; the original's own are before {@link #ORIGINAL}. */
    private static final List<String> FIXED = List.of(amuletType, ringType, ringType, beltType, headType, bodyType, charmType, trinketType);
    private static final int ORIGINAL = 4;

    /** The kind of each slot. Never written to: a change puts a new list here. */
    private static volatile List<String> assigned = FIXED;
    /** Fixed places after the original's that a mod has asked for. */
    private static final java.util.Set<Integer> CLAIMED = new java.util.HashSet<>();
    private static final List<String> STANDARD = List.of(unknownType, ringType, amuletType, beltType, universalType, headType, bodyType, charmType, capeType,
            shieldType, quiverType, gauntletType, earringType, wingsType, trinketType);
    private static final ArrayList<String> registeredTypes = new ArrayList<>(STANDARD);

    private static boolean open() {
        return Loader.instance().getLoaderState() == LoaderState.PREINITIALIZATION;
    }

    /** The kind of each slot, the same list until a mod changes it. */
    public static List<String> mcc$slots() {
        return assigned;
    }

    /** Back to the start, for tests. */
    static synchronized void mcc$reset() {
        assigned = FIXED;
        CLAIMED.clear();
        registeredTypes.retainAll(STANDARD);
    }

    /** True when the name is known now: a new one only while mods pre-initialize. */
    public static synchronized boolean tryRegisterType(String type) {
        if (type == null || type.isEmpty()) return false;
        if (isTypeRegistered(type)) return true;
        return open() && registeredTypes.add(type);
    }

    private static boolean mayAssign(String type) {
        return isTypeRegistered(type) && !type.equals(unknownType) && open();
    }

    /** Slots of the kind that the original would have: a fixed place nobody asked for is none. */
    private static int asked(String type) {
        int n = 0;
        for (int i = 0; i < assigned.size(); i++) if (assigned.get(i).equals(type) && (i < ORIGINAL || i >= FIXED.size() || CLAIMED.contains(i))) n++;
        return n;
    }

    public static synchronized boolean tryAssignSlotsUpToMinimum(String type, int minimumOfType) {
        if (minimumOfType < 1 || !mayAssign(type)) return false;
        for (int n = minimumOfType - asked(type); n > 0; n--) tryAssignSlotOfType(type);
        return true;
    }

    /** False also when one of the first four slots would have to go: these are in every pack. */
    public static synchronized boolean tryUnassignSlotsDownToMaximum(String type, int maximumOfType) {
        if (!mayAssign(type)) return false;
        for (int n = asked(type) - Math.max(maximumOfType, 0); n > 0; n--) if (!tryUnassignSlotOfType(type)) return false;
        return true;
    }

    public static synchronized boolean tryAssignSlotOfType(String type) {
        if (!mayAssign(type)) return false;
        for (int i = ORIGINAL; i < FIXED.size(); i++) if (FIXED.get(i).equals(type) && CLAIMED.add(i)) return true;
        List<String> now = new ArrayList<>(assigned);
        now.add(type);
        assigned = List.copyOf(now);
        return true;
    }

    /** Takes the last slot of the kind away. The first four stay (see {@link #tryUnassignSlotsDownToMaximum}). */
    public static synchronized boolean tryUnassignSlotOfType(String type) {
        if (type == null || type.equals(unknownType) || !open()) return false;
        int last = assigned.lastIndexOf(type);
        if (last < ORIGINAL) return false;
        if (last < FIXED.size()) return CLAIMED.remove(last);
        List<String> now = new ArrayList<>(assigned);
        now.remove(last);
        assigned = List.copyOf(now);
        return true;
    }

    /** While mods still ask for slots only those that were asked for, so that a mod counting up to a number gets that many. */
    public static synchronized int totalCurrentlyAssignedSlotsOfType(String type) {
        return open() ? asked(type) : getIndexesOfAssignedSlotsOfType(type).length;
    }

    public static int[] getIndexesOfAssignedSlotsOfType(String type) {
        List<String> now = assigned;
        return java.util.stream.IntStream.range(0, now.size()).filter(i -> now.get(i).equals(type)).toArray();
    }

    public static boolean isTypeRegistered(String type) {
        return registeredTypes.contains(type);
    }

    public static int slotsCurrentlyUsed() {
        return assigned.size();
    }

    @Deprecated
    public static int slotsCurrentlyUnused() {
        return 0;
    }

    public static String getSlotType(int slot) {
        List<String> now = assigned;
        return slot >= 0 && slot < now.size() ? now.get(slot) : unknownType;
    }

    public static int getIndexOfTypeInRegisteredTypes(String type) {
        return registeredTypes.indexOf(type);
    }

    /** The registry's own list, as in Baubles Expanded. */
    public static ArrayList<String> getCurrentlyRegisteredTypes() {
        return registeredTypes;
    }

    public static String[] getCurrentSlotAssignments() {
        return assigned.toArray(new String[0]);
    }

    /** Baubles Expanded's name for a legacy {@link BaubleType}. */
    public static String getTypeFromBaubleType(BaubleType type) {
        return type == null ? invalidType : type.getTypeName();
    }
}
