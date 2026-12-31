package testentries;

import java.util.function.BooleanSupplier;

/** Code of a mod on the stack. */
public final class MakesExplosions {
    private MakesExplosions() {}

    public static boolean ask(BooleanSupplier question) {
        return question.getAsBoolean();
    }
}
