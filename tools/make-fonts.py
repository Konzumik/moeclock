#!/usr/bin/env python3
"""Colour fonts (CBDT, like emoji) from Moe-Counter digits: 0-9, ':' and space. Used by the Magisk module.

  tools/.venv/bin/python -I tools/make-fonts.py <main theme> <alt theme> <out dir>

Reads tools/themes/<theme>/ (tools/fetch-theme.py) and writes <out dir>/MoeCounter.ttf and MoeCounterLewd.ttf
(the second name is from 0.1 and kept so the module updates in place). For animated GIFs the first frame is used.
The em is the digit height, so a text size in px equals the digit height on screen. CBDT keeps glyph sizes in a byte
and BearingY in a signed byte, so tall themes are scaled down to 150 px.
"""
import io
import os
import sys

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
THEMES = os.path.join(ROOT, 'tools', 'themes')
MAX_HEIGHT = 150  # BearingY = 0.8 em must fit a signed byte
DIGITS = ['zero', 'one', 'two', 'three', 'four', 'five', 'six', 'seven', 'eight', 'nine']
ORDER = ['.notdef', 'space'] + DIGITS + ['colon']


def colon(h):
    """Pixel colon, the same as the widget's: white squares with a dark rim."""
    dot = round(h * 0.11)
    img = Image.new('RGBA', (dot * 2 + 4, h))
    d = ImageDraw.Draw(img)
    for y in (round(h * 0.33), round(h * 0.62)):
        d.rectangle((dot // 2 - 2, y - 2, dot // 2 + dot + 1, y + dot + 1), fill=(0, 0, 0, 170))
        d.rectangle((dot // 2, y, dot // 2 + dot - 1, y + dot - 1), fill=(255, 255, 255, 255))
    return img


def png(img):
    b = io.BytesIO()
    img.save(b, 'PNG', optimize=True)
    return b.getvalue()


def digit(theme, i):
    for ext in ('gif', 'png'):
        path = os.path.join(THEMES, theme, f'{i}.{ext}')
        if os.path.exists(path):
            im = Image.open(path)
            im.seek(0)
            return im.convert('RGBA')
    sys.exit(f'{theme}: digit {i} missing, run tools/fetch-theme.py {theme}')


def build(theme, family, path):
    imgs = {name: digit(theme, i) for i, name in enumerate(DIGITS)}
    tallest = max(im.height for im in imgs.values())
    if tallest > MAX_HEIGHT:
        k = MAX_HEIGHT / tallest
        exact = (tallest % MAX_HEIGHT == 0)  # 300 -> 150: keep pixel art sharp
        imgs = {n: im.resize((max(1, round(im.width * k)), max(1, round(im.height * k))),
                             Image.NEAREST if exact else Image.LANCZOS) for n, im in imgs.items()}
    h = max(im.height for im in imgs.values())
    assert all(im.width <= 255 for im in imgs.values()), 'a digit is wider than 255 px'
    imgs['colon'] = colon(h)
    asc = round(h * 0.8)  # BearingY is int8, up to 127
    assert asc <= 127
    desc = h - asc
    space = imgs['colon'].width

    fb = FontBuilder(unitsPerEm=h, isTTF=True)
    fb.setupGlyphOrder(ORDER)
    cmap = {ord(str(i)): DIGITS[i] for i in range(10)}
    cmap[ord(':')] = 'colon'
    cmap[ord(' ')] = 'space'
    fb.setupCharacterMap(cmap)
    empty = TTGlyphPen(None).glyph()
    fb.setupGlyf({g: empty for g in ORDER})
    adv = {'.notdef': space, 'space': space}
    adv.update({g: imgs[g].width for g in DIGITS + ['colon']})
    fb.setupHorizontalMetrics({g: (adv[g], 0) for g in ORDER})
    fb.setupHorizontalHeader(ascent=asc, descent=-desc)
    fb.setupNameTable({'familyName': family, 'styleName': 'Regular'})
    fb.setupOS2(sTypoAscender=asc, sTypoDescender=-desc, sTypoLineGap=0,
                usWinAscent=asc, usWinDescent=desc, fsType=0)
    fb.setupPost()
    font = fb.font

    line = ''.join(f'<{k} value="{v}"/>' for k, v in [
        ('ascender', asc), ('descender', -desc), ('widthMax', max(adv.values())),
        ('caretSlopeNumerator', 0), ('caretSlopeDenominator', 0), ('caretOffset', 0),
        ('minOriginSB', 0), ('minAdvanceSB', 0), ('maxBeforeBL', 0), ('minAfterBL', 0),
        ('pad1', 0), ('pad2', 0)])
    bitmapped = DIGITS + ['colon']
    ids = [ORDER.index(g) for g in bitmapped]
    glyphs = ''.join(
        f'<cbdt_bitmap_format_17 name="{g}"><SmallGlyphMetrics>'
        f'<height value="{imgs[g].height}"/><width value="{imgs[g].width}"/><BearingX value="0"/>'
        f'<BearingY value="{imgs[g].height - desc}"/><Advance value="{imgs[g].width}"/></SmallGlyphMetrics>'
        f'<rawimagedata>{png(imgs[g]).hex()}</rawimagedata></cbdt_bitmap_format_17>'
        for g in bitmapped)
    xml = (
        '<?xml version="1.0" encoding="UTF-8"?><ttFont>'
        f'<CBDT><header version="3.0"/><strikedata index="0">{glyphs}</strikedata></CBDT>'
        '<CBLC><header version="3.0"/><strike index="0"><bitmapSizeTable>'
        f'<sbitLineMetrics direction="hori">{line}</sbitLineMetrics>'
        f'<sbitLineMetrics direction="vert">{line}</sbitLineMetrics>'
        f'<colorRef value="0"/><startGlyphIndex value="{min(ids)}"/><endGlyphIndex value="{max(ids)}"/>'
        f'<ppemX value="{h}"/><ppemY value="{h}"/><bitDepth value="32"/><flags value="1"/>'
        '</bitmapSizeTable>'
        f'<eblc_index_sub_table_1 imageFormat="17" firstGlyphIndex="{min(ids)}" lastGlyphIndex="{max(ids)}">'
        + ''.join(f'<glyphLoc name="{g}"/>' for g in bitmapped) +
        '</eblc_index_sub_table_1></strike></CBLC></ttFont>')
    tmp = path + '.ttx'
    with open(tmp, 'w') as f:
        f.write(xml)
    font.importXML(tmp)
    os.remove(tmp)
    font.save(path)
    print(f'{path}: {os.path.getsize(path)} bytes, em {h}, colon {imgs["colon"].width} px')


if __name__ == '__main__':
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main, alt, out = sys.argv[1:]
    os.makedirs(out, exist_ok=True)
    build(main, 'Moe Counter', os.path.join(out, 'MoeCounter.ttf'))
    build(alt, 'Moe Counter Alt', os.path.join(out, 'MoeCounterLewd.ttf'))
