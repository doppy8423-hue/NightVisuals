# Пересобирает куски 2 (клинок), 3 (левая рукоять), 4 (правая) в knives.mesh и knives.png.
# Запуск из корня проекта: python3 tools/make_butterfly.py
import struct, math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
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

# ---------- форма ----------
blade = smooth([(0.225,-0.030,0.030),(0.262,-0.043,0.043),(0.305,-0.028,0.028),(0.370,-0.033,0.036),
                (0.450,-0.038,0.043),(0.520,-0.040,0.046),(0.565,-0.038,0.047),(0.590,-0.034,0.068),
                (0.625,-0.026,0.064),(0.675,-0.006,0.062),(0.710,0.018,0.060),(0.732,0.048,0.052)], 3)

def handle(sign):
    rows = []
    for s in np.linspace(0, 1, 30):
        y = PY + 0.022 - s * 0.527
        c = sign * (PX + 0.031 * s + 0.036 * math.sin(math.pi * s))
        w = 0.040 - 0.009 * math.sin(math.pi * min(1, s * 1.15))
        if s > 0.90: w = 0.035
        if s < 0.04: w *= 0.75
        if s > 0.975: w *= 0.7
        rows.append((y, c - w, c + w))
    return np.array(rows[::-1])          # по возрастанию y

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

def centre(rows, y): return (np.interp(y, rows[:,0], rows[:,1]) + np.interp(y, rows[:,0], rows[:,2])) / 2

hl, hr = handle(-1), handle(1)
END = PY + 0.022 - 0.527 + 0.04
cells = {2: quads(blade, 0.010, 0.55)}
for cell, rows, sg in ((3, hl, -1), (4, hr, 1)):
    cells[cell] = (quads(rows, 0.017, 0.38) + screw(sg*PX, PY, 0.014, 0.022)
                   + screw(centre(rows, END), END, 0.012, 0.021))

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
SKINS = [(0x6a55b8,0xb7a2ff,0xeee8ff,0xb7a2ff), (0x8a3f8f,0xff6fa8,0xffe3b0,0xffc04a),
         (0x14104a,0x4a36d0,0xb9a8ff,0x8a2ad0), (0x6a3b00,0xf0a018,0xffe28a,0xffc830),
         (0x3a0008,0xc0182a,0xff8a8a,0x7a0814), (0x4f8fbf,0xa8e4ff,0xffffff,0xdaf6ff)]
W, H = 160*S, 320*S
yy, xx = np.mgrid[0:H, 0:W]
mx = ((xx+0.5)/W - 0.5)/2; my = 0.74 - (yy+0.5)/H

def paint(rows, skin, is_blade, sg):
    dark, base, light, other = map(rgb, SKINS[skin])
    y = np.clip(my, rows[0,0], rows[-1,0])
    l = np.interp(y, rows[:,0], rows[:,1]); r = np.interp(y, rows[:,0], rows[:,2])
    across = np.clip((mx - l)/np.maximum(r - l, 1e-4), 0, 1)          # 0 левый край, 1 правый
    along = np.clip((my + 0.26)/0.99, 0, 1)
    col = base + (other - base)*along[...,None]
    def mix(mask, c, k):
        nonlocal col
        col = col + (c - col)*(np.clip(mask,0,1)*k)[...,None]
    if skin == 2: mix(np.sin(38*my + 70*mx + 2*np.sin(23*my))**2, dark, 0.75)
    if skin == 3: mix((np.sin(75*my - 40*mx + 3*np.sin(19*my)) > 0.72)*1.0, rgb(0x241200), 0.85)
    if skin == 4: mix((np.abs(np.sin(55*my+90*mx) + np.sin(37*my-60*mx)) < 0.13)*1.0, rgb(0x120003), 0.9)
    mix((0.5 - across)*2, light, 0.45)                                 # свет слева
    mix((across - 0.55)*2.2, dark, 0.60)                               # тень справа
    edge = np.minimum(across, 1-across)*(r-l)
    mix((edge < 0.006)*1.0, light, 0.80)                               # кромка
    if is_blade:
        ground = (across > 0.68) & (edge >= 0.006) & (my > 0.31)
        mix(ground*1.0, light, 0.40)                                   # скос лезвия
        mix(((np.abs(across-0.38) < 0.07) & (my > 0.33) & (my < 0.62))*1.0, dark, 0.45)  # дол
        mix(np.exp(-((my + 0.9*mx - 0.52)/0.022)**2), light, 0.55)     # отсвет
        for py in (PY,):
            for s in (-1, 1): mix((np.hypot(mx-s*PX, my-py) < 0.011)*1.0, rgb(0x1a1230), 0.9)
    else:
        groove = (np.abs(across-0.5) < 0.10) & (my < PY-0.07) & (my > END+0.05)
        mix(groove*1.0, dark, 0.55)
        for hy in (PY, END):
            cx = sg*PX if hy == PY else centre(rows, END)
            d = np.hypot(mx-cx, my-hy)
            mix((d < 0.017)*1.0, light, 0.85); mix((d < 0.0105)*1.0, rgb(0x1a1230), 0.95)
    mask = Image.new('L', (W, H), 0)
    pts = [((2*x+0.5)*W, (0.74-y)*H) for y,x,_ in rows] + [((2*x+0.5)*W, (0.74-y)*H) for y,_,x in rows[::-1]]
    ImageDraw.Draw(mask).polygon(pts, fill=255)
    wide = mask.filter(ImageFilter.MaxFilter(2*S+1))          # запас, чтобы края не просвечивали
    img = Image.fromarray(np.clip(col,0,255).astype(np.uint8), 'RGB').convert('RGBA'); img.putalpha(wide)
    return img.resize((160, 320), Image.LANCZOS)

tex = Image.open(ROOT + 'textures/knives.png').convert('RGBA')
for skin in range(6):
    for cell, rows, sg in ((2, blade, 0), (3, hl, -1), (4, hr, 1)):
        tex.paste(paint(rows, skin, cell == 2, sg), (cell*160, skin*320))
tex.save(ROOT + 'textures/knives.png', optimize=True)
print({k: len(v) for k, v in cells.items()})
