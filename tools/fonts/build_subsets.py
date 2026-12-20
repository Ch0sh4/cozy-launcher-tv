"""Rebuild the font subsets from the full OFL fonts in downloads/fonts.
Collects every character used anywhere in the app's Kotlin sources (kō list, word list,
moon names, holidays, kanji numerals, arrows ...) and adds composite glyphs for
ō ū ā ī ē Ō Ū Ā Ī Ē (base letter + macron), which the original fonts lack.
Run from the project root:  python tools/fonts/build_subsets.py"""
import glob
from fontTools.ttLib import TTFont
from fontTools import subset
from fontTools.ttLib.tables._g_l_y_f import Glyph, GlyphComponent

SRC = "".join(open(f, encoding="utf-8").read() for f in glob.glob("app/src/main/java/de/cozy/launcher/*.kt"))
chars = {c for c in SRC if ord(c) > 32 and ord(c) != 0xFEFF}
chars |= {chr(i) for i in range(32, 127)}
chars |= set("ÄÖÜäöüß°·„“”‘’–—…↑↓♪×¯一二三四五六七八九十百日月火水木金土曜年")
MACRON = {"ō": "o", "ū": "u", "ā": "a", "ī": "dotlessi", "ē": "e", "Ō": "O", "Ū": "U", "Ā": "A", "Ī": "I", "Ē": "E"}

def build(src, dst):
    font = TTFont(src)
    cmap = font.getBestCmap()
    want = [ord(c) for c in chars if ord(c) in cmap] + [ord(c) for c in "aeiouAEIOU¯ı"]
    opts = subset.Options(); opts.layout_features = ["*"]; opts.name_IDs = ["*"]; opts.notdef_outline = True
    opts.glyph_names = True
    s = subset.Subsetter(opts); s.populate(unicodes=want); s.subset(font)
    glyf = font["glyf"]; hmtx = font["hmtx"]; cmap = font.getBestCmap()
    names = {v: k for k, v in cmap.items()}
    mac = glyf["macron"]; mac.recalcBounds(glyf)
    order = font.getGlyphOrder()
    for ch, base in MACRON.items():
        if base not in glyf.glyphs:
            base = cmap.get(ord(base)) if len(base) == 1 else cmap.get(0x131)
            if base is None: continue
        b = glyf[base]; b.recalcBounds(glyf)
        dx = round((b.xMin + b.xMax) / 2 - (mac.xMin + mac.xMax) / 2)
        dy = round(b.yMax + 60 - mac.yMin)
        g = Glyph(); g.numberOfContours = -1; g.components = []
        for name, x, y in ((base, 0, 0), ("macron", dx, dy)):
            comp = GlyphComponent(); comp.glyphName = name; comp.x = x; comp.y = y; comp.flags = 0x4 if name == base else 0
            g.components.append(comp)
        gname = "uni%04X" % ord(ch)
        glyf.glyphs[gname] = g; order.append(gname)
        hmtx.metrics[gname] = hmtx.metrics[base]
        if "vmtx" in font: font["vmtx"].metrics[gname] = font["vmtx"].metrics[base]
        for t in font["cmap"].tables:
            if t.isUnicode(): t.cmap[ord(ch)] = gname
    font.setGlyphOrder(order)
    glyf.glyphOrder = order
    font["maxp"].numGlyphs = len(order)
    font.save(dst)
    f2 = TTFont(dst); c2 = f2.getBestCmap()
    miss = sorted(c for c in chars if ord(c) not in c2 and not c.isspace())
    print(dst, len(c2), "glyphs; still missing:", "".join(miss).encode("unicode_escape"))

build("downloads/fonts/shipporimincho_ShipporiMincho-Regular.ttf", "app/src/main/assets/fonts/shippori_mincho.ttf")
build("downloads/fonts/zenmarugothic_ZenMaruGothic-Light.ttf", "app/src/main/assets/fonts/zen_maru_light.ttf")
