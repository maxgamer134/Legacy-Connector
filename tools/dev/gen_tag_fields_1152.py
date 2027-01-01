"""Tag constants of Minecraft 1.15 (forward stage A0): BlockTags.LEAVES, ItemTags.LOGS, FluidTags.WATER, Forge's Tags.Items.INGOTS ... were typed Tag
(Tag1171 in translated code) where 1.16 typed them Tag.Named. The 1.17.1 stage already answers every such constant by name (Tags1171.blockField and
friends, rows with the Tag1171$Named descriptor); this writes the same rows for the 1.15 descriptor into forward/1.15.2/mc-fields.tsv, answered by
LegacyTagWrapper1152's helpers (the same values, typed Tag1171). Run again after the 1.17.1 rows change.

    py -3 tools/dev/gen_tag_fields_1152.py
"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[2]
FWD = ROOT / "loader/src/main/resources/legacyconnector/forward"
SRC = FWD / "1.17.1/mc-fields.tsv"
OUT = FWD / "1.15.2/mc-fields.tsv"
NAMED = "Lorg/kylebeep/legacyconnector/v1_17_1/migrate/Tag1171$Named;"
TAG = "Lorg/kylebeep/legacyconnector/v1_17_1/migrate/Tag1171;"
HELPERS = {"Tags1171.blockField": "blockField", "Tags1171.itemField": "itemField", "Tags1171.fluidField": "fluidField",
           "Tags1171.entityTypeField": "entityTypeField", "Tags1171.forgeItemField": "forgeItemField",
           "Tags1171.forgeBlockField": "forgeBlockField", "Tags1171.forgeFluidField": "forgeFluidField"}
HELPER = "org/kylebeep/legacyconnector/v1_15_2/migrate/LegacyTagWrapper1152."
BEGIN, END = "# BEGIN gen_tag_fields_1152.py", "# END gen_tag_fields_1152.py"

rows = []
for line in SRC.read_text(encoding="utf-8").splitlines():
    f = line.split("\t")
    if line.startswith("#") or len(f) < 6 or f[2] != NAMED or f[4] != "none-name":
        continue
    method = next((m for k, m in HELPERS.items() if f[5].endswith(k)), None)
    if method:
        rows.append("\t".join([f[0], f[1], TAG, "-", "none-name", HELPER + method]))
rows = sorted(set(rows))

head = ("# 1.15.2 -> 1.16.5 (forward stage A0): static fields (columns as forward/1.20.1/mc-fields.tsv: owner, name, old descriptor, new name, new descriptor, post).\n"
        "# Keys are final host names with the 1.15 descriptor.\n")
text = OUT.read_text(encoding="utf-8") if OUT.exists() else head
if BEGIN in text:
    text = text[:text.index(BEGIN)] + text[text.index(END) + len(END) + 1:]
block = BEGIN + " (1.15 tag constants were typed Tag; the 1.17.1 stage's rows answer them by name)\n" + "\n".join(rows) + "\n" + END + "\n"
OUT.write_text(text.rstrip("\n") + "\n" + block, encoding="utf-8")
print(len(rows), "rows written to", OUT.relative_to(ROOT))
