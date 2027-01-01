package legacyconnector.v1_12_2.com.mojang.realmsclient.util;

/** Two values, of the realms library the game shipped with; mods use it as a plain pair. */
public class Pair<A, B> {
    private final A first;
    private final B second;

    protected Pair(A first, B second) {
        this.first = first;
        this.second = second;
    }

    public static <A, B> Pair<A, B> of(A first, B second) {
        return new Pair<>(first, second);
    }

    public A first() {
        return first;
    }

    public B second() {
        return second;
    }

    public String mkString(String separator) {
        return String.format("%s%s%s", first, separator, second);
    }
}
