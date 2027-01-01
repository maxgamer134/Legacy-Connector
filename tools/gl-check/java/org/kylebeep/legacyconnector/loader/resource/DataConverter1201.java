package org.kylebeep.legacyconnector.loader.resource;
/** Only for this check. */
public final class DataConverter1201 { public record Out(String path, byte[] data) {}
  public static String shader(String s) { byte[] b = s.getBytes(java.nio.charset.StandardCharsets.UTF_8); return new String(LegacyShaderConverter.restoreLegacyFog(LegacyShaderConverter.replaceRemovedTexture2D(b)), java.nio.charset.StandardCharsets.UTF_8); } }
