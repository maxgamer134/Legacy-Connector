package legacyconnector.v1_12_2.net.minecraftforge.fml.common.asm.transformers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Coremods make their own deobfuscation transformer; a name it has no mapping for stays as it is. */
class DeobfuscationTransformerNames1122Test {
    @Test
    void aTransformerMadeByAModLeavesUnknownNames() {
        var transformer = new DeobfuscationTransformer();
        assertEquals("com.example.Thing", transformer.remapClassName("com.example.Thing"));
        assertEquals("com.example.Thing", transformer.unmapClassName("com.example.Thing"));
    }
}
