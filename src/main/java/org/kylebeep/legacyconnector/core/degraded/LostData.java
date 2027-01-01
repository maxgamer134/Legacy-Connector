package org.kylebeep.legacyconnector.core.degraded;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * A mod writes or reads data through a member of the old game that is missing here. It is said once per member and mod, as an error and in the report, and the
 * call goes on. It does not throw: the game writes a whole chunk, a whole player and the whole list of a level's data in one go, and a failure in one mod's part
 * leaves out the rest as well.
 */
public final class LostData {
    private static final Pattern TYPES = Pattern.compile("Data(?:Out|In)put|(?:Out|In)putStream|ByteBuf;|PacketBuffer;|/nbt/|Ljava/io/File;|Ljava/nio/file/Path;");
    private static final Pattern WRITES = Pattern.compile("(?:write|save|store|serialize|encode|dump|flush|commit)(?![a-z]).*|(?:mark|set)Dirty");
    private static final Pattern READS = Pattern.compile("(?:read|load|deserialize|decode)(?![a-z]).*");
    /** Who calls is looked up at every call up to this many of a member, then at one in {@value} calls. */
    private static final int LOOKED_UP = 256;

    private record Member(boolean data, AtomicInteger calls) {}

    private static final Map<String, Member> MEMBERS = new ConcurrentHashMap<>();

    private LostData() {}

    /** A stub of the old API ran, {@code package.Class.name(arguments)result}: noted when it was to write or to read data. */
    public static void stub(String api) {
        Member m = MEMBERS.get(api);
        if (m == null) m = MEMBERS.computeIfAbsent(api, k -> new Member(isData(k), new AtomicInteger()));
        if (!m.data) return;
        int n = m.calls.getAndIncrement();
        if (n < LOOKED_UP || n % LOOKED_UP == 0) note(Ledgers.ownerFromStack(), api);
    }

    /** Says that what {@code mod} writes or reads through {@code member} is not kept. */
    public static void note(String mod, String member) {
        Degraded.note(Degraded.Category.DATA_LOST, mod, member, () -> "this data isn't kept");
    }

    /** Whether the member writes or reads data, by its name and what it is given. */
    static boolean isData(String api) {
        int args = api.indexOf('('), end = api.lastIndexOf(')');
        if (args < 0 || end < args) return false;
        String name = api.substring(api.lastIndexOf('.', args) + 1, args);
        boolean nothing = api.endsWith(")V");
        if (TYPES.matcher(api.substring(args, end)).find()) return nothing || WRITES.matcher(name).matches() || READS.matcher(name).matches();
        return WRITES.matcher(name).matches() && (nothing || TYPES.matcher(api.substring(end)).find());
    }

    /** Forgets the members (tests). */
    static void reset() {
        MEMBERS.clear();
    }
}
