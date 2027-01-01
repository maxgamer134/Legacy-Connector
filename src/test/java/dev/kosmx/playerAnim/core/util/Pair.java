package dev.kosmx.playerAnim.core.util;

/** Stand-in for the tests: the members of playerAnimator 2.0.4 for 1.21.1 that the bridge calls, by their real names and signatures. */
public class Pair<L, R> {
    private final L left;
    private final R right;

    public Pair(L left, R right) {
        this.left = left;
        this.right = right;
    }

    public L getLeft() {
        return left;
    }

    public R getRight() {
        return right;
    }
}
