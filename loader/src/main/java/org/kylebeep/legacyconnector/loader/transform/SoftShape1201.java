package org.kylebeep.legacyconnector.loader.transform;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.objectweb.asm.Type;

/**
 * The graded policy of the soft link ({@link SoftLink1201}) for a call of a member 1.21.1 lacks, decided from the member's SHAPE (name, descriptor,
 * receiver) and where it is called from, never from the mod. Documented in docs/wiki/Legacy-1.20.1-Estimate.md ("Soft link policy").
 *
 * <ul>
 *   <li>{@link Treatment#FLUENT}: a builder-style method (non-static, answers the receiver's class): the receiver is returned, one note.</li>
 *   <li>{@link Treatment#NOOP}: a void method (notification, listener registration, setter), unless its name says it moves or destroys data.</li>
 *   <li>{@link Treatment#DEFAULT}: a pure query (getter-like name, at most three simple arguments) returning boolean, a number, a String, a
 *       collection, map, Optional, stream, iterator or a nullable reference: the empty/zero/null answer.</li>
 *   <li>{@link Treatment#LOST}: a method that puts data into a tag or JSON object, or reads it from one: one error line per mod and member, and the call goes
 *       on with an empty answer. The game saves a chunk, a player or a level's data as a whole, so a throw there would lose the rest of it too. A method
 *       that writes or reads a stream, a packet or a file throws instead: a file that is cut off must not take the place of a good one,
 *       and whoever reads a packet would take every later value for another.</li>
 *   <li>{@link Treatment#THROW}: everything else (constructors, factories, state-changing calls that return a value, calls of a class that does
 *       not exist): a {@code SoftLinkException} naming the mod and the member, caught at the load boundary.</li>
 * </ul>
 */
public final class SoftShape1201 {
    public enum Treatment { FLUENT, NOOP, DEFAULT, LOST, THROW }

    /** What a DEFAULT answer is made of (the instructions are emitted by the soft link). */
    public enum Answer { ZERO, NULL, EMPTY_STRING, LIST, SET, MAP, OPTIONAL, STREAM, ITERATOR, TAG, JSON, VOID }

    public record Decision(Treatment treatment, Answer answer) {}

    /** Name prefixes of a query (the call reads, it changes nothing). */
    private static final List<String> QUERY = List.of("get", "is", "has", "can", "should", "contains", "find", "count", "size", "test", "matches",
            "query", "list", "peek", "lookup", "supports", "allows", "will", "was", "needs", "uses", "values",
            "keys", "entries", "iterator", "stream", "to", "as", "name", "id", "type", "state", "level", "world", "pos", "position", "size", "length");
    /** Name prefixes of a call whose omission loses or duplicates data: it is not given a quiet answer. */
    private static final List<String> DATA = List.of("write", "save", "store", "insert", "extract", "transfer", "shrink", "consume", "split",
            "grow", "give", "take", "drain", "fill", "commit", "flush", "serialize", "encode", "dump");
    /** Those of them that write data: what they leave out is said, and the save they are part of goes on. */
    private static final List<String> WRITES = List.of("write", "save", "store", "commit", "flush", "serialize", "encode", "dump");
    /** Names of a method that fills a packet. */
    private static final List<String> TO_PACKET = List.of("toNetwork", "toBytes", "toBuffer");
    private static final List<String> READS = List.of("read", "load", "deserialize", "decode");
    /** One piece among others, which are kept. */
    private static final Pattern PIECE = Pattern.compile("Lnet/minecraft/nbt/\\w*Tag;|Lcom/google/gson/Json(?:Object|Element|Array);");
    /** What is written or read from one end to the other. */
    private static final Pattern STREAM = Pattern.compile("Ljava/io/(?:\\w*(?:Output|Input|Writer|Reader)\\w*|RandomAccessFile);|Ljava/nio/channels/|ByteBuf;|Lcom/google/gson/stream/");
    private static final Pattern FILE = Pattern.compile("Ljava/io/File;|Ljava/nio/file/Path;");
    private static final Pattern STREAM_OWNER = Pattern.compile("ByteBuf$|/NbtIo$|/RegionFile\\w*$|/IOWorker$|(?:Output|Input)Stream$|Writer$");
    /** Name prefixes of a factory: its non-null result is used by the caller. */
    private static final List<String> FACTORY = List.of("create", "new", "make", "build", "of", "from", "copy", "parse", "register", "wrap",
            "instance", "builder", "with", "decode", "load", "open", "supply", "generate", "produce", "spawn");
    private static final Set<String> SIMPLE_ARG = Set.of("java/lang/String", "net/minecraft/resources/ResourceLocation", "net/minecraft/core/BlockPos",
            "java/lang/Integer", "java/lang/Boolean", "java/lang/Long", "java/lang/Float", "java/lang/Double", "net/minecraft/core/Direction");

    private SoftShape1201() {}

    /**
     * @param owner the class the call names, or null
     * @param name method name, {@code desc} its descriptor
     * @param fluent the call is non-static, the class exists and the result is a supertype of the receiver (the caller worked that out)
     * @param construction the caller is a constructor, static initializer or their lambdas
     * @param classExists the owner class exists (a call on a class 1.21.1 lacks always throws)
     */
    public static Decision decide(String owner, String name, String desc, boolean fluent, boolean construction, boolean classExists) {
        Type r = Type.getReturnType(desc);
        name = withoutModPrefix(name);
        if (fluent) return new Decision(Treatment.FLUENT, Answer.VOID);
        if (!classExists || name.equals("<init>") || name.equals("<clinit>")) return new Decision(Treatment.THROW, Answer.VOID);
        boolean writes = startsWithAny(name, WRITES), data = startsWithAny(name, DATA), nothing = r.getSort() == Type.VOID;
        if (name.equals("setDirty") || name.equals("markDirty")) return nothing ? new Decision(Treatment.LOST, Answer.VOID) : new Decision(Treatment.THROW, Answer.VOID);
        if (writes || nothing && !data) {
            if ((writes || startsWithAny(name, READS) || startsWithAny(name, TO_PACKET)) && whole(owner, desc)) return new Decision(Treatment.THROW, Answer.VOID);
            Answer left = PIECE.matcher(desc).find() && !name.startsWith("render") ? written(r) : null;
            if (left != null) return new Decision(Treatment.LOST, left);
        }
        if (r.getSort() == Type.VOID) return data ? new Decision(Treatment.THROW, Answer.VOID) : new Decision(Treatment.NOOP, Answer.VOID);
        if (data || startsWithAny(name, FACTORY)) return new Decision(Treatment.THROW, Answer.VOID);
        boolean query = startsWithAny(name, QUERY) && simpleArgs(desc);
        boolean primitive = r.getSort() != Type.OBJECT && r.getSort() != Type.ARRAY;
        // the one quiet case that does not depend on the name: a primitive answer while the mod constructs itself (as before)
        if (primitive) return query || construction ? new Decision(Treatment.DEFAULT, Answer.ZERO) : new Decision(Treatment.THROW, Answer.VOID);
        if (!query) return new Decision(Treatment.THROW, Answer.VOID);
        if (r.getSort() == Type.ARRAY) return new Decision(Treatment.DEFAULT, Answer.NULL);
        return new Decision(Treatment.DEFAULT, answerOf(r.getInternalName()));
    }

    /**
     * The name without the mod prefix that mixin accessor and invoker interfaces put in front ({@code byg_getReplaceableBlocks},
     * {@code modid$getFoo}): the rest is what the member does. A name without such a prefix, or whose rest is not a known verb, stays as it is.
     */
    static String withoutModPrefix(String name) {
        int cut = -1;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '_' || c == '$') {
                cut = i;
                break;
            }
            if (!(Character.isLowerCase(c) || Character.isDigit(c))) return name;
        }
        if (cut <= 0 || cut == name.length() - 1) return name;
        String rest = name.substring(cut + 1);
        return startsWithAny(rest, QUERY) || startsWithAny(rest, DATA) || startsWithAny(rest, FACTORY) ? rest : name;
    }

    /** Whether what the method writes or reads is a whole file, stream or packet, in which nothing may be left out. */
    private static boolean whole(String owner, String desc) {
        String args = desc.substring(0, desc.indexOf(')'));
        return STREAM.matcher(args).find() || FILE.matcher(args).find() || owner != null && STREAM_OWNER.matcher(owner).find();
    }

    /** The answer of a method that was to write data, null when the caller cannot go on without a real one. */
    private static Answer written(Type result) {
        return switch (result.getDescriptor()) {
            case "V" -> Answer.VOID;
            case "Z" -> Answer.ZERO;
            case "Lnet/minecraft/nbt/CompoundTag;", "Lnet/minecraft/nbt/Tag;" -> Answer.TAG;
            case "Lcom/google/gson/JsonObject;", "Lcom/google/gson/JsonElement;" -> Answer.JSON;
            default -> null;
        };
    }

    static Answer answerOf(String internalName) {
        return switch (internalName) {
            case "java/lang/String", "java/lang/CharSequence" -> Answer.EMPTY_STRING;
            case "java/util/Collection", "java/util/List", "java/lang/Iterable", "java/util/SequencedCollection" -> Answer.LIST;
            case "java/util/Set" -> Answer.SET;
            case "java/util/Map" -> Answer.MAP;
            case "java/util/Optional" -> Answer.OPTIONAL;
            case "java/util/stream/Stream" -> Answer.STREAM;
            case "java/util/Iterator" -> Answer.ITERATOR;
            default -> Answer.NULL;
        };
    }

    static boolean startsWithAny(String name, List<String> prefixes) {
        for (String p : prefixes) {
            if (name.startsWith(p) && (name.length() == p.length() || !Character.isLowerCase(name.charAt(p.length())))) return true;
        }
        return false;
    }

    /** At most three arguments, each primitive or a simple value type. */
    static boolean simpleArgs(String desc) {
        Type[] args = Type.getArgumentTypes(desc);
        if (args.length > 3) return false;
        for (Type a : args) {
            if (a.getSort() == Type.OBJECT && !SIMPLE_ARG.contains(a.getInternalName())) return false;
            if (a.getSort() == Type.ARRAY) return false;
        }
        return true;
    }
}
