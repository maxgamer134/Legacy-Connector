package org.kylebeep.legacyconnector.v1_12_2;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Whether a mod's jar is signed as the mod says ({@code @Mod(certificateFingerprint)}). */
final class Fingerprints1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.12.2");

    private Fingerprints1122() {}

    /**
     * FML's check of the jar's signature, asked of the jar as the user installed it; the event FML posted, or null. It was posted to a mod that asks for no
     * fingerprint too, {@code asked} being null when it wrote none. {@code source} is null when that jar is not there any more: the translated one has no signature and says nothing about the author's.
     */
    static legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLFingerprintViolationEvent violation(String modId, String asked, java.nio.file.Path source, String mainClass) {
        if (source == null) {
            LOG.warn("{}: its original jar is not where it was, so its signature is not checked", modId);
            return null;
        }
        java.util.List<String> found = new java.util.ArrayList<>();
        try {
            for (var certificate : org.kylebeep.legacyconnector.core.OriginalSignature.of(source, mainClass.replace('.', '/') + ".class")) {
                found.add(legacyconnector.v1_12_2.net.minecraftforge.fml.common.CertificateHelper.getFingerprint(certificate));
            }
        } catch (java.io.IOException | RuntimeException e) {
            LOG.warn("{}: the signature of {} could not be read: {}", modId, source.getFileName(), e.toString());
            return null;
        }
        boolean directory = java.nio.file.Files.isDirectory(source);
        if (asked != null && !asked.isEmpty()) {
            if (found.contains(asked)) return null;
            if (!directory) LOG.error("The mod {} is expecting signature {} for source {}, however there is no signature matching that description", modId, asked, source.getFileName());
        }
        return new legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLFingerprintViolationEvent(directory, source.toFile(), com.google.common.collect.ImmutableSet.copyOf(found),
                asked);
    }
}
