package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.ACC_ABSTRACT;
import static org.objectweb.asm.Opcodes.ACC_INTERFACE;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.V17;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Accessors and invokers of members 1.21.1 no longer has answered null and wrote nothing, though the game keeps the value elsewhere: Motion Capture
 * recorded no passengers, gave its llamas no carpet and its played-back players no slim model; Immersive Vehicles read no texture from a render type.
 */
class AccessorValues1201Test {
    private static ClassNode accessor(String name, String desc, String field) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        c.name = "test/Accessor";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, name, desc, null, null);
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        if (field != null) a.values = new ArrayList<>(List.of("value", field));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        c.methods.add(m);
        return c;
    }

    private static String goesTo(String version, String target, ClassNode c) {
        MethodNode m = c.methods.get(0);
        String key = c.name + "." + m.name + m.desc;
        Mixin1201.Stats st = new Mixin1201.Stats();
        assertEquals(1, Mixin1201.standInRetypedAccessors(c, target, new Mc1201Hierarchy(), Mc1201Tables.forSource(version), st), key);
        return st.retypedAccessors.get(key).toString();
    }

    @Test
    void goneAndRetypedFieldsAreReadAndWrittenThroughHelpers() {
        String byId = goesTo("1.16.5", "net/minecraft/server/level/ServerLevel", accessor("getEntitiesByUuid", "()Ljava/util/Map;", null));
        assertTrue(byId.contains("AccessorValues1201") && byId.contains("entitiesByUuid"), byId);
        String texture = goesTo("1.16.5", "net/minecraft/client/renderer/RenderType$CompositeState",
                accessor("get_textureState", "()Lnet/minecraft/client/renderer/RenderStateShard$TextureStateShard;", "textureState"));
        assertTrue(texture.contains("AccessorValues1201") && texture.contains("textureState"), texture);
        String model = goesTo("1.16.5", "net/minecraft/client/multiplayer/PlayerInfo", accessor("setSkinModel", "(Ljava/lang/String;)V", null));
        assertTrue(model.contains("setSkinModel"), model);
    }

    @Test
    void theLlamasCarpetSetterHasAHelper() {
        var call = Mc1201Tables.forSource("1.16.5").calls.get("net/minecraft/world/entity/animal/horse/Llama.setSwag(Lnet/minecraft/world/item/DyeColor;)V");
        assertTrue(call != null && call.toString().contains("AccessorValues1201"), String.valueOf(call));
    }

    /** Entity Texture Features (1.18.2/1.19.2) reads the texture manager off the skin manager. */
    @Test
    void theSkinManagersTextureManagerIsTheGames() {
        String textures = goesTo("1.19.2", "net/minecraft/client/resources/SkinManager",
                accessor("getTextureManager", "()Lnet/minecraft/client/renderer/texture/TextureManager;", null));
        assertTrue(textures.contains("skinTextureManager"), textures);
    }
}
