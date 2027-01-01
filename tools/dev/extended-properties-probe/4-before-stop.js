var o = "";
if (L18) o += P("far horse reloaded", function () { var h = level.getEntity(farId); return h == null ? "NOT THERE" : "new object=" + (h !== farH) + " " + tol(h); });
o += P("before stop", function () { return (L18 ? "near horse " + nearId + " " + tol(level.getEntity(nearId)) + "\n   " : "") + pstate(sp1); });
o;
