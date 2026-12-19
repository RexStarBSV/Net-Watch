"""Renders the README icon images from the apps' own vector drawables.

Usage: python3 -I tools/render_icons.py   (run from the repository root; needs Pillow)
"""
import math
import re
import xml.etree.ElementTree as ET
from PIL import Image, ImageDraw

A = "{http://schemas.android.com/apk/res/android}"


def arc(p0, rx, ry, large, sweep, p1, n=48):
    x1, y1 = p0
    x2, y2 = p1
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    lam = (dx * dx) / (rx * rx) + (dy * dy) / (ry * ry)
    if lam > 1:
        rx *= math.sqrt(lam)
        ry *= math.sqrt(lam)
    num = rx * rx * ry * ry - rx * rx * dy * dy - ry * ry * dx * dx
    co = math.sqrt(max(0, num / (rx * rx * dy * dy + ry * ry * dx * dx)))
    if large == sweep:
        co = -co
    cxp, cyp = co * rx * dy / ry, -co * ry * dx / rx
    cx, cy = cxp + (x1 + x2) / 2, cyp + (y1 + y2) / 2
    a1 = math.atan2((y1 - cy) / ry, (x1 - cx) / rx)
    a2 = math.atan2((y2 - cy) / ry, (x2 - cx) / rx)
    d = a2 - a1
    if sweep and d < 0:
        d += 2 * math.pi
    if not sweep and d > 0:
        d -= 2 * math.pi
    return [(cx + rx * math.cos(a1 + d * i / n), cy + ry * math.sin(a1 + d * i / n)) for i in range(1, n + 1)]


def subpaths(d):
    toks = re.findall(r"[MmLlHhVvAaZz]|-?\d*\.?\d+(?:e-?\d+)?", d)
    i, cmd, pos, start, out, cur = 0, "", (0.0, 0.0), (0.0, 0.0), [], None

    def num():
        nonlocal i
        v = float(toks[i]); i += 1
        return v

    while i < len(toks):
        if re.match(r"[A-Za-z]", toks[i]):
            cmd = toks[i]; i += 1
            if cmd in "Zz":
                if cur: cur.append(start)
                pos = start
                continue
        if cmd in "Mm":
            x, y = num(), num()
            pos = (x, y) if cmd == "M" else (pos[0] + x, pos[1] + y)
            start = pos; cur = [pos]; out.append(cur)
            cmd = "L" if cmd == "M" else "l"
        elif cmd in "Ll":
            x, y = num(), num()
            pos = (x, y) if cmd == "L" else (pos[0] + x, pos[1] + y); cur.append(pos)
        elif cmd in "Hh":
            x = num(); pos = (x if cmd == "H" else pos[0] + x, pos[1]); cur.append(pos)
        elif cmd in "Vv":
            y = num(); pos = (pos[0], y if cmd == "V" else pos[1] + y); cur.append(pos)
        elif cmd in "Aa":
            rx, ry = num(), num(); num(); la, sw = int(num()), int(num()); x, y = num(), num()
            e = (x, y) if cmd == "A" else (pos[0] + x, pos[1] + y)
            cur.extend(arc(pos, rx, ry, la, sw, e)); pos = e
    return out


def color(s):
    s = s.lstrip("#")
    if len(s) == 8:
        a, r, g, b = (int(s[k:k + 2], 16) for k in (0, 2, 4, 6))
    else:
        a, r, g, b = 255, int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16)
    return (r, g, b, a)


def draw_vector(img, path, scale, ox=0.0, oy=0.0):
    """Draws one vector drawable onto img at pixels-per-viewport-unit `scale`."""
    root = ET.parse(path).getroot()
    vw = float(root.get(A + "viewportWidth"))
    base = scale * 1.0
    dr = ImageDraw.Draw(img)

    def walk(node, g_scale, g_tx, g_ty):
        for ch in node:
            if ch.tag == "group":
                s = float(ch.get(A + "scaleX", "1"))
                walk(ch, g_scale * s, g_tx + float(ch.get(A + "translateX", "0")) * g_scale, g_ty + float(ch.get(A + "translateY", "0")) * g_scale)
            elif ch.tag == "path":
                pts = [[(ox + (g_tx + x * g_scale) * base, oy + (g_ty + y * g_scale) * base) for x, y in sp] for sp in subpaths(ch.get(A + "pathData"))]
                if ch.get(A + "fillColor"):
                    for sp in pts:
                        if len(sp) > 2: dr.polygon(sp, fill=color(ch.get(A + "fillColor")))
                if ch.get(A + "strokeColor"):
                    w = float(ch.get(A + "strokeWidth", "1")) * g_scale * base
                    c = color(ch.get(A + "strokeColor"))
                    for sp in pts:
                        dense = []
                        for (x1, y1), (x2, y2) in zip(sp, sp[1:]):
                            n = max(1, int(math.hypot(x2 - x1, y2 - y1) / (w / 4 + 0.5)))
                            dense += [(x1 + (x2 - x1) * k / n, y1 + (y2 - y1) * k / n) for k in range(n)]
                        dense.append(sp[-1])
                        for x, y in dense:
                            dr.ellipse([x - w / 2, y - w / 2, x + w / 2, y + w / 2], fill=c)

    walk(root, 1.0, 0.0, 0.0)


def launcher(bg, fg, size, ss=4):
    big = size * ss
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    draw_vector(img, bg, big / 108.0)
    draw_vector(img, fg, big / 108.0)
    mask = Image.new("L", (big, big), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, big - 1, big - 1], fill=255)
    img.putalpha(Image.composite(img.getchannel("A"), Image.new("L", (big, big), 0), mask))
    return img.resize((size, size), Image.LANCZOS)


def tray(path, size, ss=4):
    big = size * ss
    img = Image.new("RGBA", (big, big), (34, 34, 38, 255))
    draw_vector(img, path, big / 24.0 * 0.75, ox=big * 0.125, oy=big * 0.125)
    return img.resize((size, size), Image.LANCZOS)


def save(img, name):
    img.save("docs/images/" + name, format="PNG", optimize=True)   # no pnginfo: no text metadata


if __name__ == "__main__":
    app = "app/src/main/res/drawable/"
    fix = "fix/src/main/res/drawable/"
    save(launcher(app + "ic_launcher_background.xml", app + "ic_launcher_foreground.xml", 192), "netwatch-icon.png")
    save(launcher(fix + "ic_fix_background.xml", fix + "ic_launcher_foreground.xml", 192), "netwatch-fix-icon.png")
    save(tray(app + "ic_stat_watching.xml", 96), "tray-watching.png")
    save(tray(app + "ic_stat_lost.xml", 96), "tray-lost.png")
