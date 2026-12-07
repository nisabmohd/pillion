"""Converts Solar icons (480 Design, CC BY 4.0) into Pillion's vector drawables (ported from Burrow).

One style everywhere: Linear (outline), chevrons included (docs/DESIGN.md). Never filled or duotone. Viewport 24,
white paint (tint it in Compose). Output: app/src/main/res/drawable/ic_<meaning>.xml

usage: curl -o icons.json https://cdn.jsdelivr.net/npm/@iconify-json/solar@1.2.2/icons.json
       python3 tools/solar_icon.py icons.json            # every icon in ICONS
       python3 tools/solar_icon.py icons.json bolt       # one
A new icon: add "meaning": "solar-name-style" to ICONS and run it for that meaning.
"""
import json, os, sys
import xml.etree.ElementTree as ET

OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "app", "src", "main", "res", "drawable")
D = "linear"
ICONS = {
    "settings": f"settings-{D}", "bluetooth": f"bluetooth-wave-{D}", "bell": f"bell-{D}", "map": f"map-{D}",
    "map_point": f"map-point-{D}", "home": f"home-2-{D}", "work": f"case-round-{D}", "history": f"history-{D}",
    "add": f"add-circle-{D}", "search": f"magnifer-{D}", "phone": f"phone-calling-rounded-{D}",
    "sms": f"chat-round-dots-{D}", "bolt": f"bolt-{D}", "play": f"play-{D}", "widget": f"widget-2-{D}",
    "danger": f"danger-triangle-{D}", "refresh": f"refresh-{D}", "send": f"plain-{D}",
    "switch": f"transfer-horizontal-{D}", "trash": f"trash-bin-trash-{D}", "stop": f"stop-circle-{D}",
    "forward": f"forward-{D}", "flag": f"flag-{D}", "gps": f"gps-{D}", "letter": f"letter-{D}", "like": f"like-{D}",
    "bug": f"bug-{D}", "hand_heart": f"hand-heart-{D}", "cup": f"cup-hot-{D}", "heart": f"heart-{D}",
    "star": f"star-{D}", "code": f"code-{D}", "info": f"info-circle-{D}", "close": f"close-circle-{D}",
    "check": f"check-circle-{D}", "routing": f"routing-2-{D}", "pen": f"pen-2-{D}",
    "chevron_left": "alt-arrow-left-linear", "chevron_right": "alt-arrow-right-linear",
}


def f(v):
    return f"{float(v):g}"


def path_data(kind, a):
    if kind == "path":
        return a["d"]
    if kind in ("circle", "ellipse"):
        cx, cy = float(a["cx"]), float(a["cy"])
        rx = float(a.get("r", a.get("rx")))
        ry = float(a.get("r", a.get("ry")))
        return (f"M{f(cx - rx)},{f(cy)}a{f(rx)},{f(ry)} 0 1,0 {f(2 * rx)},0"
                f"a{f(rx)},{f(ry)} 0 1,0 {f(-2 * rx)},0Z")
    if kind == "rect":
        x, y, w, h = (float(a.get(k, 0)) for k in ("x", "y", "width", "height"))
        r = min(float(a.get("rx", a.get("ry", 0))), w / 2, h / 2)
        if not r:
            return f"M{f(x)},{f(y)}h{f(w)}v{f(h)}h{f(-w)}Z"
        return (f"M{f(x + r)},{f(y)}h{f(w - 2 * r)}a{f(r)},{f(r)} 0 0 1 {f(r)},{f(r)}v{f(h - 2 * r)}"
                f"a{f(r)},{f(r)} 0 0 1 {f(-r)},{f(r)}h{f(-(w - 2 * r))}a{f(r)},{f(r)} 0 0 1 {f(-r)},{f(-r)}"
                f"v{f(-(h - 2 * r))}a{f(r)},{f(r)} 0 0 1 {f(r)},{f(-r)}Z")
    raise ValueError(f"unknown element {kind}")


INHERITED = ("fill", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin", "fill-rule")


def shapes(body):
    """(pathData, paint) for every shape; <g> passes paint, opacity and fill-rule down to its children."""
    out = []

    def walk(el, alpha, paint):
        a = dict(el.attrib)
        # A circle moved or flipped by a plain matrix (Solar's info dot: matrix(1 0 0 -1 11 9)): fold it into cx / cy.
        if "transform" in a and el.tag == "circle":
            m = [float(x) for x in a["transform"].removeprefix("matrix(").rstrip(")").replace(",", " ").split()]
            if a["transform"].startswith("matrix(") and len(m) == 6 and m[1] == m[2] == 0 and abs(m[0]) == abs(m[3]) == 1:
                a["cx"] = str(m[0] * float(a.get("cx", 0)) + m[4])
                a["cy"] = str(m[3] * float(a.get("cy", 0)) + m[5])
                del a["transform"]
        if "transform" in a or "clip-path" in a or "mask" in a or "stroke-dasharray" in a:
            raise ValueError(f"unsupported attribute on <{el.tag}>")
        alpha *= float(a.get("opacity", 1))
        paint = {**paint, **{k: a[k] for k in INHERITED if k in a}}
        if el.tag == "g":
            for c in el:
                walk(c, alpha, paint)
        elif el.tag in ("path", "circle", "ellipse", "rect"):
            out.append((path_data(el.tag, a), {**paint, "alpha": alpha}))
        elif el.tag != "defs":
            raise ValueError(f"unknown element <{el.tag}>")

    for el in ET.fromstring(f"<svg>{body}</svg>"):
        walk(el, 1.0, {"fill": "currentColor"})
    return out




def drawable(meaning, solar, els):
    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        f'<!-- Solar {solar} by 480 Design, CC BY 4.0 (tools/solar_icon.py). Tint it in Compose. -->',
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">',
    ]
    for d, p in els:
        attrs = []
        alpha = p["alpha"]
        if p.get("fill", "none") != "none":
            attrs.append('android:fillColor="@android:color/white"')
            if p.get("fill-rule") == "evenodd":
                attrs.append('android:fillType="evenOdd"')
            if alpha != 1:
                attrs.append(f'android:fillAlpha="{f(alpha)}"')
        if p.get("stroke", "none") != "none":
            attrs.append('android:strokeColor="@android:color/white"')
            attrs.append(f'android:strokeWidth="{p.get("stroke-width", "1")}"')
            if p.get("stroke-linecap") in ("round", "square"):
                attrs.append(f'android:strokeLineCap="{p["stroke-linecap"]}"')
            if p.get("stroke-linejoin") in ("round", "bevel"):
                attrs.append(f'android:strokeLineJoin="{p["stroke-linejoin"]}"')
            if alpha != 1:
                attrs.append(f'android:strokeAlpha="{f(alpha)}"')
        if attrs:
            lines.append(f'    <path {" ".join(attrs)} android:pathData="{d}" />')
    lines.append("</vector>")
    return "\n".join(lines) + "\n"


def main(path, names):
    icons = json.load(open(path))["icons"]
    problems = []
    for meaning in names or sorted(ICONS):
        solar = ICONS[meaning]
        try:
            if solar not in icons:
                raise ValueError("not in the set")
            els = shapes(icons[solar]["body"])
        except ValueError as e:
            problems.append(f"{meaning}: {solar}: {e}")
            continue
        open(os.path.join(OUT, f"ic_{meaning}.xml"), "w").write(drawable(meaning, solar, els))
    if problems:
        sys.exit("\n".join(problems))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2:])
