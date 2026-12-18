package org.kylepitcock.legacyconnector.v1_20_1;

import java.util.function.BiFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A resource reload failed and Minecraft drops the selected packs and reloads ({@code Minecraft.clearResourcePacksOnError}). Minecraft logs it at INFO,
 * which the attribution log hook does not read, and the reload that follows runs NeoForge's mod loading a second time when it was the first one: every
 * mod gets its setup events again, and a mod whose setup is not repeatable fails there (Zeta's RenderLayerRegistry "this.inheritances is null"), far
 * from the cause. The failure is put on the translated mod whose code threw (log at ERROR, problems report), so it shows up as the cause.
 */
public final class ReloadFailure1201 {
    private ReloadFailure1201() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ReloadFailure");

    static final String CONTEXT = "resource reload: Minecraft drops the resource packs and reloads, and the first reload's retry runs every mod's setup again";

    /** Called by {@code MinecraftReloadFailureMixin}; never throws. */
    public static void report(Throwable t) {
        try {
            report(t, (failure, context) -> org.kylepitcock.legacyconnector.v1_20_1.migrate.FailureAttribution1201.attribute(failure, false, context));
        } catch (RuntimeException | LinkageError ignored) {
            // reporting never changes Minecraft's own recovery
        }
    }

    /**
     * @param attribute names the translated mod behind the failure and records it (null when no translated mod is on the stack)
     * @return that mod, or null
     */
    static String report(Throwable t, BiFunction<Throwable, String, String> attribute) {
        if (t == null) return null;
        String mod = attribute.apply(t, CONTEXT);
        if (mod != null)
            LOG.error("The resource reload failed in the code of translated mod '{}' ({}). Minecraft reloads without resource packs; on the first reload "
                    + "NeoForge then loads every mod again, so errors of mods that run their setup twice after this are consequences of this one.", mod, t.toString());
        return mod;
    }

    /** Keeps a diagnostic backup without re-enabling potentially broken packs. Reports success only after writing it. */
    public static void backupPacks(java.nio.file.Path path, String owner, java.util.List<String> packs, java.util.List<String> incompatible) {
        try {
            com.google.gson.JsonObject backup = new com.google.gson.JsonObject();
            var gson = new com.google.gson.GsonBuilder().setPrettyPrinting().create();
            backup.addProperty("failureOwner", owner);
            backup.add("resourcePacks", gson.toJsonTree(packs));
            backup.add("incompatibleResourcePacks", gson.toJsonTree(incompatible));
            java.nio.file.Files.createDirectories(path.toAbsolutePath().getParent());
            java.nio.file.Files.writeString(path, gson.toJson(backup), java.nio.charset.StandardCharsets.UTF_8);
            LOG.error("Resource pack selection {} backed up to {} (reload failure attribution: {}). Packs remain disabled; review them before enabling manually.", packs, path, owner);
        } catch (java.io.IOException | RuntimeException e) {
            LOG.warn("Could not back up the resource pack selection to {}", path, e);
        }
    }
}
