# Saff (صف): logo usage guide

**The idea:** the Arabic word صف (*saff*, the row worshippers stand in for jamaat), drawn as calm, even strokes on one level baseline, like a straight row. The dot of ف is the only accent. In colour it is **Dawn**, which stands for the sun, first light, and the next prayer.

## The logo family

| Use | File |
|---|---|
| Main logo on light backgrounds | `saff-horizontal.svg` (صف + saff) |
| Arabic/Urdu screens and RTL layouts | `saff-horizontal-rtl.svg` (saff + صف, so صف is read first) |
| Square spaces (splash, store, profile) | `saff-stacked.svg` |
| On Indigo or Night backgrounds | `saff-horizontal-reversed.svg`, `saff-stacked-reversed.svg`, `saff-symbol-on-tile.svg` |
| Symbol only | `saff-symbol.svg` (black master), `saff-symbol-indigo.svg`, `saff-symbol-on-night.svg` |
| 16–32 px | `saff-symbol-small.svg` (slightly heavier strokes so the loops stay open) |
| Lettering only | `saff-wordmark.svg` |
| Android launcher icon | `saff-app-icon.svg`, `saff-app-icon-round.svg`, `saff-adaptive-foreground.svg` (108 dp canvas, mark inside the 66 dp safe zone), `saff-adaptive-monochrome.svg` (themed icons) |
| Notification small icon | `saff-notification-24.svg` (white silhouette, Android tints it) |
| PNGs | `export/` (app icon 512/1024, notification 24/48/96, one-colour sets) |

All masters are filled outlines with no strokes, text or effects, so they scale cleanly. The reversed versions use slightly thinner strokes (15.5 instead of 17) because light shapes on dark look heavier.

## Colour

| Name | HEX | RGB | CMYK (approx.) | Use |
|---|---|---|---|---|
| **Saff Indigo** | `#23306B` | 35 48 107 | 67 55 0 58 | The logo, app icon tile, primary buttons |
| **Night** | `#121833` | 18 24 51 | 65 53 0 80 | Dark theme background, widgets at night |
| **Dawn** | `#F2A65A` | 242 166 90 | 0 31 63 5 | The ف dot; the single accent, **only on Indigo or Night** |
| Dawn Text | `#A65A14` | 166 90 20 | 0 46 88 35 | Accent text on light backgrounds |
| Mist | `#F4F5F9` | 244 245 249 | 2 2 0 2 | Light theme background; the logo on dark |
| Ink | `#161B33` | 22 27 51 | 57 47 0 80 | Body text |
| Slate | `#5B6280` | 91 98 128 | 29 23 0 50 | Secondary text |

Contrast (WCAG): Indigo on Mist 11.3:1 · Ink on Mist 15.6:1 · Slate on Mist 5.5:1 · Dawn on Indigo 6.1:1 · Dawn on Night 8.6:1 · Dawn Text on Mist 4.7:1. **Dawn on white is only 2.0:1, so never use it for text or the logo on light backgrounds.** On light backgrounds the logo is all Indigo, including the dot.

Why these colours: Indigo is the sky before Fajr and after Isha, the two ends of the prayer day. Other prayer apps own green, gold and teal, and Saff stays out of all three.
The CMYK values are straight conversions, so match them on a press proof before printing. No Pantone references are set yet.

## Clear space and minimum size

- **Clear space:** keep an empty margin of at least **1.5× the ف dot's diameter** on every side.
- **Minimum size:** the symbol at 24 px tall or 6 mm (use the small-size drawing below 32 px). The horizontal lockup at 96 px or 25 mm wide.

## Typography

- **Lettering "saff":** custom-drawn and part of the logo. Never retype it in a font.
- **App fonts (suggested for the redesign):** a rounded geometric sans to match the lettering for English (e.g. *Plus Jakarta Sans* or *Nunito*, both OFL), **Noto Naskh Arabic** for Arabic and **Noto Nastaliq Urdu** for Urdu. The final choice comes with the screen designs.

## Don'ts

- Don't recolour the dot on light backgrounds, add a second accent, or use Dawn for the whole mark.
- Don't stretch, slant, outline, add shadows or gradients, or put the mark on busy photos.
- Don't redraw صف in an Arabic font, and don't add a crescent, dome or star to it.
- Don't put the two lockups' parts in a different order or spacing. Use the RTL file for Arabic and Urdu.
- Don't use the large-size drawing below 32 px. Use the small one.

## Notes and open items

- **Trademark:** "Saff" and the mark have not been checked for trademark conflicts. Search the Play Store, the web and trademark registers before launch.
- **Fonts:** the logo uses no font files (all lettering is drawn), so it needs no licence.
- **Motion idea (for the opening animation):** the baseline draws from right to left (the way صف is written), like a row forming, then the Dawn dot rises into place.
- **Source:** `build_mark.py` and `build_kit.py` regenerate every file. Change the geometry there, not in the SVGs.
