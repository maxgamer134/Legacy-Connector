package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.entity.EndPortalAsks;

/**
 * A hook's operation may only be called while the hook runs: with a second hook on the same call that takes a local of the method, a kept one throws
 * ("Use of a disposed LocalRef"). The End platform's was kept until the player was let go, and every way into the End ended the server.
 */
class KeptOperationsTest {
    @Test
    void whatWaitsForTheEndPortalsAnswerTakesNoCall() {
        List<String> taking = new ArrayList<>();
        for (Method method : EndPortalAsks.class.getMethods()) {
            if (!method.getName().equals("later")) continue;
            for (Class<?> parameter : method.getParameterTypes()) if (parameter.isInterface()) taking.add(method.toString());
        }
        assertEquals(List.of(), taking);
    }
}
