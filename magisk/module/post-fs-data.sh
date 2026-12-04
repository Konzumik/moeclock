#!/system/bin/sh
# Adds two font families to the system fonts_customization.xml. Rebuilt from the original on every boot
# (/product isn't overlaid by the module yet at this point), so a ROM update is never hidden by an old copy.
MODDIR=${0%/*}
SRC=/product/etc/fonts_customization.xml
DST=$MODDIR/system/product/etc/fonts_customization.xml
mkdir -p "${DST%/*}"
rm -f "$DST.tmp"
grep -q '</fonts-modification>' "$SRC" || { rm -f "$DST"; exit 0; }
grep -v '</fonts-modification>' "$SRC" > "$DST.tmp"
cat >> "$DST.tmp" <<'XML'
    <!-- Moe Counter (moeclock_font) -->
    <family customizationType="new-named-family" name="moe-counter">
        <font weight="400" style="normal">MoeCounter.ttf</font>
    </family>
    <family customizationType="new-named-family" name="moe-counter-lewd">
        <font weight="400" style="normal">MoeCounterLewd.ttf</font>
    </family>
</fonts-modification>
XML
chmod 644 "$DST.tmp"
mv -f "$DST.tmp" "$DST"
