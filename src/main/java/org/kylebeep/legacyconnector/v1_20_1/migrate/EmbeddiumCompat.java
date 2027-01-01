package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;

/** Embeddium 0.3 (1.20.1) code on Embeddium 1.0 (1.21.1), which is no compile dependency of the layer. */
public final class EmbeddiumCompat {
    private EmbeddiumCompat() {}

    /** The pages of {@code new SodiumOptionsGUI(parent)}: the old screen made them in its constructor, the new one is given them. */
    public static List<?> pages(Screen parent) {
        try {
            return (List<?>) Class.forName("org.embeddedt.embeddium.impl.gui.EmbeddiumVideoOptionsScreen", true, EmbeddiumCompat.class.getClassLoader())
                    .getMethod("makePages").invoke(null);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Embeddium could not make its settings pages", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Embeddium's settings pages are not available", e);
        }
    }

    private static final String OPTIONS = "org.embeddedt.embeddium.api.options.";

    /** {@code OptionImpl.createBuilder(type, storage)}. An option without an id got the empty one when it was built, now it throws: the builder starts with it. */
    public static Object optionBuilder(Class<?> type, Object storage) {
        try {
            Object builder = find("structure.OptionImpl").getMethod("createBuilder", Class.class, find("structure.OptionStorage")).invoke(null, type, storage);
            return withId(builder, "structure.OptionImpl$Builder", find("OptionIdentifier").getField("EMPTY").get(null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Embeddium's options are not available", e);
        }
    }

    /** {@code OptionGroup.createBuilder()}, with the id {@code embeddium:empty} a group without one had. */
    public static Object groupBuilder() {
        try {
            return withId(find("structure.OptionGroup").getMethod("createBuilder").invoke(null), "structure.OptionGroup$Builder",
                    find("OptionIdentifier").getMethod("create", String.class, String.class).invoke(null, "embeddium", "empty"));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Embeddium's options are not available", e);
        }
    }

    /** {@code Option.getId()} of a mod's own option class: it had a body that gave null, for no id. The new one is abstract, and no id is {@code EMPTY}. */
    public static Object noId(Object option) {
        try {
            return find("OptionIdentifier").getField("EMPTY").get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Embeddium's options are not available", e);
        }
    }

    private static Object withId(Object builder, String type, Object id) throws ReflectiveOperationException {
        return find(type).getMethod("setId", find("OptionIdentifier")).invoke(builder, id);
    }

    private static Class<?> find(String name) throws ClassNotFoundException {
        return Class.forName(OPTIONS + name, true, EmbeddiumCompat.class.getClassLoader());
    }
}
