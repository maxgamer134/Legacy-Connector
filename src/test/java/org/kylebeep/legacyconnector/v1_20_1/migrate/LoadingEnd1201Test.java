package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class LoadingEnd1201Test {
    @Test
    void anAnswerOfTheModDecidesWhetherTheGameOpensItsScreen() {
        boolean[] ran = {false};
        Runnable title = () -> ran[0] = true;
        assertEquals(false, LoadingEnd1201.hasScreen(null));
        assertEquals(false, LoadingEnd1201.hasScreen(title));
        assertSame(title, LoadingEnd1201.next(false, title));
        Object none = LoadingEnd1201.next(true, title);
        assertNotSame(title, none);
        ((Runnable) none).run();
        assertEquals(false, ran[0]);
        assertNotNull(LoadingEnd1201.next(false, null), "at the head there is no task yet: the title screen");
    }
}
