var o = "";
if (L18) o += P("far chunk", function () { var gone = level.getEntity(farId) == null; level.setChunkForced(200, 200, true); level.getChunk(200, 200); return "unloaded=" + gone + " removed=" + farH.getRemovalReason(); });
o;
