package org.kylebeep.legacyconnector.mixinplugin.late;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;

/**
 * Applies one of the layer's own mixins to a class of the game in a JVM of its own. Arguments: the file for the result, the configs (by commas), the target
 * class. More target classes are written beside it, named by their simple names; a last argument that is a folder gets the classes MixinExtras makes.
 */
public final class GameMixinRun {
    private GameMixinRun() {}

    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        Method go = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        go.setAccessible(true);
        go.invoke(null, MixinEnvironment.Phase.INIT);
        go.invoke(null, MixinEnvironment.Phase.DEFAULT);
        for (String config : args[1].split(",")) Mixins.addConfiguration(config);
        var transformer = FixtureMixinService.factory().createTransformer();
        if (MixinEnvironment.getDefaultEnvironment().getActiveTransformer() == null) MixinEnvironment.getDefaultEnvironment().setActiveTransformer(transformer);
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        Path extras = args.length > 3 && Files.isDirectory(Path.of(args[args.length - 1])) ? Path.of(args[args.length - 1]) : null;
        for (int i = 2; i < (extras == null ? args.length : args.length - 1); i++) {
            String target = args[i];
            Path file = i == 2 ? Path.of(args[0]) : Path.of(args[0]).resolveSibling(target.substring(target.lastIndexOf('.') + 1) + ".class");
            try (InputStream in = GameMixinRun.class.getClassLoader().getResourceAsStream(target.replace('.', '/') + ".class")) {
                Files.write(file, transformer.transformClassBytes(target, target, in.readAllBytes()));
            }
        }
        if (extras == null) return;
        for (var made : com.llamalad7.mixinextras.utils.ClassGenUtils.getDefinitions().entrySet()) {
            Path file = extras.resolve(made.getKey().replace('.', '/') + ".class");
            Files.createDirectories(file.getParent());
            Files.write(file, made.getValue());
        }
    }
}
