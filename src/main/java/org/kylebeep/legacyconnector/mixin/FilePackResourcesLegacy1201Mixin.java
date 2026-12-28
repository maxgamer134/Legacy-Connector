package org.kylebeep.legacyconnector.mixin;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ResourcePackFileNotFound1165;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPackReads1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The zip pack's legacy read points, put back on 1.21.1's {@code FilePackResources} (mixin-targets.tsv E rows) so legacy mixins into them apply (a
 * connected-texture library serves a pack's overrides folder there):
 * <ul>
 * <li>1.20.1's {@code getOrCreateZipFile()}: the pack's zip, opened on first use and null when it cannot be read; 1.21.1 keeps it in the pack's shared
 * zip access. Legacy mixins call it through a shadow to read entries the pack itself does not list.</li>
 * <li>1.16-1.19.2's {@code getResource(path)} (the file's stream; the old not-found exception when absent) and {@code hasResource(path)}.</li>
 * <li>The listing in both shapes: 1.16-1.18's {@code getResources(type, namespace, path, maxDepth, filter)} (a depth and a file name filter) and
 * 1.19's {@code getResources(type, namespace, path, filter)} (a location filter); metadata files are left out, as there.</li>
 * </ul>
 * 1.19.3 replaced them by suppliers and a listing callback. 1.21.1 reads through them only when a translated mixin hooks one of them
 * ({@link LegacyPackReads1201}); otherwise its own reads run unchanged. A hooked pack answers a path through hasResource and getResource, as the old
 * resource manager asked, and lists through the hooked listing shapes (1.19's when only the reads are hooked), each location's content and metadata
 * file read through getResource (1.21.1 takes metadata from the listing). Paths are inside the pack's overlay prefix, as 1.21.1 reads them.
 */
@Mixin(value = FilePackResources.class, priority = 100)
public abstract class FilePackResourcesLegacy1201Mixin {
    @Shadow
    @Final
    private FilePackResources.SharedZipFileAccess zipFileAccess;

    @Shadow
    protected abstract String addPrefix(String path);

    public ZipFile getOrCreateZipFile() {
        return ((SharedZipFileAccessAccess) zipFileAccess).legacyconnector$zipFile();
    }

    /** The pack's zip, as the old reads opened it (an IOException when it cannot be opened). */
    @Unique
    private ZipFile legacyconnector$openZip() throws IOException {
        ZipFile zip = getOrCreateZipFile();
        if (zip == null) throw new IOException("Can't open zip pack " + ((PackResources) (Object) this).packId());
        return zip;
    }

    /** 1.16-1.19.2 {@code getResource(path)}: the file's stream. */
    public InputStream getResource(String path) throws IOException {
        ZipFile zip = legacyconnector$openZip();
        ZipEntry entry = zip.getEntry(addPrefix(path));
        if (entry == null) throw new ResourcePackFileNotFound1165(new java.io.File(((PackResources) (Object) this).packId()), path);
        return zip.getInputStream(entry);
    }

    /** 1.16-1.19.2 {@code hasResource(path)}. */
    public boolean hasResource(String path) {
        try {
            return legacyconnector$openZip().getEntry(addPrefix(path)) != null;
        } catch (IOException e) {
            return false;
        }
    }

    /** 1.16-1.18 {@code getResources(type, namespace, path, maxDepth, filter)}: the files below a folder, the filter on their names (1.18's code). */
    public Collection<Identifier> getResources(PackType type, String namespace, String path, int maxDepth, Predicate<String> filter) {
        ZipFile zip;
        try {
            zip = legacyconnector$openZip();
        } catch (IOException e) {
            return Collections.emptySet();
        }
        Enumeration<? extends ZipEntry> entries = zip.entries();
        List<Identifier> out = new ArrayList<>();
        String base = addPrefix(type.getDirectory() + "/" + namespace + "/");
        String folder = base + path + "/";
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory()) continue;
            String name = entry.getName();
            if (name.endsWith(".mcmeta") || !name.startsWith(folder)) continue;
            String rest = name.substring(base.length());
            String[] parts = rest.split("/");
            if (parts.length >= maxDepth + 1 && filter.test(parts[parts.length - 1])) {
                Identifier id = Identifier.tryBuild(namespace, rest);
                if (id != null) out.add(id);
            }
        }
        return out;
    }

    /** 1.19 {@code getResources(type, namespace, path, filter)}: the locations below a path, the filter on the location. */
    public Collection<Identifier> getResources(PackType type, String namespace, String path, Predicate<Identifier> filter) {
        ZipFile zip;
        try {
            zip = legacyconnector$openZip();
        } catch (IOException e) {
            return Collections.emptySet();
        }
        Enumeration<? extends ZipEntry> entries = zip.entries();
        List<Identifier> out = new ArrayList<>();
        String base = addPrefix(type.getDirectory() + "/" + namespace + "/");
        String below = base + path + "/";
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory()) continue;
            String name = entry.getName();
            if (name.endsWith(".mcmeta") || !name.startsWith(below)) continue;
            Identifier id = Identifier.tryBuild(namespace, name.substring(base.length()));
            if (id != null && filter.test(id)) out.add(id);
        }
        return out;
    }

    @Inject(method = "getResource(Ljava/lang/String;)Lnet/minecraft/server/packs/resources/IoSupplier;", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$legacyRead(String path, CallbackInfoReturnable<IoSupplier<InputStream>> cir) {
        if (!LegacyPackReads1201.hooked()) return;
        cir.setReturnValue(hasResource(path) ? () -> getResource(path) : null);
    }

    @Inject(method = "listResources", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$legacyList(PackType type, String namespace, String path, PackResources.ResourceOutput output, CallbackInfo ci) {
        if (!LegacyPackReads1201.hooked()) return;
        ci.cancel();
        Set<Identifier> found = new LinkedHashSet<>();
        // 1.18 listed at any depth (Integer.MAX_VALUE, as its resource manager asked) and every name
        if (LegacyPackReads1201.depthListingHooked()) found.addAll(getResources(type, namespace, path, Integer.MAX_VALUE, name -> true));
        if (LegacyPackReads1201.locationListingHooked() || !LegacyPackReads1201.depthListingHooked()) {
            found.addAll(getResources(type, namespace, path, (Predicate<Identifier>) id -> true));
        }
        for (Identifier id : found) {
            String file = type.getDirectory() + "/" + id.getNamespace() + "/" + id.getPath();
            output.accept(id, () -> getResource(file));
            String meta = file + ".mcmeta";
            if (hasResource(meta)) output.accept(id.withPath(id.getPath() + ".mcmeta"), () -> getResource(meta));
        }
    }
}
