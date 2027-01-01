package org.kylebeep.legacyconnector.vb1_7_3.client;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

class KeysB173Test {
    @Test void controlCharactersReachLegacyScreensWithoutTurningAltGrIntoClipboardInput(){
        assertEquals(22,KeysB173.character(GLFW.GLFW_KEY_V,GLFW.GLFW_MOD_CONTROL));
        assertEquals(1,KeysB173.character(GLFW.GLFW_KEY_A,GLFW.GLFW_MOD_CONTROL));
        assertEquals(0,KeysB173.character(GLFW.GLFW_KEY_V,GLFW.GLFW_MOD_CONTROL|GLFW.GLFW_MOD_ALT));
        assertEquals('\r',KeysB173.character(GLFW.GLFW_KEY_ENTER,0));
        assertFalse(KeysB173.types(GLFW.GLFW_KEY_V,GLFW.GLFW_MOD_CONTROL));
        assertTrue(KeysB173.types(GLFW.GLFW_KEY_V,0));
    }
    /** A key that types waits for its character: exactly the keys GLFW sends one for, so none comes twice. */
    @Test void everyKeyIsEitherHeldForItsCharacterOrSentAtOnce() throws Exception {
        for(var key:org.kylebeep.legacyconnector.v1_7_10.client.Lwjgl2Keys.glfw().entrySet()){
            char typed=org.kylebeep.legacyconnector.v1_7_10.client.Lwjgl2Keys.types(key.getKey(),key.getValue());
            assertEquals(typed!=0,KeysB173.types(key.getKey(),0),key.getValue());
            assertEquals(org.kylebeep.legacyconnector.v1_7_10.client.Lwjgl2Keys.control(key.getValue()),KeysB173.character(key.getKey(),0),key.getValue());
            Integer code=org.kylebeep.legacyconnector.v1_7_10.client.Lwjgl2Keys.code(key.getValue());
            if(code!=null)assertEquals((int)code,KeysB173.lwjgl(key.getKey()),key.getValue());
        }
    }
}
