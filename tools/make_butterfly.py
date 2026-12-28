# Пересобирает куски 2 (клинок), 3 (левая рукоять), 4 (правая) в knives.mesh и knives.png.
# Запуск из корня проекта: python3 tools/make_butterfly.py
import struct, math
import numpy as np
from PIL import Image, ImageDraw
ROOT = 'src/main/resources/assets/nightvisual/'
PY, PX = 0.25, 0.024

def smooth(p, n):
    """Catmull-Rom по строкам (y, xl, xr)."""
    p = np.array(p, float); out = []
    for i in range(len(p) - 1):
        a, b, c, d = p[max(i-1,0)], p[i], p[i+1], p[min(i+2,len(p)-1)]
        for t in np.linspace(0, 1, n, endpoint=False):
            out.append(0.5*((2*b)+(-a+c)*t+(2*a-5*b+4*c-d)*t*t+(-a+3*b-3*c+d)*t**3))
    out.append(p[-1]); return np.array(out)

# ---------- форма: обводка ножа с кадра ролика (пиксели увеличенного кадра) ----------
O = np.array((609.0, 490.0))                      # середина между винтами
HEAD = [(590,578),(545,547),(530,500),(550,456),(600,436),(626,418),(655,368),(690,303),(720,250),
        (750,190),(776,134),(810,95),(858,68),(900,52),(942,44),(915,82),(884,118),(866,160),
        (856,195),(863,224),(855,250),(820,282),(786,325),(756,372),(736,420),(720,466),(692,488),
        (683,522),(686,553),(660,590),(625,602)]
GRIP = [(566,466),(540,478),(470,524),(390,576),(300,620),(200,648),(90,662),(52,668),(38,690),
        (44,714),(66,730),(120,736),(230,718),(320,690),(400,646),(470,596),(535,550),(574,542)]
TIP = (0.048, 0.732)                              # конец клинка в модели
GEND = (0.053, -0.240)                            # конец рукояти в модели

def to_model(points, screen_end, model_end):
    e = np.array(screen_end, float) - O; L = np.linalg.norm(e); e /= L
    m = np.array(model_end, float) - (0, PY); M = np.linalg.norm(m); m /= M
    side_s, side_m = np.array((e[1], -e[0])), np.array((-m[1], m[0]))
    if side_m[0] < 0: side_m = -side_m
    if model_end[1] > PY: side_s = -side_s        # у клинка +x — это правая сторона при взгляде вверх
    out = []
    for p in points:
        d = np.array(p, float) - O
        out.append((0, PY) + m*(d @ e)*M/L + side_m*(d @ side_s)*0.000872)
    return np.array(out)

def slices(poly, n):
    """Многоугольник -> строки (y, левый край, правый край)."""
    lo, hi = poly[:,1].min(), poly[:,1].max(); rows = []
    for y in np.linspace(lo + 1e-4, hi - 1e-4, n):
        xs = [a[0] + (b[0]-a[0])*(y-a[1])/(b[1]-a[1])
              for a, b in zip(poly, np.roll(poly, -1, axis=0)) if (a[1]-y)*(b[1]-y) < 0]
        rows.append((y, min(xs), max(xs)))
    return np.array(rows)

blade_poly = to_model(HEAD, (942,44), TIP)
grip_poly = to_model(GRIP, (55,700), GEND)        # винт рукояти уже смещён к -x
blade = slices(blade_poly, 48)
hl = slices(grip_poly, 36)
hr = hl + (0, 0.062, 0.062)                       # вторая рукоять такая же, у своего винта
PINS = to_model([(580,463),(638,517)], (942,44), TIP)
HOOK = to_model([(548,452),(528,442),(508,446),(498,460),(505,470)], (942,44), TIP)
END_PIN = to_model([(56,690)], (55,700), GEND)[0]

def quads(rows, t, bevel):
    """Передняя половина: середина плоская, края со скосом, боковые стенки и торцы."""
    out = []
    def uv(x, y): return (2*x + 0.5, 0.74 - y)
    def quad(p, c):
        p = np.array(p, float)
        n = np.cross(p[2]-p[0], p[3]-p[1]); L = np.linalg.norm(n)
        if L < 1e-10: return
        n /= L
        if np.dot(n, p.mean(0) - c) < 0: n = -n; p = p[::-1]
        out.append(sum(([*v, *uv(v[0], v[1]), *n] for v in p), []))
    for (y0,l0,r0),(y1,l1,r1) in zip(rows[:-1], rows[1:]):
        c0, c1 = (l0+r0)/2, (l1+r1)/2
        k0l, k0r = l0+(c0-l0)*bevel, r0-(r0-c0)*bevel
        k1l, k1r = l1+(c1-l1)*bevel, r1-(r1-c1)*bevel
        e = t*0.35
        mid = np.array([(c0+c1)/2, (y0+y1)/2, -t])
        quad([(l0,y0,e),(k0l,y0,t),(k1l,y1,t),(l1,y1,e)], mid)
        quad([(k0l,y0,t),(k0r,y0,t),(k1r,y1,t),(k1l,y1,t)], mid)
        quad([(k0r,y0,t),(r0,y0,e),(r1,y1,e),(k1r,y1,t)], mid)
        side = np.array([(c0+c1)/2, (y0+y1)/2, e/2])
        quad([(l0,y0,0),(l0,y0,e),(l1,y1,e),(l1,y1,0)], side)
        quad([(r0,y0,e),(r0,y0,0),(r1,y1,0),(r1,y1,e)], side)
    for i, inward in ((0, 1), (-1, -1)):
        y,l,r = rows[i]
        quad([(l,y,0),(r,y,0),(r,y,t*0.35),(l,y,t*0.35)], np.array([(l+r)/2, y+0.01*inward, t/4]))
    return out

def screw(x, y, r, z):
    out = []
    for i in range(8):
        a, b = i*math.pi/4, (i+1)*math.pi/4
        pts = [(x,y),(x+r*math.cos(a),y+r*math.sin(a)),(x+r*math.cos(b),y+r*math.sin(b)),(x,y)]
        out.append(sum(([px,py,z,2*px+0.5,0.74-py,0,0,1] for px,py in pts), []))
    return out

def hook(z):
    """Маленький крючок у головы клинка."""
    rows = []
    for a, b in zip(HOOK[:-1], HOOK[1:]):
        t = b - a; n = np.array((-t[1], t[0])) / np.linalg.norm(t) * 0.0045
        pts = [a+n, b+n, b-n, a-n]
        if (pts[1]-pts[0])[0]*(pts[2]-pts[0])[1] - (pts[1]-pts[0])[1]*(pts[2]-pts[0])[0] < 0: pts = pts[::-1]
        rows.append(sum(([x,y,z,2*x+0.5,0.74-y,0,0,1] for x,y in pts), []))
    return rows

cells = {2: quads(blade, 0.018, 0.22) + hook(0.012)}
for x, y in PINS: cells[2] += screw(x, y, 0.0095, 0.021)
for cell, rows, dx in ((3, hl, 0.0), (4, hr, 0.062)):
    cells[cell] = quads(rows, 0.012, 0.22) + screw(END_PIN[0] + dx, END_PIN[1], 0.0095, 0.0145)

# ---------- сетка ----------
f = open(ROOT + 'knives.mesh', 'rb'); old = []
for c in range(8):
    n = struct.unpack('>i', f.read(4))[0]; old.append(f.read(n*128))
f.close()
with open(ROOT + 'knives.mesh', 'wb') as f:
    for c in range(8):
        data = b''.join(struct.pack('>32f', *q) for q in cells[c]) if c in cells else old[c]
        f.write(struct.pack('>i', len(data)//128)); f.write(data)

# ---------- текстуры ----------
S = 4
def rgb(h): return np.array([(h>>16)&255, (h>>8)&255, h&255], float)
# тень, основной, блик; второй цвет градиента вдоль ножа
SKINS = [(0x6248b8,0xa98cf5,0xd8ccff,0xb49bff), (0x8a3f8f,0xff6fa8,0xffe3b0,0xffc04a),
         (0x14104a,0x4a36d0,0xb9a8ff,0x8a2ad0), (0x6a3b00,0xf0a018,0xffe28a,0xffc830),
         (0x3a0008,0xc0182a,0xff8a8a,0x7a0814), (0x4f8fbf,0xa8e4ff,0xffffff,0xdaf6ff)]
W, H = 160*S, 320*S
yy, xx = np.mgrid[0:H, 0:W]
mx = ((xx+0.5)/W - 0.5)/2; my = 0.74 - (yy+0.5)/H

def paint(rows, skin, is_blade):
    """Ровный мягкий цвет, как в ролике: лёгкий свет по одному краю, без обводки и полос."""
    dark, base, light, other = map(rgb, SKINS[skin])
    y = np.clip(my, rows[0,0], rows[-1,0])
    l = np.interp(y, rows[:,0], rows[:,1]); r = np.interp(y, rows[:,0], rows[:,2])
    across = np.clip((mx - l)/np.maximum(r - l, 1e-4), 0, 1)
    along = np.clip((my + 0.26)/0.99, 0, 1)
    col = base + (other - base)*along[...,None]
    def mix(mask, c, k):
        nonlocal col
        col = col + (c - col)*(np.clip(mask,0,1)*k)[...,None]
    if skin == 2: mix(np.sin(38*my + 70*mx + 2*np.sin(23*my))**2, dark, 0.7)
    if skin == 3: mix((np.sin(75*my - 40*mx + 3*np.sin(19*my)) > 0.72)*1.0, rgb(0x241200), 0.85)
    if skin == 4: mix((np.abs(np.sin(55*my+90*mx) + np.sin(37*my-60*mx)) < 0.13)*1.0, rgb(0x120003), 0.9)
    mix((0.5 - across)*2, light, 0.22)
    mix((across - 0.5)*2, dark, 0.28)
    if is_blade: mix(((across > 0.62) & (my > 0.34))*1.0, light, 0.16)      # еле заметный скос
    for x, py in (PINS if is_blade else [END_PIN, END_PIN + (0.062, 0)]):
        mix((np.hypot(mx-x, my-py) < 0.011)*1.0, rgb(0x1d1450), 0.95)
    img = Image.fromarray(np.clip(col,0,255).astype(np.uint8), 'RGB').convert('RGBA')
    return img.resize((160, 320), Image.LANCZOS)

tex = Image.open(ROOT + 'textures/knives.png').convert('RGBA')
for skin in range(6):
    for cell, rows in ((2, blade), (3, hl), (4, hr)):
        tex.paste(paint(rows, skin, cell == 2), (cell*160, skin*320))
tex.save(ROOT + 'textures/knives.png', optimize=True)
print({k: len(v) for k, v in cells.items()})
