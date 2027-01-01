package legacyconnector.v1_12_2.paulscode.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.TreeSet;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A coremod changes the methods a library's class declares: 1.12.2's stand-ins declare what the library's classes do, also where 1.7.10's have the code. */
class LibraryMethods1122Test {
    @ParameterizedTest
    @ValueSource(classes = {SoundSystemConfig.class, SoundSystemLogger.class, SoundBuffer.class})
    void theStandInDeclaresTheMethodsItself(Class<?> standIn) {
        var missing = new TreeSet<String>();
        for (Method m : standIn.getSuperclass().getDeclaredMethods()) {
            if (!Modifier.isPublic(m.getModifiers()) || m.isSynthetic() || m.getName().startsWith("mcc$")) continue;
            if (Arrays.stream(standIn.getDeclaredMethods()).noneMatch(own -> own.getName().equals(m.getName()) && own.getParameterCount() == m.getParameterCount())) missing.add(m.getName());
        }
        assertEquals(new TreeSet<String>(), missing);
    }

    @org.junit.jupiter.api.Test
    void theSettingsStayOne() {
        float before = SoundSystemConfig.getMasterGain();
        try {
            SoundSystemConfig.setMasterGain(0.25F);
            assertEquals(0.25F, legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getMasterGain());
            assertEquals(0.25F, SoundSystemConfig.getMasterGain());
        } finally {
            SoundSystemConfig.setMasterGain(before);
        }
    }
}
