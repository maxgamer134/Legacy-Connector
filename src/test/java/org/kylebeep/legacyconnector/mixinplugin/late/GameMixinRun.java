package org.kylebeep.legacyconnector.mixinplugin.late;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;

/** Applies one of the layer's own mixins to a class of the game in a JVM of its own. Arguments: the file for the result, the config, the target class,
 * and maybe a folder for the classes MixinExtras makes beside it. */
public final class GameMixinRun {
    private GameMixinRun() {}

    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        Method go = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        go.setAccessible(true);
        go.invoke(null, MixinEnvironment.Phase.INIT);
        go.invoke(null, MixinEnvironment.Phase.DEFAULT);
        Mixins.addConfiguration(args[1]);
        var transformer = FixtureMixinService.factory().createTransformer();
        if (MixinEnvironment.getDefaultEnvironment().getActiveTransformer() == null) MixinEnvironment.getDefaultEnvironment().setActiveTransformer(transformer);
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        try (InputStream in = GameMixinRun.class.getClassLoader().getResourceAsStream(args[2].replace('.', '/') + ".class")) {
            Files.write(Path.of(args[0]), transformer.transformClassBytes(args[2], args[2], in.readAllBytes()));
        }
        if (args.length < 4) return;
        for (var made : com.llamalad7.mixinextras.utils.ClassGenUtils.getDefinitions().entrySet()) {
            Path file = Path.of(args[3], made.getKey().replace('.', '/') + ".class");
            Files.createDirectories(file.getParent());
            Files.write(file, made.getValue());
        }
    }
}
