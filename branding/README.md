# Umbra branding

![Social preview](social-preview.png)

## The mark

A total eclipse, with Stealth's paper plane flying out of it.

- The **umbra** is the darkest part of a shadow. The dark disc and its corona stand for that.
- The **plane** is Stealth's lavender plane with the two-pronged keel, so the link to Stealth is plain to see. It casts its own shadow on the disc.
- The **corona and keel** use Stealth's pink-to-purple gradient.
- The **background** is Stealth's icon background, kept as it was.

The themed (monochrome) icon is the ring and the plane. The ring opens where the plane crosses it.

## Palette

| Use                     | Colour    |
|-------------------------|-----------|
| Icon background         | `#121212` |
| Eclipse disc            | `#08080B` |
| Plane (paper)           | `#EBEBFF` |
| Gradient, start (pink)  | `#FF5C9A` |
| Gradient, end (purple)  | `#9E66E0` |

## Type

- Wordmark: `app/src/main/res/font/stealth_medium.ttf`, the font Stealth used for its title.
- Text: Lato (light and semibold), as used in the app.

Both fonts are under the SIL Open Font License 1.1.

## Files

| File                    | What it is |
|-------------------------|------------|
| `make.py`               | The source of truth: draws the mark once, then writes the SVGs here and the launcher icon's vector drawables (`ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`). |
| `render.js`             | Renders the PNGs from those SVGs with Playwright's Chromium. |
| `umbra-mark.svg`        | The mark on a transparent background. |
| `umbra-icon.svg`        | The full 108-unit adaptive icon, with background. |
| `umbra-icon-legacy.svg` | The icon cropped to the visible area, for the pre-Android 8 PNGs. |
| `umbra-monochrome.svg`  | The themed-icon layer. |
| `social-preview.png`    | GitHub social preview (1280×640). |
| `preview-sheet.png`     | Check sheet: launcher masks, the themed icon, and small sizes. |

`render.js` also writes these files:

- the `mipmap-*/ic_launcher*.png` icons;
- `fastlane/metadata/android/en-US/images/icon.png` (512×512);
- `fastlane/metadata/android/en-US/images/featureGraphic.png` (1024×500).

## Regenerating

```bash
python3 branding/make.py && NODE_PATH=$(npm root -g) node branding/render.js
```

`LauncherIconTest` draws the real adaptive icon with Robolectric and checks a few pixels. If you change the shapes, run it and update its expectations:

```bash
./gradlew testDebugUnitTest --tests '*LauncherIconTest' -PthemeRenderDir=/tmp/icon
```

## GitHub social preview

GitHub doesn't read this from the repository. Upload `social-preview.png` under **Settings → General → Social preview**.
