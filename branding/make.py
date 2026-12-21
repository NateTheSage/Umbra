#!/usr/bin/env python3
"""
Umbra's mark, from one set of shapes, as SVG (for the store icon and social images)
and as Android vector drawables (the launcher icon's foreground and monochrome layers).

The mark: a total eclipse (the umbra is the darkest part of a shadow) with Stealth's
paper plane flying out of it, casting its own shadow on the disc. The corona and the
plane's fold use Stealth's pink-to-purple gradient.

Coordinates are in the adaptive icon's 108 x 108 space; everything stays inside the
66-unit safe circle so no launcher mask cuts it.

    python3 branding/make.py      # writes branding/*.svg and the app's icon drawables
    node branding/render.js       # renders the PNGs from them
"""
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "branding"
RES = ROOT / "app/src/main/res/drawable"

BACKGROUND = "#121212"   # Stealth's icon background, kept
DISC = "#08080B"
PAPER = "#EBEBFF"        # Stealth's plane colour
PINK = "#FF5C9A"
PURPLE = "#9E66E0"

CENTER = (54.0, 54.0)
RING_R = 29.0
RING_W = 2.8
GLOW_W = 8.0
GLOW_ALPHA = 0.22
DISC_R = RING_R - RING_W / 2

# The plane, pointing up and to the right, out of the eclipse.
TIP = (77.5, 30.5)
LEFT = (30.5, 53.0)
NOTCH = (48.5, 59.0)
BOTTOM = (55.0, 79.5)
SHADOW_OFFSET = (2.2, 3.2)
SHADOW_ALPHA = 0.55
CORNER = 2.2                  # rounding of the paper's corners (stroke width)

# Gradient: pink at the upper right, purple at the lower left.
GRAD = ((80.0, 28.0), (28.0, 80.0))


def f(v):
    return f"{v:.2f}".rstrip("0").rstrip(".")


def poly(points, offset=(0, 0)):
    dx, dy = offset
    head, *rest = points
    return f"M{f(head[0] + dx)},{f(head[1] + dy)}" + "".join(
        f"L{f(x + dx)},{f(y + dy)}" for x, y in rest) + "Z"


def circle(r, c=CENTER):
    cx, cy = c
    return (f"M{f(cx - r)},{f(cy)}A{f(r)},{f(r)} 0 1,0 {f(cx + r)},{f(cy)}"
            f"A{f(r)},{f(r)} 0 1,0 {f(cx - r)},{f(cy)}Z")


def arc(r, start_deg, end_deg, c=CENTER):
    """Clockwise (screen) arc from start to end, angles from +x towards +y."""
    cx, cy = c
    a0, a1 = math.radians(start_deg), math.radians(end_deg)
    sweep = (end_deg - start_deg) % 360
    large = 1 if sweep > 180 else 0
    x0, y0 = cx + r * math.cos(a0), cy + r * math.sin(a0)
    x1, y1 = cx + r * math.cos(a1), cy + r * math.sin(a1)
    return f"M{f(x0)},{f(y0)}A{f(r)},{f(r)} 0 {large},1 {f(x1)},{f(y1)}"




def along(u, v):
    """A point u units back from the tip along the plane's axis, v to its right."""
    s = math.sqrt(0.5)
    return (TIP[0] + (-u + v) * s, TIP[1] + (u + v) * s)


BODY = [TIP, LEFT, NOTCH, BOTTOM]
# Stealth's fold: a narrow keel from near the tip whose two-pronged tail sticks out
# of the notch between the wings.
KEEL = [along(9, 0), along(52.5, -7.5), along(45, 0), along(52.5, 7.5)]


def ring_gap():
    """Angles where the plane crosses the ring, widened, for the one-colour icon."""
    def crossings(p, q):
        out = []
        for i in range(2001):
            t = i / 2000
            x, y = p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t
            out.append((abs(math.dist((x, y), CENTER) - RING_R), x, y))
        _, x, y = min(out)
        return math.degrees(math.atan2(y - CENTER[1], x - CENTER[0]))
    a = crossings(TIP, LEFT)
    b = crossings(TIP, BOTTOM)
    lo, hi = sorted([a, b])
    return lo - 9, hi + 9


# ---------------------------------------------------------------- SVG

def svg_mark(with_background, view="0 0 108 108", size=108, plane_only=False):
    (gx0, gy0), (gx1, gy1) = GRAD
    defs = f"""<defs>
  <linearGradient id="g" gradientUnits="userSpaceOnUse" x1="{gx0}" y1="{gy0}" x2="{gx1}" y2="{gy1}">
    <stop offset="0" stop-color="{PINK}"/><stop offset="1" stop-color="{PURPLE}"/>
  </linearGradient>
</defs>"""
    defs = defs.replace("</defs>", f'  <clipPath id="disc"><path d="{circle(DISC_R)}"/></clipPath>\n</defs>')
    parts = [defs]
    if with_background:
        parts.append(f'<rect width="108" height="108" fill="{BACKGROUND}"/>')
    if not plane_only:
        parts += [
            f'<path d="{circle(RING_R)}" fill="none" stroke="url(#g)" stroke-width="{GLOW_W}" stroke-opacity="{GLOW_ALPHA}"/>',
            f'<path d="{circle(DISC_R)}" fill="{DISC}"/>',
            f'<path d="{circle(RING_R)}" fill="none" stroke="url(#g)" stroke-width="{RING_W}"/>',
        ]
    parts += [
        f'<g clip-path="url(#disc)" fill="#000" stroke="#000" stroke-width="{CORNER}" stroke-linejoin="round" opacity="{SHADOW_ALPHA}">'
        f'<path d="{poly(BODY, SHADOW_OFFSET)}"/><path d="{poly(KEEL, SHADOW_OFFSET)}"/></g>',
        f'<path d="{poly(BODY)}" fill="{PAPER}" stroke="{PAPER}" stroke-width="{CORNER}" stroke-linejoin="round"/>',
        f'<path d="{poly(KEEL)}" fill="url(#g)" stroke="url(#g)" stroke-width="0.6" stroke-linejoin="round"/>',
    ]
    body = "\n".join(parts)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{view}" width="{size}" height="{size}">\n'
            f"{body}\n</svg>\n")


def svg_monochrome():
    lo, hi = ring_gap()
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="108" height="108">\n'
            f'<path d="{arc(RING_R, hi, lo + 360)}" fill="none" stroke="#000" stroke-width="{RING_W + 0.6}" stroke-linecap="round"/>\n'
            f'<path d="{poly(BODY)}" fill="#000" stroke="#000" stroke-width="{CORNER}" stroke-linejoin="round"/>\n'
            f'<path d="{poly(KEEL)}" fill="#000" stroke="#000" stroke-width="0.6" stroke-linejoin="round"/>\n'
            f"</svg>\n")


# ---------------------------------------------------------------- Android

HEADER = """<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by branding/make.py; edit that, not this. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"{aapt}
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
"""


def gradient_attr(name):
    (gx0, gy0), (gx1, gy1) = GRAD
    return f"""        <aapt:attr name="android:{name}">
            <gradient
                android:type="linear"
                android:startX="{gx0}" android:startY="{gy0}"
                android:endX="{gx1}" android:endY="{gy1}"
                android:startColor="{PINK}"
                android:endColor="{PURPLE}"/>
        </aapt:attr>
"""


def vector_foreground():
    aapt = '\n    xmlns:aapt="http://schemas.android.com/aapt"'
    return HEADER.format(aapt=aapt) + f"""    <!-- Corona glow -->
    <path
        android:pathData="{circle(RING_R)}"
        android:strokeWidth="{GLOW_W}"
        android:strokeAlpha="{GLOW_ALPHA}">
{gradient_attr("strokeColor")}    </path>
    <!-- The eclipsed disc -->
    <path
        android:pathData="{circle(DISC_R)}"
        android:fillColor="{DISC}"/>
    <!-- Corona -->
    <path
        android:pathData="{circle(RING_R)}"
        android:strokeWidth="{RING_W}">
{gradient_attr("strokeColor")}    </path>
    <!-- The plane's shadow, falling on the disc only -->
    <group>
        <clip-path android:pathData="{circle(DISC_R)}"/>
        <path
            android:pathData="{poly(BODY, SHADOW_OFFSET)}{poly(KEEL, SHADOW_OFFSET)}"
            android:fillColor="#000000"
            android:fillAlpha="{SHADOW_ALPHA}"
            android:strokeColor="#000000"
            android:strokeAlpha="{SHADOW_ALPHA}"
            android:strokeWidth="{CORNER}"
            android:strokeLineJoin="round"/>
    </group>
    <!-- Stealth's paper plane -->
    <path
        android:pathData="{poly(BODY)}"
        android:fillColor="{PAPER}"
        android:strokeColor="{PAPER}"
        android:strokeWidth="{CORNER}"
        android:strokeLineJoin="round"/>
    <path
        android:pathData="{poly(KEEL)}"
        android:strokeWidth="0.6"
        android:strokeLineJoin="round">
{gradient_attr("fillColor")}{gradient_attr("strokeColor")}    </path>
</vector>
"""


def vector_monochrome():
    lo, hi = ring_gap()
    return HEADER.format(aapt="") + f"""    <!-- Themed icons (Android 13+): one colour, so the ring opens where the plane crosses it -->
    <path
        android:pathData="{arc(RING_R, hi, lo + 360)}"
        android:strokeColor="#FFFFFFFF"
        android:strokeWidth="{f(RING_W + 0.6)}"
        android:strokeLineCap="round"/>
    <path
        android:pathData="{poly(BODY)}{poly(KEEL)}"
        android:fillColor="#FFFFFFFF"
        android:strokeColor="#FFFFFFFF"
        android:strokeWidth="{CORNER}"
        android:strokeLineJoin="round"/>
</vector>
"""


def main():
    (OUT / "umbra-mark.svg").write_text(svg_mark(with_background=False))
    (OUT / "umbra-icon.svg").write_text(svg_mark(with_background=True))
    # Legacy and store icons show the adaptive icon's inner 72 x 72.
    (OUT / "umbra-icon-legacy.svg").write_text(svg_mark(with_background=True, view="18 18 72 72", size=72))
    (OUT / "umbra-monochrome.svg").write_text(svg_monochrome())
    (RES / "ic_launcher_foreground.xml").write_text(vector_foreground())
    (RES / "ic_launcher_monochrome.xml").write_text(vector_monochrome())
    print("ring gap for monochrome:", [round(a, 1) for a in ring_gap()])


if __name__ == "__main__":
    main()
