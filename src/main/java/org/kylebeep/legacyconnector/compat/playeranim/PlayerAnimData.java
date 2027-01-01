package org.kylebeep.legacyconnector.compat.playeranim;

import com.google.common.collect.MapMaker;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Animations read by playerAnimator's 2.x builds for mods made for 0.4 and 1.x. Beside {@link PlayerAnimBridge} because a dedicated server reads them too. */
public final class PlayerAnimData {
    private PlayerAnimData() {}

    /** The library's own members, looked up once. */
    private static final class Lib {
        static final MethodHandle READ, READ_STREAM, COPY, ENABLE, BUILD;
        static final Class<?> KEYFRAMES;

        static {
            try {
                ClassLoader loader = PlayerAnimData.class.getClassLoader();
                String lib = "dev.kosmx.playerAnim.core.data.";
                KEYFRAMES = Class.forName(lib + "KeyframeAnimation", true, loader);
                Class<?> builder = Class.forName(lib + "KeyframeAnimation$AnimationBuilder", true, loader), reader = Class.forName(lib + "gson.AnimationSerializing", true, loader);
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                READ = l.unreflect(reader.getMethod("deserializeAnimation", Reader.class));
                READ_STREAM = l.unreflect(reader.getMethod("deserializeAnimation", InputStream.class));
                COPY = l.unreflect(KEYFRAMES.getMethod("mutableCopy"));
                ENABLE = l.unreflect(builder.getMethod("fullyEnableParts"));
                BUILD = l.unreflect(builder.getMethod("build"));
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    /** The registry is the client's. */
    private static final class Registry {
        static final MethodHandle GET;

        static {
            try {
                GET = MethodHandles.publicLookup().unreflect(Class.forName("dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry", true,
                        PlayerAnimData.class.getClassLoader()).getMethod("getAnimation", ResourceLocation.class));
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    private static RuntimeException thrown(Throwable t) {
        if (t instanceof Error e) throw e;
        return t instanceof RuntimeException r ? r : new IllegalStateException(t);
    }

    /** The registry's animations in their old form, by identity: a mod that asks twice gets the same object, as it did. */
    private static final Map<Object, Object> WHOLE = new MapMaker().weakKeys().makeMap();

    /** {@code PlayerAnimationRegistry.getAnimation(id)}: the key frame animation of that name; any other kind is one the old library could not load, so null. */
    public static Object getAnimation(ResourceLocation id) {
        try {
            Object animation = Registry.GET.invoke(id);
            return Lib.KEYFRAMES.isInstance(animation) ? WHOLE.computeIfAbsent(animation, PlayerAnimData::whole) : null;
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    /** {@code AnimationSerializing.deserializeAnimation(stream)}. */
    public static List<Object> deserializeAnimation(InputStream stream) throws IOException {
        try {
            return whole((List<?>) Lib.READ_STREAM.invoke(stream));
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    /** {@code AnimationSerializing.deserializeAnimation(reader)}. */
    public static List<Object> deserializeAnimation(Reader reader) {
        try {
            return whole((List<?>) Lib.READ.invoke(reader));
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    private static List<Object> whole(List<?> animations) {
        List<Object> out = new ArrayList<>(animations.size());
        for (Object a : animations) out.add(whole(a));
        return out;
    }

    /**
     * An animation as the 0.4 and 1.x readers made it: they ended with {@code fullyEnableParts}, so a part with a key frame on any axis is held by the
     * animation on all of them (a head that only turns aside no longer looks up and down with the player). The 2.x reader of the library's own format leaves the
     * other axes to the game.
     */
    private static Object whole(Object animation) {
        try {
            return Lib.BUILD.invoke(Lib.ENABLE.invoke(Lib.COPY.invoke(animation)));
        } catch (Throwable t) {
            throw thrown(t);
        }
    }
}
