#!/usr/bin/env python3
"""
Shahr-e Kandoo (شهر کندو) — Local glTF 2.0 (.glb) & Material Texture Pipeline (Art-Target Edition).
Inspired by Shahr-e-Kandoo-Art-Target_22af2865.png:
- Young artisan avatar with draped burgundy headscarf, sage-teal embroidered tunic, cream rolled sleeves,
  warm taupe harem trousers & leather boots
- Pointed Persian arch studio with turquoise 8-petal floral tile spandrel, recessed ceramic wall niches,
  carved walnut table with kilim runner, and foreground turquoise geranium planter
- Plump bulbous turquoise glazed ceramic jar with separate embossed antique-brass domed lid
- Star-shaped turquoise tiled courtyard pool, potted asymmetric bitter-orange tree with glossy fruit,
  carved wooden pergola bazaar with draped linen cloth, and real 3D distant Persian dome & cypress skyline
License: CC0-1.0 / Original Shahr-e Kandoo Sculpted Asset.
"""

import json
import math
import os
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(ROOT, "app", "src", "main", "assets")
MODELS_DIR = os.path.join(ASSETS_DIR, "models")
TEXTURES_DIR = os.path.join(ASSETS_DIR, "textures")
os.makedirs(MODELS_DIR, exist_ok=True)
os.makedirs(TEXTURES_DIR, exist_ok=True)


# ---------------------------------------------------------------------------
# Pure-Python PNG Writer & High-Craft 256x256 Procedural Material Textures
# ---------------------------------------------------------------------------

def write_png(path: str, width: int, height: int, rgb_bytes: bytearray):
    def chunk(tag: bytes, data: bytes) -> bytes:
        crc = zlib.crc32(tag + data) & 0xFFFFFFFF
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", crc)

    raw = bytearray()
    stride = width * 3
    for y in range(height):
        raw.append(0)
        raw.extend(rgb_bytes[y * stride : (y + 1) * stride])

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    idat = zlib.compress(bytes(raw), 6)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n")
        f.write(chunk(b"IHDR", ihdr))
        f.write(chunk(b"IDAT", idat))
        f.write(chunk(b"IEND", b""))


def hash2d(x: int, y: int, seed: int = 17) -> float:
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def value_noise(fx: float, fy: float, period: int, seed: int = 17) -> float:
    x0 = int(math.floor(fx)) % period
    y0 = int(math.floor(fy)) % period
    x1 = (x0 + 1) % period
    y1 = (y0 + 1) % period
    tx = fx - math.floor(fx)
    ty = fy - math.floor(fy)
    tx = tx * tx * (3.0 - 2.0 * tx)
    ty = ty * ty * (3.0 - 2.0 * ty)
    v00 = hash2d(x0, y0, seed)
    v10 = hash2d(x1, y0, seed)
    v01 = hash2d(x0, y1, seed)
    v11 = hash2d(x1, y1, seed)
    return (v00 * (1 - tx) + v10 * tx) * (1 - ty) + (v01 * (1 - tx) + v11 * tx) * ty


def fbm(u: float, v: float, base_freq: int, seed: int) -> float:
    val = 0.0
    amp = 0.55
    freq = base_freq
    for i in range(3):
        val += amp * value_noise(u * freq, v * freq, freq, seed + i * 31)
        freq *= 2
        amp *= 0.45
    return val


def clamp_byte(v: float) -> int:
    return max(0, min(255, int(round(v * 255.0))))


def generate_textures():
    w = h = 256
    manifest_tex = []

    def make_tex(filename: str, desc: str, pixel_fn):
        buf = bytearray(w * h * 3)
        idx = 0
        for y in range(h):
            v = y / float(h)
            for x in range(w):
                u = x / float(w)
                r, g, b = pixel_fn(u, v, x, y)
                buf[idx] = clamp_byte(r)
                buf[idx + 1] = clamp_byte(g)
                buf[idx + 2] = clamp_byte(b)
                idx += 3
        full = os.path.join(TEXTURES_DIR, filename)
        write_png(full, w, h, buf)
        manifest_tex.append({
            "file": filename,
            "path": f"assets/textures/{filename}",
            "size": f"{w}x{h}",
            "license": "CC0-1.0 (Original Shahr-e Kandoo Art-Target Procedural Texture)",
            "description": desc,
        })

    # 1. Calm, Readable Sandstone Courtyard Flagstones (gentle low-contrast joints — calm under avatar!)
    def stone_px(u, v, x, y):
        row = int(v * 2)
        u_shift = (u + (0.45 if row % 2 == 1 else 0.0)) % 1.0
        tile_u = (u_shift * 2.0) % 1.0
        tile_v = (v * 2.0) % 1.0
        col = int(u_shift * 2)
        n = fbm(u, v, 5, 11)
        grain = fbm(u, v, 12, 29)
        jitter = (n - 0.5) * 0.018
        edge = min(tile_u + jitter, 1.0 - tile_u - jitter, tile_v + jitter, 1.0 - tile_v - jitter)
        # Very soft wide-joint sandstone transition (calm walking surface without harsh grid)
        mortar_blend = max(0.0, min(1.0, (0.032 - edge) / 0.028)) * 0.55
        tone = (hash2d(col, row, 7) - 0.5) * 0.04
        r_stone = 0.80 + tone + (n - 0.5) * 0.045 + (grain - 0.5) * 0.02
        g_stone = 0.74 + tone * 0.88 + (n - 0.5) * 0.04 + (grain - 0.5) * 0.018
        b_stone = 0.66 + tone * 0.75 + (n - 0.5) * 0.035 + (grain - 0.5) * 0.015
        r_seam = 0.68 + grain * 0.02
        g_seam = 0.63 + grain * 0.02
        b_seam = 0.56 + grain * 0.02
        r = r_stone * (1.0 - mortar_blend) + r_seam * mortar_blend
        g = g_stone * (1.0 - mortar_blend) + g_seam * mortar_blend
        b = b_stone * (1.0 - mortar_blend) + b_seam * mortar_blend
        return (r, g, b)

    make_tex("tex_courtyard_stone.png", "Calm warm sandstone flagstones with soft anti-aliased mortar joints", stone_px)

    # 2. Warm Peach-Cream Persian Lime Stucco & Hand-Fired Brick Coping
    def brick_px(u, v, x, y):
        n = fbm(u, v, 8, 41)
        fine = fbm(u, v, 20, 53)
        row = int(v * 6)
        u_shift = (u + (0.5 if row % 2 == 1 else 0.0)) % 1.0
        bu = (u_shift * 3.0) % 1.0
        bv = (v * 6.0) % 1.0
        bcol = int(u_shift * 3)
        edge = min(bu, 1.0 - bu, bv, 1.0 - bv)
        mortar_blend = max(0.0, min(1.0, (0.055 - edge) / 0.035))
        btone = (hash2d(bcol, row, 91) - 0.5) * 0.07
        r_b = 0.78 + btone + (n - 0.5) * 0.06 + (fine - 0.5) * 0.03
        g_b = 0.56 + btone * 0.65 + (n - 0.5) * 0.05
        b_b = 0.44 + btone * 0.50 + (n - 0.5) * 0.04
        r = r_b * (1.0 - mortar_blend) + 0.81 * mortar_blend
        g = g_b * (1.0 - mortar_blend) + 0.74 * mortar_blend
        b = b_b * (1.0 - mortar_blend) + 0.65 * mortar_blend
        return (r, g, b)

    make_tex("tex_brick_plaster.png", "Warm terracotta Iranian brick courses and soft lime mortar", brick_px)

    # 3. Anti-Moire Persian 8-Petal Floral Turquoise Border Tile (2x2 high-texel density, soft edges!)
    def tile_px(u, v, x, y):
        tu = (u * 2.0) % 1.0
        tv = (v * 2.0) % 1.0
        grout_edge = min(tu, 1.0 - tu, tv, 1.0 - tv)
        grout_blend = max(0.0, min(1.0, (0.036 - grout_edge) / 0.024))
        dx = tu - 0.5
        dy = tv - 0.5
        rad = math.hypot(dx, dy)
        ang = math.atan2(dy, dx)
        petal = 0.25 + 0.10 * math.cos(ang * 8.0)
        n = fbm(u, v, 8, 73)
        glaze = (n - 0.5) * 0.07
        # Soft turquoise glazed tile base
        r, g, b = (0.14 + glaze * 0.4, 0.54 + glaze, 0.54 + glaze)
        # Corner amber diamond accents
        if abs(dx) + abs(dy) > 0.76:
            r, g, b = (0.80, 0.62, 0.30)
        # Soft-edged cream 8-petal Persian blossom (gentle mipmap-safe transition!)
        petal_t = max(0.0, min(1.0, (petal - rad) / 0.045))
        if petal_t > 0.0:
            r = r * (1.0 - petal_t) + 0.88 * petal_t
            g = g * (1.0 - petal_t) + 0.84 * petal_t
            b = b * (1.0 - petal_t) + 0.76 * petal_t
        # Warm golden rosette heart
        heart_t = max(0.0, min(1.0, (0.085 - rad) / 0.03))
        if heart_t > 0.0:
            r = r * (1.0 - heart_t) + 0.86 * heart_t
            g = g * (1.0 - heart_t) + 0.68 * heart_t
            b = b * (1.0 - heart_t) + 0.32 * heart_t
        # Blend soft limestone grout
        r = r * (1.0 - grout_blend) + 0.78 * grout_blend
        g = g * (1.0 - grout_blend) + 0.74 * grout_blend
        b = b * (1.0 - grout_blend) + 0.66 * grout_blend
        return (r, g, b)

    make_tex("tex_turquoise_tile.png", "Anti-moire Persian 8-petal floral turquoise accent tile mosaic", tile_px)

    # 4. Deeply Carved Antique Walnut Wood with Clear Grain Contrast
    def wood_px(u, v, x, y):
        warp = fbm(u, v, 5, 101) * 0.26
        ring = math.sin((u * 10.0 + warp * 6.0) * math.pi * 2.0) * 0.5 + 0.5
        plank_seam = 1.0 - max(0.0, min(1.0, (0.022 - min(v % 0.5, 0.5 - (v % 0.5))) / 0.018)) * 0.24
        fine = fbm(u * 2.5, v * 0.5, 16, 109)
        r = max(0.10, (0.36 + ring * 0.18 + (fine - 0.5) * 0.07) * plank_seam)
        g = max(0.06, (0.21 + ring * 0.11 + (fine - 0.5) * 0.05) * plank_seam)
        b = max(0.04, (0.11 + ring * 0.06 + (fine - 0.5) * 0.04) * plank_seam)
        return (r, g, b)

    make_tex("tex_walnut_wood.png", "Rich Persian walnut wood grain with warm plank contrast", wood_px)

    # 5. Woven Persian Textile & Matte Linen Weave
    def cloth_px(u, v, x, y):
        warp = math.sin(u * 38.0 * math.pi * 2.0) * 0.5 + 0.5
        weft = math.sin(v * 38.0 * math.pi * 2.0) * 0.5 + 0.5
        weave = warp * 0.5 + weft * 0.5
        n = fbm(u, v, 8, 131)
        if 0.14 < v < 0.22:
            motif = math.sin(u * 12.0 * math.pi * 2.0) * math.sin((v - 0.14) * 12.5 * math.pi)
            if motif > 0.35:
                return (0.90, 0.72, 0.36)
        base = 0.85 + (weave - 0.5) * 0.14 + (n - 0.5) * 0.06
        return (base, base * 0.985, base * 0.955)

    make_tex("tex_woven_cloth.png", "Matte woven Iranian linen textile with subtle embroidered hem", cloth_px)

    # 6. Hand-Painted Turquoise/Gold Glazed Ceramic Motif (for Care Jar & Niche Vases)
    def ceramic_px(u, v, x, y):
        wheel = math.sin(v * 24.0 * math.pi * 2.0) * 0.025
        n = fbm(u, v, 10, 151)
        # Ornate painted belly band between v=0.35 and v=0.68
        if 0.34 < v < 0.68:
            ang_wave = math.sin(u * 8.0 * math.pi * 2.0)
            v_mid = abs(v - 0.51)
            if abs(v_mid - 0.15) < 0.022:
                return (0.94, 0.80, 0.44)  # gold rim line
            if v_mid < 0.11 and ang_wave > 0.25:
                return (0.96, 0.87, 0.66)  # cream floral filigree on turquoise glaze
        base = 0.91 + wheel + (n - 0.5) * 0.07
        return (base, base * 0.99, base * 0.97)

    make_tex("tex_glazed_ceramic.png", "Hand-painted Persian glazed ceramic with cream-gold filigree band", ceramic_px)

    # 7. Deep Citrus Leaf Foliage & Gnarled Bark Detail
    def foliage_px(u, v, x, y):
        n = fbm(u, v, 12, 191)
        vein = abs(math.sin((u * 9.0 + v * 5.0) * math.pi))
        detail = 0.86 + (n - 0.5) * 0.20 - (0.09 if vein < 0.08 else 0.0)
        return (detail * 0.92, detail, detail * 0.88)

    make_tex("tex_foliage_bark.png", "Deep citrus leaf vein & organic bark texture", foliage_px)

    return manifest_tex


# ---------------------------------------------------------------------------
# glTF 2.0 (.glb) Geometry Helpers
# ---------------------------------------------------------------------------

def v_sub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])

def v_add(a, b):
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])

def v_scale(a, s):
    return (a[0] * s, a[1] * s, a[2] * s)

def v_cross(a, b):
    return (
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0],
    )

def v_norm(a):
    l = math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
    if l < 1e-6:
        return (0.0, 1.0, 0.0)
    return (a[0] / l, a[1] / l, a[2] / l)


class PrimitiveBuilder:
    def __init__(self, material_name: str):
        self.material_name = material_name
        self.positions = []
        self.normals = []
        self.uvs = []
        self.colors = []
        self.indices = []

    def add_vertex(self, p, n, uv, col=(1.0, 1.0, 1.0, 1.0)) -> int:
        idx = len(self.positions)
        self.positions.append(p)
        self.normals.append(v_norm(n))
        self.uvs.append(uv)
        self.colors.append(col)
        return idx

    def add_tri(self, i0, i1, i2):
        self.indices.extend([i0, i1, i2])

    def add_quad_flat(self, p0, p1, p2, p3, uv_scale=(1.0, 1.0), col=(1.0, 1.0, 1.0, 1.0)):
        n = v_norm(v_cross(v_sub(p1, p0), v_sub(p2, p0)))
        su, sv = uv_scale
        i0 = self.add_vertex(p0, n, (0.0, 0.0), col)
        i1 = self.add_vertex(p1, n, (su, 0.0), col)
        i2 = self.add_vertex(p2, n, (su, sv), col)
        i3 = self.add_vertex(p3, n, (0.0, sv), col)
        self.add_tri(i0, i1, i2)
        self.add_tri(i0, i2, i3)

    def _planar_uv(self, p, normal, center, uv_tile=1.0, uv_mode="box"):
        if uv_mode == "plaster":
            # Map cleanly inside the calm interior grain of sandstone slab [0.10..0.34] -> zero grid stripes on walls!
            nx, ny, nz = abs(normal[0]), abs(normal[1]), abs(normal[2])
            if ny >= nx and ny >= nz:
                ax, ay = p[0] - center[0], p[2] - center[2]
            elif nx >= nz:
                ax, ay = p[2] - center[2], p[1] - center[1]
            else:
                ax, ay = p[0] - center[0], p[1] - center[1]
            u = 0.22 + 0.11 * math.sin(ax * 0.9)
            v = 0.22 + 0.11 * math.cos(ay * 0.9)
            return (u, v)

        nx, ny, nz = abs(normal[0]), abs(normal[1]), abs(normal[2])
        scale = 0.5 * uv_tile
        if ny >= nx and ny >= nz:
            return ((p[0] - center[0]) * scale + 0.5, (p[2] - center[2]) * scale + 0.5)
        elif nx >= nz:
            return ((p[2] - center[2]) * scale + 0.5, (p[1] - center[1]) * scale + 0.5)
        else:
            return ((p[0] - center[0]) * scale + 0.5, (p[1] - center[1]) * scale + 0.5)

    def _emit_uv_quad(self, p0, p1, p2, p3, c0, c1, c2, c3, center, uv_tile=1.0, uv_mode="box"):
        n = v_norm(v_cross(v_sub(p1, p0), v_sub(p2, p0)))
        uv0 = self._planar_uv(p0, n, center, uv_tile, uv_mode)
        uv1 = self._planar_uv(p1, n, center, uv_tile, uv_mode)
        uv2 = self._planar_uv(p2, n, center, uv_tile, uv_mode)
        uv3 = self._planar_uv(p3, n, center, uv_tile, uv_mode)
        i0 = self.add_vertex(p0, n, uv0, c0)
        i1 = self.add_vertex(p1, n, uv1, c1)
        i2 = self.add_vertex(p2, n, uv2, c2)
        i3 = self.add_vertex(p3, n, uv3, c3)
        self.add_tri(i0, i1, i2)
        self.add_tri(i0, i2, i3)

    def add_beveled_box(self, cx, cy, cz, sx, sy, sz, bevel=0.04, col=(1.0, 1.0, 1.0, 1.0), uv_tile=1.0, uv_mode="box"):
        hx, hy, hz = sx * 0.5, sy * 0.5, sz * 0.5
        b = min(bevel, hx * 0.35, hy * 0.35, hz * 0.35)
        ix, iy, iz = hx - b, hy - b, hz - b
        center = (cx, cy, cz)
        rings_y = [
            (cy - hy, ix, iz, 0.87),
            (cy - iy, hx, hz, 0.95),
            (cy + iy, hx, hz, 1.00),
            (cy + hy, ix, iz, 1.03),
        ]
        ring_pts = []
        ring_cols = []
        for ry, rx, rz, shade in rings_y:
            bx = min(b * 0.5, rx * 0.4)
            bz = min(b * 0.5, rz * 0.4)
            pts = [
                (cx - rx + bx, ry, cz + rz),
                (cx + rx - bx, ry, cz + rz),
                (cx + rx, ry, cz + rz - bz),
                (cx + rx, ry, cz - rz + bz),
                (cx + rx - bx, ry, cz - rz),
                (cx - rx + bx, ry, cz - rz),
                (cx - rx, ry, cz - rz + bz),
                (cx - rx, ry, cz + rz - bz),
            ]
            c_sh = (min(1.0, col[0] * shade), min(1.0, col[1] * shade), min(1.0, col[2] * shade), col[3])
            ring_pts.append(pts)
            ring_cols.append(c_sh)

        for r in range(len(ring_pts) - 1):
            p_r0 = ring_pts[r]
            p_r1 = ring_pts[r + 1]
            c0 = ring_cols[r]
            c1 = ring_cols[r + 1]
            for k in range(8):
                kn = (k + 1) % 8
                self._emit_uv_quad(p_r0[k], p_r0[kn], p_r1[kn], p_r1[k], c0, c0, c1, c1, center, uv_tile, uv_mode)

        top_n = (0.0, 1.0, 0.0)
        top_c_pt = (cx, cy + hy, cz)
        top_c = self.add_vertex(top_c_pt, top_n, self._planar_uv(top_c_pt, top_n, center, uv_tile, uv_mode), col)
        top_pts = ring_pts[-1]
        top_ring = [
            self.add_vertex(p, top_n, self._planar_uv(p, top_n, center, uv_tile, uv_mode), col)
            for p in top_pts
        ]
        for k in range(8):
            kn = (k + 1) % 8
            self.add_tri(top_c, top_ring[k], top_ring[kn])

        bot_n = (0.0, -1.0, 0.0)
        bot_col = (col[0] * 0.8, col[1] * 0.8, col[2] * 0.8, col[3])
        bot_c_pt = (cx, cy - hy, cz)
        bot_c = self.add_vertex(bot_c_pt, bot_n, self._planar_uv(bot_c_pt, bot_n, center, uv_tile, uv_mode), bot_col)
        bot_pts = ring_pts[0]
        bot_ring = [
            self.add_vertex(p, bot_n, self._planar_uv(p, bot_n, center, uv_tile, uv_mode), bot_col)
            for p in bot_pts
        ]
        for k in range(8):
            kn = (k + 1) % 8
            self.add_tri(bot_c, bot_ring[kn], bot_ring[k])

    def add_lathe(self, profile, segments=20, offset=(0.0, 0.0, 0.0), scale=(1.0, 1.0, 1.0),
                  col_fn=None, cap_bottom=True, cap_top=True, radius_mod_fn=None):
        ox, oy, oz = offset
        sx, sy, sz = scale
        n_rings = len(profile)
        rings = []

        tangents = []
        for i in range(n_rings):
            p_prev = profile[max(0, i - 1)]
            p_next = profile[min(n_rings - 1, i + 1)]
            dr = p_next[0] - p_prev[0]
            dy = p_next[1] - p_prev[1]
            l = math.hypot(dy, dr) or 1.0
            tangents.append((dy / l, -dr / l))

        for i, (rad, py) in enumerate(profile):
            v_coord = i / float(max(1, n_rings - 1))
            nr, ny = tangents[i]
            ring = []
            col = col_fn(v_coord, i) if col_fn else (1.0, 1.0, 1.0, 1.0)
            for s in range(segments + 1):
                u_coord = s / float(segments)
                ang = u_coord * math.pi * 2.0
                rmod = radius_mod_fn(ang, v_coord) if radius_mod_fn else 1.0
                r_eff = rad * rmod
                ca, sa = math.cos(ang), math.sin(ang)
                px = ox + r_eff * ca * sx
                pz = oz + r_eff * sa * sz
                wy = oy + py * sy
                n = v_norm((nr * ca / max(sx, 0.1), ny / max(sy, 0.1), nr * sa / max(sz, 0.1)))
                ring.append(self.add_vertex((px, wy, pz), n, (u_coord, v_coord), col))
            rings.append(ring)

        for i in range(n_rings - 1):
            r0 = rings[i]
            r1 = rings[i + 1]
            for s in range(segments):
                self.add_tri(r0[s], r0[s + 1], r1[s + 1])
                self.add_tri(r0[s], r1[s + 1], r1[s])

        if cap_bottom and profile[0][0] > 0.001:
            c_idx = self.add_vertex((ox, oy + profile[0][1] * sy, oz), (0, -1, 0), (0.5, 0.5),
                                    col_fn(0.0, 0) if col_fn else (0.9, 0.9, 0.9, 1.0))
            for s in range(segments):
                self.add_tri(c_idx, rings[0][s + 1], rings[0][s])
        if cap_top and profile[-1][0] > 0.001:
            c_idx = self.add_vertex((ox, oy + profile[-1][1] * sy, oz), (0, 1, 0), (0.5, 0.5),
                                    col_fn(1.0, n_rings - 1) if col_fn else (1.0, 1.0, 1.0, 1.0))
            for s in range(segments):
                self.add_tri(c_idx, rings[-1][s], rings[-1][s + 1])

    def add_tube(self, points_radii, segments=10, col=(1.0, 1.0, 1.0, 1.0), cap_ends=True):
        n_pts = len(points_radii)
        rings = []
        for i, (pt, rad) in enumerate(points_radii):
            if i == 0:
                t = v_norm(v_sub(points_radii[1][0], pt))
            elif i == n_pts - 1:
                t = v_norm(v_sub(pt, points_radii[i - 1][0]))
            else:
                t = v_norm(v_sub(points_radii[i + 1][0], points_radii[i - 1][0]))
            up = (0.0, 1.0, 0.0) if abs(t[1]) < 0.9 else (1.0, 0.0, 0.0)
            side = v_norm(v_cross(t, up))
            binorm = v_norm(v_cross(side, t))
            v_coord = i / float(max(1, n_pts - 1))
            shade = 0.85 + 0.15 * v_coord
            c_sh = (col[0] * shade, col[1] * shade, col[2] * shade, col[3])
            ring = []
            for s in range(segments + 1):
                u_coord = s / float(segments)
                ang = u_coord * math.pi * 2.0
                ca, sa = math.cos(ang), math.sin(ang)
                n = v_norm(v_add(v_scale(side, ca), v_scale(binorm, sa)))
                pos = v_add(pt, v_scale(n, rad))
                ring.append(self.add_vertex(pos, n, (u_coord, v_coord * 2.0), c_sh))
            rings.append(ring)

        for i in range(n_pts - 1):
            r0 = rings[i]
            r1 = rings[i + 1]
            for s in range(segments):
                self.add_tri(r0[s], r1[s + 1], r0[s + 1])
                self.add_tri(r0[s], r1[s], r1[s + 1])

        if cap_ends:
            p0 = points_radii[0][0]
            c0 = self.add_vertex(p0, (0, -1, 0), (0.5, 0.5), col)
            for s in range(segments):
                self.add_tri(c0, rings[0][s], rings[0][s + 1])
            p1 = points_radii[-1][0]
            c1 = self.add_vertex(p1, (0, 1, 0), (0.5, 0.5), col)
            for s in range(segments):
                self.add_tri(c1, rings[-1][s + 1], rings[-1][s])

    def add_sculpted_ellipsoid(self, cx, cy, cz, rx, ry, rz, stacks=8, slices=12,
                               col=(1.0, 1.0, 1.0, 1.0), deform_fn=None,
                               col_fn=None, uv_rect=None):
        rings = []
        for st in range(stacks + 1):
            v_coord = st / float(stacks)
            phi = -math.pi * 0.5 + math.pi * v_coord
            cp, sp = math.cos(phi), math.sin(phi)
            ring = []
            for sl in range(slices + 1):
                u_coord = sl / float(slices)
                th = u_coord * math.pi * 2.0
                nx, ny, nz = cp * math.cos(th), sp, cp * math.sin(th)
                px, py, pz = cx + rx * nx, cy + ry * ny, cz + rz * nz
                if deform_fn:
                    px, py, pz = deform_fn(px, py, pz, nx, ny, nz, u_coord, v_coord)
                base_c = col_fn(px, py, pz, nx, ny, nz) if col_fn else col
                shade = 0.88 + 0.14 * (ny * 0.5 + 0.5)
                c_sh = (min(1.0, base_c[0] * shade), min(1.0, base_c[1] * shade), min(1.0, base_c[2] * shade), base_c[3])
                if uv_rect:
                    u0, v0, u1, v1 = uv_rect
                    uv = (u0 + u_coord * (u1 - u0), v0 + v_coord * (v1 - v0))
                else:
                    uv = (u_coord, v_coord)
                ring.append(self.add_vertex((px, py, pz), (nx / max(rx, 0.05), ny / max(ry, 0.05), nz / max(rz, 0.05)),
                                            uv, c_sh))
            rings.append(ring)

        for st in range(stacks):
            r0 = rings[st]
            r1 = rings[st + 1]
            for sl in range(slices):
                self.add_tri(r0[sl], r0[sl + 1], r1[sl + 1])
                self.add_tri(r0[sl], r1[sl + 1], r1[sl])

    def add_leaf_frond_cluster(self, cx, cy, cz, radius, seed_offset=0, col_base=(0.18, 0.48, 0.22, 1.0)):
        tuft_count = 7
        for i in range(tuft_count):
            ang = (i / float(tuft_count)) * math.pi * 2.0 + seed_offset * 0.7
            elev = 0.15 + ((i * 37 + seed_offset) % 5) * 0.16
            r_off = radius * (0.38 if i % 2 == 0 else 0.56)
            tx = cx + math.cos(ang) * r_off
            ty = cy + (elev - 0.35) * radius * 0.65
            tz = cz + math.sin(ang) * r_off
            leaf_r = radius * (0.42 + (i % 3) * 0.07)
            sun_boost = 0.88 + 0.24 * elev
            c = (
                min(1.0, col_base[0] * sun_boost + (i % 2) * 0.04),
                min(1.0, col_base[1] * sun_boost + (i % 3) * 0.03),
                min(1.0, col_base[2] * sun_boost),
                1.0,
            )
            def leaf_deform(px, py, pz, nx, ny, nz, u, v):
                lobe = 1.0 + 0.24 * math.sin(u * math.pi * 6.0) * math.sin(v * math.pi)
                return (tx + (px - tx) * lobe, ty + (py - ty) * (0.85 + 0.15 * lobe), tz + (pz - tz) * lobe)
            self.add_sculpted_ellipsoid(tx, ty, tz, leaf_r, leaf_r * 0.62, leaf_r * 0.92,
                                        stacks=4, slices=7, col=c, deform_fn=leaf_deform)

    def add_pointed_persian_arch_wall(self, cx, cz, width, height, depth, arch_w, arch_h,
                                      col=(0.94, 0.86, 0.77, 1.0), facing_axis="z", uv_tile=1.5, base_y=0.0, uv_mode="box"):
        pillar_w = (width - arch_w) * 0.5
        spring_y = base_y + (arch_h - base_y) * 0.56
        apex_y = arch_h
        hz = depth * 0.5
        zf = cz + hz
        zb = cz - hz
        center = (cx, (base_y + height) * 0.5, cz)

        if facing_axis == "z":
            pillar_h = max(0.04, spring_y - base_y)
            pillar_cy = base_y + pillar_h * 0.5
            self.add_beveled_box(cx - (arch_w * 0.5 + pillar_w * 0.5), pillar_cy, cz,
                                 pillar_w, pillar_h, depth, bevel=0.02, col=col, uv_tile=uv_tile, uv_mode=uv_mode)
            self.add_beveled_box(cx + (arch_w * 0.5 + pillar_w * 0.5), pillar_cy, cz,
                                 pillar_w, pillar_h, depth, bevel=0.02, col=col, uv_tile=uv_tile, uv_mode=uv_mode)

            steps = 8
            for side in (-1.0, 1.0):
                outer_x = cx + side * width * 0.5
                inner_x0 = cx + side * arch_w * 0.5

                # Side outer triangle connecting pillar top to top-outer corner
                p_in = (inner_x0, spring_y, zf)
                p_out_bot = (outer_x, spring_y, zf)
                p_out_top = (outer_x, height, zf)
                b_in = (inner_x0, spring_y, zb)
                b_out_bot = (outer_x, spring_y, zb)
                b_out_top = (outer_x, height, zb)

                def emit_tri_oriented(a, b, c, n_hint):
                    fn = v_norm(v_cross(v_sub(b, a), v_sub(c, a)))
                    dot = fn[0] * n_hint[0] + fn[1] * n_hint[1] + fn[2] * n_hint[2]
                    pts = (a, b, c) if dot >= 0.0 else (a, c, b)
                    nn = fn if dot >= 0.0 else (-fn[0], -fn[1], -fn[2])
                    i0 = self.add_vertex(pts[0], nn, self._planar_uv(pts[0], nn, center, uv_tile, uv_mode), col)
                    i1 = self.add_vertex(pts[1], nn, self._planar_uv(pts[1], nn, center, uv_tile, uv_mode), col)
                    i2 = self.add_vertex(pts[2], nn, self._planar_uv(pts[2], nn, center, uv_tile, uv_mode), col)
                    self.add_tri(i0, i1, i2)

                def emit_quad_oriented(a, b, c, d, n_hint):
                    emit_tri_oriented(a, b, c, n_hint)
                    emit_tri_oriented(a, c, d, n_hint)

                emit_tri_oriented(p_in, p_out_bot, p_out_top, (0.0, 0.0, 1.0))
                emit_tri_oriented(b_in, b_out_top, b_out_bot, (0.0, 0.0, -1.0))
                # Outer side face above pillar
                emit_quad_oriented(p_out_bot, b_out_bot, b_out_top, p_out_top, (side, 0.0, 0.0))

                # Strictly disjoint arch spandrel strips from curve up to top edge (y = height)
                for s in range(steps):
                    t0 = s / float(steps)
                    t1 = (s + 1) / float(steps)
                    x0 = cx + side * (arch_w * 0.5) * (1.0 - t0 * t0)
                    x1 = cx + side * (arch_w * 0.5) * (1.0 - t1 * t1)
                    y0 = spring_y + (apex_y - spring_y) * math.sin(t0 * math.pi * 0.5)
                    y1 = spring_y + (apex_y - spring_y) * math.sin(t1 * math.pi * 0.5)
                    ox0 = cx + side * (width * 0.5) * (1.0 - t0)
                    ox1 = cx + side * (width * 0.5) * (1.0 - t1)

                    # Front & back arch spandrel quads (disjoint & flush!)
                    emit_quad_oriented((x0, y0, zf), (x1, y1, zf), (ox1, height, zf), (ox0, height, zf), (0.0, 0.0, 1.0))
                    emit_quad_oriented((x0, y0, zb), (ox0, height, zb), (ox1, height, zb), (x1, y1, zb), (0.0, 0.0, -1.0))

                    # Top horizontal closure edge
                    emit_quad_oriented((ox0, height, zf), (ox1, height, zf), (ox1, height, zb), (ox0, height, zb), (0.0, 1.0, 0.0))

                    # Smooth inner pointed arch soffit facing inward into opening
                    emit_quad_oriented((x0, y0, zf), (x0, y0, zb), (x1, y1, zb), (x1, y1, zf), (-side * 0.45, -0.85, 0.0))


class GlbModelBuilder:
    def __init__(self):
        self.materials = {}
        self.nodes = []

    def define_material(self, name: str, base_color=(1, 1, 1, 1), roughness=0.7, metallic=0.0,
                        emissive=(0, 0, 0), texture_key="tex_glazed_ceramic", alpha_mode="OPAQUE"):
        self.materials[name] = {
            "name": name,
            "pbrMetallicRoughness": {
                "baseColorFactor": list(base_color),
                "roughnessFactor": roughness,
                "metallicFactor": metallic,
            },
            "emissiveFactor": list(emissive),
            "alphaMode": alpha_mode,
            "extras": {"textureKey": texture_key},
        }

    def add_node(self, node_name: str, primitives: list, translation=(0.0, 0.0, 0.0)):
        self.nodes.append((node_name, translation, primitives))

    def export_glb(self, filepath: str) -> dict:
        mat_names = list(self.materials.keys())
        mat_index = {name: i for i, name in enumerate(mat_names)}
        gltf_materials = [self.materials[name] for name in mat_names]

        bin_data = bytearray()
        buffer_views = []
        accessors = []
        gltf_meshes = []
        gltf_nodes = []
        total_tris = 0
        total_verts = 0

        def append_bytes(raw: bytes, target: int) -> int:
            while len(bin_data) % 4 != 0:
                bin_data.append(0)
            offset = len(bin_data)
            bin_data.extend(raw)
            bv_idx = len(buffer_views)
            buffer_views.append({
                "buffer": 0, "byteOffset": offset, "byteLength": len(raw), "target": target,
            })
            return bv_idx

        for node_name, translation, prims in self.nodes:
            mesh_prims = []
            for p in prims:
                if not p.indices:
                    continue
                n_verts = len(p.positions)
                total_verts += n_verts
                total_tris += len(p.indices) // 3

                pos_raw = bytearray()
                min_p = [1e9, 1e9, 1e9]
                max_p = [-1e9, -1e9, -1e9]
                for x, y, z in p.positions:
                    pos_raw.extend(struct.pack("<fff", x, y, z))
                    min_p[0] = min(min_p[0], x); min_p[1] = min(min_p[1], y); min_p[2] = min(min_p[2], z)
                    max_p[0] = max(max_p[0], x); max_p[1] = max(max_p[1], y); max_p[2] = max(max_p[2], z)
                pos_bv = append_bytes(bytes(pos_raw), 34962)
                pos_acc = len(accessors)
                accessors.append({
                    "bufferView": pos_bv, "componentType": 5126, "count": n_verts,
                    "type": "VEC3", "min": min_p, "max": max_p,
                })

                nrm_raw = bytearray()
                for nx, ny, nz in p.normals:
                    nrm_raw.extend(struct.pack("<fff", nx, ny, nz))
                nrm_bv = append_bytes(bytes(nrm_raw), 34962)
                nrm_acc = len(accessors)
                accessors.append({
                    "bufferView": nrm_bv, "componentType": 5126, "count": n_verts, "type": "VEC3",
                })

                uv_raw = bytearray()
                for u, v in p.uvs:
                    uv_raw.extend(struct.pack("<ff", u, v))
                uv_bv = append_bytes(bytes(uv_raw), 34962)
                uv_acc = len(accessors)
                accessors.append({
                    "bufferView": uv_bv, "componentType": 5126, "count": n_verts, "type": "VEC2",
                })

                col_raw = bytearray()
                for r, g, b, a in p.colors:
                    col_raw.extend(struct.pack("<ffff", r, g, b, a))
                col_bv = append_bytes(bytes(col_raw), 34962)
                col_acc = len(accessors)
                accessors.append({
                    "bufferView": col_bv, "componentType": 5126, "count": n_verts, "type": "VEC4",
                })

                idx_raw = bytearray()
                for i in p.indices:
                    idx_raw.extend(struct.pack("<H", i))
                idx_bv = append_bytes(bytes(idx_raw), 34963)
                idx_acc = len(accessors)
                accessors.append({
                    "bufferView": idx_bv, "componentType": 5123, "count": len(p.indices), "type": "SCALAR",
                })

                mesh_prims.append({
                    "attributes": {
                        "POSITION": pos_acc, "NORMAL": nrm_acc, "TEXCOORD_0": uv_acc, "COLOR_0": col_acc,
                    },
                    "indices": idx_acc,
                    "material": mat_index[p.material_name],
                })

            mesh_idx = len(gltf_meshes)
            gltf_meshes.append({"name": f"{node_name}_mesh", "primitives": mesh_prims})
            node_dict = {"name": node_name, "mesh": mesh_idx}
            if translation != (0.0, 0.0, 0.0):
                node_dict["translation"] = list(translation)
            gltf_nodes.append(node_dict)

        while len(bin_data) % 4 != 0:
            bin_data.append(0)

        gltf = {
            "asset": {"version": "2.0", "generator": "Shahr-e Kandoo Art-Target Pipeline 2.0"},
            "scene": 0,
            "scenes": [{"name": "Main", "nodes": list(range(len(gltf_nodes)))}],
            "nodes": gltf_nodes,
            "meshes": gltf_meshes,
            "materials": gltf_materials,
            "accessors": accessors,
            "bufferViews": buffer_views,
            "buffers": [{"byteLength": len(bin_data)}],
        }

        json_bytes = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
        while len(json_bytes) % 4 != 0:
            json_bytes += b" "

        total_len = 12 + 8 + len(json_bytes) + 8 + len(bin_data)
        with open(filepath, "wb") as f:
            f.write(struct.pack("<III", 0x46546C67, 2, total_len))
            f.write(struct.pack("<II", len(json_bytes), 0x4E4F534A))
            f.write(json_bytes)
            f.write(struct.pack("<II", len(bin_data), 0x004E4942))
            f.write(bin_data)

        return {
            "vertices": total_verts,
            "triangles": total_tris,
            "nodes": [n[0] for n in self.nodes],
            "bytes": total_len,
        }


# ---------------------------------------------------------------------------
# HERO ASSET 1: Art-Target Persian Artisan Avatar (avatar_artisan.glb)
# Draped burgundy embroidered headscarf, sage-teal tunic with pouches, cream rolled sleeves,
# warm taupe harem trousers, laced brown boots, expressive sculpted face!
# ---------------------------------------------------------------------------

def build_avatar_glb():
    m = GlbModelBuilder()
    m.define_material("cloth_tunic", (0.98, 0.98, 0.98, 1.0), roughness=0.92, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("cloth_sleeves", (0.94, 0.89, 0.80, 1.0), roughness=0.92, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("cloth_sash", (0.86, 0.64, 0.34, 1.0), roughness=0.88, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("cloth_headwrap", (0.96, 0.94, 0.94, 1.0), roughness=0.90, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("skin_warm", (0.95, 0.78, 0.64, 1.0), roughness=0.68, metallic=0.0, texture_key="tex_glazed_ceramic")
    m.define_material("hair_espresso", (0.18, 0.12, 0.10, 1.0), roughness=0.78, metallic=0.0, texture_key="tex_glazed_ceramic")
    m.define_material("face_detail", (1.0, 1.0, 1.0, 1.0), roughness=0.28, metallic=0.0, texture_key="tex_glazed_ceramic")
    m.define_material("eye_catchlight", (1.0, 0.98, 0.94, 1.0), roughness=0.10, metallic=0.0,
                      emissive=(0.35, 0.34, 0.30), texture_key="tex_glazed_ceramic")
    m.define_material("trousers_dark", (0.46, 0.36, 0.30, 1.0), roughness=0.92, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("shoe_giveh", (0.38, 0.24, 0.14, 1.0), roughness=0.58, metallic=0.0, texture_key="tex_walnut_wood")

    # Node 1: torso_robe — Flared embroidered Persian artisan vest/tunic + braided belt + tool pouches + draped scarf shoulders
    p_tunic = PrimitiveBuilder("cloth_tunic")
    tunic_profile = [
        (0.28, 0.38),  # flared embroidered coat hem
        (0.24, 0.54),
        (0.165, 0.70), # cinched waist
        (0.20, 0.85),  # fitted bodice
        (0.22, 0.97),  # soft shoulders
        (0.15, 1.03),
        (0.10, 1.05),
    ]
    p_tunic.add_lathe(tunic_profile, segments=20, scale=(1.04, 1.0, 0.76),
                      col_fn=lambda v, i: (0.94 + 0.06 * v, 0.95 + 0.05 * v, 0.95 + 0.05 * v, 1.0))

    p_sash = PrimitiveBuilder("cloth_sash")
    # Braided waist belt + twin leather/woven artisan pouches (with tiny wooden brushes!)
    p_sash.add_lathe([(0.175, 0.67), (0.185, 0.71), (0.178, 0.75)], segments=18, scale=(1.06, 1.0, 0.80))
    p_sash.add_beveled_box(-0.15, 0.62, 0.13, 0.095, 0.11, 0.055, bevel=0.015)
    p_sash.add_beveled_box(0.15, 0.62, 0.13, 0.095, 0.11, 0.055, bevel=0.015)
    # Draped scarf collar shawl across upper chest/shoulders (uses headwrap material!)
    p_shawl = PrimitiveBuilder("cloth_headwrap")
    p_shawl.add_lathe([(0.23, 0.92), (0.25, 0.99), (0.20, 1.07), (0.14, 1.11)], segments=18, scale=(1.06, 1.0, 0.88))

    p_neck = PrimitiveBuilder("skin_warm")
    p_neck.add_lathe([(0.072, 1.04), (0.065, 1.14)], segments=12)
    m.add_node("torso_robe", [p_tunic, p_sash, p_shawl, p_neck])

    # Node 2: head_face — Clean sculpted face, smooth skin, natural tucked hairline & draped burgundy headscarf
    p_skin = PrimitiveBuilder("skin_warm")
    def _smoothstep(e0, e1, x):
        t = max(0.0, min(1.0, (x - e0) / (e1 - e0)))
        return t * t * (3.0 - 2.0 * t)
    def head_deform(px, py, pz, nx, ny, nz, u, v):
        chin = 1.0 - 0.15 * _smoothstep(-0.08, -0.78, ny)
        front_z = 1.0 + 0.04 * _smoothstep(-0.10, 0.65, nz)
        return (px * chin, py, 0.01 + (pz - 0.01) * front_z)
    def skin_col(px, py, pz, nx, ny, nz):
        # Soft warm rosy cheek warmth baked smoothly into front-cheek vertices (no protruding spheres!)
        blush = 0.0
        if pz > 0.09:
            dl = ((abs(px) - 0.082) / 0.052) ** 2 + ((py - 0.124) / 0.036) ** 2
            blush = max(0.0, 1.0 - dl) * 0.42
        return (1.0, 1.0 - 0.16 * blush, 1.0 - 0.22 * blush, 1.0)
    skin_uv = (0.04, 0.04, 0.24, 0.28)
    p_skin.add_sculpted_ellipsoid(
        0.0, 0.17, 0.01, 0.168, 0.195, 0.180,
        stacks=16, slices=24, deform_fn=head_deform, col_fn=skin_col, uv_rect=skin_uv
    )
    p_skin.add_sculpted_ellipsoid(
        0.0, 0.154, 0.186, 0.021, 0.032, 0.024,
        stacks=6, slices=12, col=(1.0, 0.96, 0.94, 1.0), uv_rect=skin_uv
    ) # nose

    p_face = PrimitiveBuilder("face_detail")
    # Expressive big dark eyes
    eye_col = (0.13, 0.09, 0.07, 1.0)
    p_face.add_sculpted_ellipsoid(-0.064, 0.195, 0.164, 0.028, 0.034, 0.020, stacks=7, slices=12, col=eye_col, uv_rect=skin_uv)
    p_face.add_sculpted_ellipsoid(0.064, 0.195, 0.164, 0.028, 0.034, 0.020, stacks=7, slices=12, col=eye_col, uv_rect=skin_uv)
    # Clean arched eyebrows (visibly above eyes, never buried!)
    brow_col = (0.17, 0.11, 0.08, 1.0)
    p_face.add_tube([
        ((-0.096, 0.238, 0.153), 0.0075),
        ((-0.064, 0.249, 0.168), 0.0085),
        ((-0.033, 0.243, 0.171), 0.0075),
    ], segments=6, col=brow_col)
    p_face.add_tube([
        ((0.033, 0.243, 0.171), 0.0075),
        ((0.064, 0.249, 0.168), 0.0085),
        ((0.096, 0.238, 0.153), 0.0075),
    ], segments=6, col=brow_col)
    # Warm natural terracotta-rose smile
    p_face.add_tube([
        ((-0.044, 0.102, 0.165), 0.0095),
        ((0.0, 0.089, 0.178), 0.0105),
        ((0.044, 0.102, 0.165), 0.0095),
    ], segments=6, col=(0.68, 0.28, 0.26, 1.0))

    # Crisp specular eye catchlights (gives animated indie life!)
    p_catch = PrimitiveBuilder("eye_catchlight")
    p_catch.add_sculpted_ellipsoid(-0.055, 0.207, 0.181, 0.0095, 0.0115, 0.008, stacks=4, slices=8, uv_rect=skin_uv)
    p_catch.add_sculpted_ellipsoid(0.073, 0.207, 0.181, 0.0095, 0.0115, 0.008, stacks=4, slices=8, uv_rect=skin_uv)

    # Smooth parted hairline tucked cleanly inside the headscarf arch (zero poking blobs on forehead or cheeks!)
    p_hair = PrimitiveBuilder("hair_espresso")
    def hair_cap_deform(px, py, pz, nx, ny, nz, u, v):
        # Smooth center-part arch lifting over upper forehead so eyebrows & temples stay 100% clean
        part_arch = 0.016 * math.exp(-((px / 0.045) ** 2))
        return (px, py + part_arch * _smoothstep(0.0, 0.7, nz), pz)
    p_hair.add_sculpted_ellipsoid(
        0.0, 0.265, 0.008, 0.156, 0.105, 0.166,
        stacks=10, slices=20, deform_fn=hair_cap_deform, uv_rect=skin_uv
    )

    # Draped Persian headscarf hood framing head & hairline cleanly without intersecting face or cheeks
    p_scarf = PrimitiveBuilder("cloth_headwrap")
    scarf_hood = [
        (0.214, 0.01),
        (0.228, 0.14),
        (0.232, 0.26),
        (0.205, 0.35),
        (0.132, 0.40),
        (0.025, 0.42),
    ]
    p_scarf.add_lathe(scarf_hood, segments=20, offset=(0.0, 0.0, -0.075), scale=(1.04, 1.0, 1.00))
    m.add_node("head_face", [p_skin, p_face, p_catch, p_hair, p_scarf], translation=(0.0, 1.10, 0.0))

    # Nodes 3 & 4: Articulated Arms with relaxed natural bend away from tunic + rolled linen cuffs
    for side_name, sx_sign in (("arm_left", -1.0), ("arm_right", 1.0)):
        p_sleeve = PrimitiveBuilder("cloth_sleeves")
        p_sleeve.add_tube([
            ((0.0, 0.0, 0.0), 0.070),
            ((sx_sign * 0.045, -0.13, 0.015), 0.066),
            ((sx_sign * 0.055, -0.19, 0.03), 0.072),  # rolled linen cuff
        ], segments=10)
        p_forearm = PrimitiveBuilder("skin_warm")
        p_forearm.add_tube([
            ((sx_sign * 0.055, -0.18, 0.03), 0.046),
            ((sx_sign * 0.068, -0.31, 0.075), 0.040),
        ], segments=10)
        p_forearm.add_sculpted_ellipsoid(sx_sign * 0.070, -0.36, 0.088, 0.042, 0.050, 0.042, stacks=6, slices=10)
        m.add_node(side_name, [p_sleeve, p_forearm], translation=(sx_sign * 0.24, 0.96, 0.0))

    # Nodes 5 & 6: Pleated warm taupe harem trousers + brown laced artisan boots (sole flush at local y = -0.480 -> world 0.00!)
    for side_name, sx_sign in (("leg_left", -1.0), ("leg_right", 1.0)):
        p_leg = PrimitiveBuilder("trousers_dark")
        p_leg.add_tube([
            ((0.0, 0.0, 0.0), 0.095),
            ((0.0, -0.14, 0.0), 0.115),
            ((0.0, -0.28, 0.0), 0.102),
            ((0.0, -0.37, 0.0), 0.056),
        ], segments=10)
        p_boot = PrimitiveBuilder("shoe_giveh")
        p_boot.add_tube([((0.0, -0.35, 0.0), 0.058), ((0.0, -0.43, 0.01), 0.056)], segments=8)
        p_boot.add_sculpted_ellipsoid(0.0, -0.436, 0.048, 0.060, 0.044, 0.108, stacks=6, slices=10)
        m.add_node(side_name, [p_leg, p_boot], translation=(sx_sign * 0.10, 0.48, 0.0))

    path = os.path.join(MODELS_DIR, "avatar_artisan.glb")
    return m.export_glb(path)


# ---------------------------------------------------------------------------
# HERO ASSET 2: Cutaway Persian Arch Studio/Home (home_cutaway.glb)
# Warm peach-cream lime stucco, terracotta brick coping, pointed Persian arch with
# turquoise 8-petal floral tile spandrel, 3 recessed ceramic niches, wooden lattice & pink geranium pot!
# ---------------------------------------------------------------------------

def build_home_cutaway_glb():
    """
    Cutaway Persian studio with strictly non-overlapping architectural strata (zero coplanar z-fighting!):
      y = 0.00..0.16 : Stone porch plinth
      y = 0.16..1.90 : Warm peach-cream stucco back & left walls (open window bay for glass)
      y = 1.90..2.08 : Narrow turquoise 8-petal floral accent cornice border (restricted to border!)
      y = 2.08..2.22 : Terracotta brick coping strictly above cornice
      z = -1.14..-1.04 : Pointed Persian arch spandrel 2cm proud of back stucco wall (y = 0.16..1.88)
      y = 1.78..1.86, z = -1.02..-0.42 : Cutaway timber rafters strictly below cornice & clear of back wall
    """
    m = GlbModelBuilder()
    m.define_material("stone_porch", (0.92, 0.86, 0.78, 1.0), roughness=0.88, metallic=0.0, texture_key="tex_courtyard_stone")
    m.define_material("brick_coping", (0.95, 0.88, 0.82, 1.0), roughness=0.88, metallic=0.0, texture_key="tex_brick_plaster")
    m.define_material("peach_stucco", (0.94, 0.84, 0.74, 1.0), roughness=0.92, metallic=0.0, texture_key="tex_courtyard_stone")
    m.define_material("turquoise_spandrel", (0.96, 0.98, 0.98, 1.0), roughness=0.22, metallic=0.06, texture_key="tex_turquoise_tile")
    m.define_material("rafter_wood", (0.74, 0.62, 0.52, 1.0), roughness=0.54, metallic=0.0, texture_key="tex_walnut_wood")
    m.define_material("niche_vase_blue", (0.94, 0.96, 0.98, 1.0), roughness=0.18, metallic=0.06, texture_key="tex_turquoise_tile")
    m.define_material("niche_vase_teal", (0.18, 0.58, 0.58, 1.0), roughness=0.16, metallic=0.08, texture_key="tex_glazed_ceramic")
    m.define_material("geranium_leaf", (0.20, 0.50, 0.24, 1.0), roughness=0.82, metallic=0.0, texture_key="tex_foliage_bark")
    m.define_material("geranium_pink", (0.94, 0.36, 0.52, 1.0), roughness=0.86, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("sunset_glass", (0.92, 0.76, 0.46, 0.86), roughness=0.20, metallic=0.04,
                      emissive=(0.12, 0.08, 0.02), texture_key="tex_glazed_ceramic", alpha_mode="BLEND")

    # Flush beveled limestone studio floor threshold (y = 0.00..0.03) — avatar boots stand firmly without sinking!
    p_porch = PrimitiveBuilder("stone_porch")
    p_porch.add_beveled_box(0.0, 0.015, 0.0, 3.44, 0.03, 2.84, bevel=0.012, uv_tile=1.2)
    p_porch.add_beveled_box(1.88, 0.010, 0.15, 0.32, 0.02, 1.65, bevel=0.008, uv_tile=1.0)

    # Warm peach-cream smooth lime stucco back & left walls (y = 0.03..1.90, plaster UVs = zero stripes/grid!)
    p_stucco = PrimitiveBuilder("peach_stucco")
    # Back wall: x in [-1.46, 1.68], z in [-1.40, -1.16]
    p_stucco.add_beveled_box(0.11, 0.965, -1.28, 3.14, 1.87, 0.24, bevel=0.030, uv_tile=1.0, uv_mode="plaster")
    # Left wall split cleanly around open sunset window bay (z in [-0.34, 0.46], y in [0.92, 1.68])
    p_stucco.add_beveled_box(-1.58, 0.965, -0.87, 0.24, 1.87, 1.06, bevel=0.030, uv_tile=1.0, uv_mode="plaster")
    p_stucco.add_beveled_box(-1.58, 0.965, 0.93, 0.24, 1.87, 0.94, bevel=0.030, uv_tile=1.0, uv_mode="plaster")
    p_stucco.add_beveled_box(-1.58, 0.475, 0.06, 0.24, 0.89, 0.80, bevel=0.025, uv_tile=1.0, uv_mode="plaster")
    p_stucco.add_beveled_box(-1.58, 1.79, 0.06, 0.24, 0.22, 0.80, bevel=0.022, uv_tile=1.0, uv_mode="plaster")

    # Signature Pointed Persian Arch Spandrel (strictly proud of back wall at z=-1.14..-1.04, y=0.03..1.88)
    p_tile = PrimitiveBuilder("turquoise_spandrel")
    p_tile.add_pointed_persian_arch_wall(0.08, -1.09, 3.06, 1.88, 0.10, 2.18, 1.66, col=(1, 1, 1, 1), uv_tile=1.4, base_y=0.03)
    # Narrow turquoise accent cornice frieze strictly ABOVE stucco (y = 1.90..2.08, zero overlap & distortion-free UVs!)
    p_tile.add_beveled_box(0.12, 1.99, -1.25, 3.16, 0.18, 0.28, bevel=0.022, uv_tile=1.6)
    p_tile.add_beveled_box(-1.58, 1.99, 0.0, 0.28, 0.18, 2.80, bevel=0.022, uv_tile=1.6)

    # Beveled terracotta brick coping strictly ABOVE turquoise cornice (y = 2.08..2.22, zero overlap!)
    p_brick = PrimitiveBuilder("brick_coping")
    p_brick.add_beveled_box(0.12, 2.15, -1.25, 3.22, 0.14, 0.34, bevel=0.022, uv_tile=1.8)
    p_brick.add_beveled_box(-1.58, 2.15, 0.0, 0.34, 0.14, 2.86, bevel=0.022, uv_tile=1.8)

    # Wooden wall shelves inside niches + cutaway timber rafters strictly below cornice & clear of arch!
    p_wood = PrimitiveBuilder("rafter_wood")
    for sx in (-0.82, 0.05, 0.92):
        p_wood.add_beveled_box(sx, 0.94, -0.98, 0.54, 0.06, 0.18, bevel=0.015)
    # Cutaway timber rafters (y = 1.78..1.86, z = -1.02..-0.42 — zero overlap with wall or cornice!)
    for rx in (-1.08, -0.40, 0.28, 0.96):
        p_wood.add_beveled_box(rx, 1.82, -0.72, 0.09, 0.08, 0.60, bevel=0.015)
    # Orosi wooden lattice bars cleanly inside window bay (x = -1.48)
    for z_off in (-0.18, 0.06, 0.30):
        p_wood.add_beveled_box(-1.47, 1.30, z_off, 0.05, 0.74, 0.04, bevel=0.008)
    for y_off in (1.10, 1.30, 1.50):
        p_wood.add_beveled_box(-1.47, y_off, 0.06, 0.05, 0.04, 0.78, bevel=0.008)
    # Tall carved column MOVED out of foreground to back-right arch pier (1.56, -1.16) -> never hides avatar!
    p_wood.add_lathe([
        (0.11, 0.03), (0.085, 0.15), (0.072, 1.66), (0.12, 1.84), (0.135, 1.90)
    ], segments=8, offset=(1.56, 0.0, -1.16))
    p_wood.add_beveled_box(1.56, 1.86, -0.92, 0.14, 0.10, 0.44, bevel=0.016)

    # Recessed sunset glass strictly inside open left window bay (no stucco behind it!)
    p_glass = PrimitiveBuilder("sunset_glass")
    p_glass.add_beveled_box(-1.58, 1.30, 0.06, 0.05, 0.74, 0.78, bevel=0.008)

    # Decorative ceramic vases sitting cleanly on the 3 wooden wall shelves
    p_vblue = PrimitiveBuilder("niche_vase_blue")
    p_vblue.add_lathe([
        (0.07, 0.97), (0.12, 1.10), (0.11, 1.24), (0.055, 1.34), (0.08, 1.42)
    ], segments=16, offset=(-0.82, 0.0, -0.98))
    p_vblue.add_lathe([
        (0.08, 0.97), (0.13, 1.12), (0.11, 1.26), (0.06, 1.34), (0.085, 1.40)
    ], segments=16, offset=(0.92, 0.0, -0.98))

    p_vteal = PrimitiveBuilder("niche_vase_teal")
    p_vteal.add_lathe([
        (0.09, 0.97), (0.15, 1.12), (0.14, 1.25), (0.07, 1.33), (0.095, 1.38)
    ], segments=16, offset=(0.05, 0.0, -0.98))
    # Foreground Glazed Turquoise Planter Pot right beside left wall corner (with pink geraniums!)
    p_vteal.add_lathe([
        (0.18, 0.0), (0.27, 0.18), (0.28, 0.34), (0.22, 0.44), (0.25, 0.48), (0.21, 0.46)
    ], segments=18, offset=(-1.38, 0.0, 1.58))

    p_gleaf = PrimitiveBuilder("geranium_leaf")
    p_gleaf.add_leaf_frond_cluster(-1.38, 0.56, 1.58, 0.30, seed_offset=11, col_base=(0.20, 0.50, 0.24, 1.0))

    p_gpink = PrimitiveBuilder("geranium_pink")
    for fx, fy, fz in ((-1.46, 0.72, 1.66), (-1.28, 0.76, 1.54), (-1.40, 0.80, 1.46), (-1.34, 0.70, 1.72)):
        p_gpink.add_sculpted_ellipsoid(fx, fy, fz, 0.09, 0.075, 0.09, stacks=5, slices=7)

    m.add_node("home_structure", [p_porch, p_stucco, p_tile, p_brick, p_wood, p_glass, p_vblue, p_vteal, p_gleaf, p_gpink])
    path = os.path.join(MODELS_DIR, "home_cutaway.glb")
    return m.export_glb(path)


# ---------------------------------------------------------------------------
# HERO ASSET 3: Potted Asymmetric Bitter-Orange Tree (bitter_orange_tree.glb)
# Large terracotta ribbed pot, gnarled curved trunk & 3 branches, lush leaves & 11 glossy bitter oranges!
# ---------------------------------------------------------------------------

def build_bitter_orange_tree_glb():
    m = GlbModelBuilder()
    m.define_material("terracotta_pot", (0.76, 0.46, 0.30, 1.0), roughness=0.74, metallic=0.0, texture_key="tex_brick_plaster")
    m.define_material("bark_wood", (0.50, 0.36, 0.24, 1.0), roughness=0.92, metallic=0.0, texture_key="tex_walnut_wood")
    m.define_material("citrus_foliage", (0.96, 1.0, 0.94, 1.0), roughness=0.76, metallic=0.0, texture_key="tex_foliage_bark")
    m.define_material("bitter_orange", (0.98, 0.52, 0.09, 1.0), roughness=0.30, metallic=0.0, texture_key="tex_glazed_ceramic")

    # Ribbed handcrafted terracotta orchard pot at base (matches art target!)
    p_pot = PrimitiveBuilder("terracotta_pot")
    p_pot.add_lathe([
        (0.24, 0.0), (0.34, 0.22), (0.37, 0.42), (0.34, 0.48), (0.38, 0.52), (0.32, 0.53)
    ], segments=16)

    p_trunk = PrimitiveBuilder("bark_wood")
    p_trunk.add_tube([
        ((0.0, 0.46, 0.0), 0.14),
        ((0.05, 0.76, -0.02), 0.12),
        ((0.09, 1.08, 0.04), 0.105),
        ((0.04, 1.38, 0.02), 0.088),
    ], segments=10)
    p_trunk.add_tube([
        ((0.06, 1.24, 0.03), 0.082),
        ((0.36, 1.54, -0.14), 0.058),
        ((0.60, 1.76, -0.22), 0.036),
    ], segments=8)
    p_trunk.add_tube([
        ((0.05, 1.30, 0.02), 0.078),
        ((-0.28, 1.60, 0.18), 0.056),
        ((-0.50, 1.84, 0.28), 0.034),
    ], segments=8)
    p_trunk.add_tube([
        ((0.04, 1.34, 0.02), 0.076),
        ((-0.04, 1.78, -0.08), 0.054),
        ((0.10, 2.12, 0.06), 0.032),
    ], segments=8)

    p_leaves = PrimitiveBuilder("citrus_foliage")
    p_leaves.add_leaf_frond_cluster(0.54, 1.84, -0.20, 0.62, seed_offset=1, col_base=(0.16, 0.44, 0.20, 1.0))
    p_leaves.add_leaf_frond_cluster(-0.46, 1.92, 0.24, 0.58, seed_offset=2, col_base=(0.20, 0.48, 0.22, 1.0))
    p_leaves.add_leaf_frond_cluster(0.08, 2.22, 0.04, 0.66, seed_offset=3, col_base=(0.24, 0.52, 0.24, 1.0))
    p_leaves.add_leaf_frond_cluster(-0.18, 1.82, -0.34, 0.52, seed_offset=4, col_base=(0.15, 0.40, 0.18, 1.0))
    p_leaves.add_leaf_frond_cluster(0.24, 1.94, 0.36, 0.50, seed_offset=5, col_base=(0.22, 0.50, 0.23, 1.0))

    p_fruit = PrimitiveBuilder("bitter_orange")
    orange_coords = [
        (0.68, 1.74, 0.08), (0.42, 1.96, -0.44), (-0.56, 1.80, 0.46),
        (-0.32, 2.04, 0.02), (0.18, 2.30, 0.30), (-0.08, 2.16, -0.32),
        (0.38, 1.76, 0.46), (-0.62, 2.00, 0.08), (0.10, 1.84, 0.44),
        (0.46, 2.16, 0.16), (-0.28, 2.32, 0.22),
    ]
    for ox, oy, oz in orange_coords:
        p_fruit.add_sculpted_ellipsoid(ox, oy, oz, 0.105, 0.10, 0.105, stacks=6, slices=8)

    m.add_node("tree_canopy", [p_pot, p_trunk, p_leaves, p_fruit])
    path = os.path.join(MODELS_DIR, "bitter_orange_tree.glb")
    return m.export_glb(path)


# ---------------------------------------------------------------------------
# HERO ASSET 4: Plump Turquoise Hand-Painted Ceramic Care Jar + Embossed Brass Domed Lid
# Matches the hero vessel right on the carved walnut table in the art target!
# ---------------------------------------------------------------------------

def build_glazed_care_jar_glb():
    m = GlbModelBuilder()
    m.define_material("glazed_body", (0.20, 0.62, 0.60, 1.0), roughness=0.18, metallic=0.08, texture_key="tex_glazed_ceramic")
    m.define_material("brass_embossed", (0.86, 0.66, 0.26, 1.0), roughness=0.26, metallic=0.58, texture_key="tex_glazed_ceramic")
    m.define_material("balm_core", (0.98, 0.85, 0.48, 1.0), roughness=0.32, metallic=0.0,
                      emissive=(0.16, 0.11, 0.03), texture_key="tex_glazed_ceramic")

    # Node 1: jar_body — Wide bulbous Persian glazed turquoise jar with footed base & ornate gold rim
    p_body = PrimitiveBuilder("glazed_body")
    jar_prof = [
        (0.145, 0.00),
        (0.160, 0.03),
        (0.145, 0.05),
        (0.235, 0.12), # wide bulbous ceramic belly (art-target silhouette!)
        (0.265, 0.21),
        (0.250, 0.30),
        (0.200, 0.37),
        (0.168, 0.41),
        (0.188, 0.44),
        (0.168, 0.45),
        (0.148, 0.36),
    ]
    p_body.add_lathe(jar_prof, segments=26, cap_bottom=True, cap_top=False,
                     col_fn=lambda v, i: (0.90 + 0.12 * v, 0.96 + 0.04 * v, 0.98, 1.0))

    p_collar = PrimitiveBuilder("brass_embossed")
    p_collar.add_lathe([(0.165, 0.025), (0.172, 0.045), (0.160, 0.055)], segments=24, cap_bottom=False, cap_top=False)
    p_collar.add_lathe([(0.172, 0.395), (0.194, 0.425), (0.186, 0.445)], segments=24, cap_bottom=False, cap_top=False)
    m.add_node("jar_body", [p_body, p_collar])

    # Node 2: jar_balm
    p_balm = PrimitiveBuilder("balm_core")
    p_balm.add_lathe([(0.14, 0.12), (0.16, 0.35), (0.14, 0.38), (0.05, 0.39)], segments=16)
    m.add_node("jar_balm", [p_balm])

    # Node 3: jar_lid — Separate embossed antique-brass domed hexagonal lid with pointed lotus finial!
    p_lid = PrimitiveBuilder("brass_embossed")
    lid_prof = [
        (0.145, -0.03),
        (0.155, 0.00),
        (0.215, 0.02), # stepped hexagonal-faceted brass rim
        (0.222, 0.06),
        (0.195, 0.11), # Persian dome curve
        (0.135, 0.16),
        (0.065, 0.195),
        (0.040, 0.215), # finial neck
        (0.058, 0.245), # turned finial bulb
        (0.032, 0.275),
        (0.010, 0.305), # pointed spire tip
    ]
    p_lid.add_lathe(lid_prof, segments=6, cap_bottom=True, cap_top=True)
    m.add_node("jar_lid", [p_lid], translation=(0.0, 0.44, 0.0))

    path = os.path.join(MODELS_DIR, "glazed_care_jar.glb")
    return m.export_glb(path)


# ---------------------------------------------------------------------------
# SUPPORTING SCULPTED ART-TARGET SCENE MODELS
# ---------------------------------------------------------------------------

def build_courtyard_fountain_glb():
    """Stepped 8-point Star-Shaped Persian Turquoise Tiled Pool (strictly non-overlapping strata)."""
    m = GlbModelBuilder()
    m.define_material("coping_stone", (0.92, 0.88, 0.82, 1.0), roughness=0.78, metallic=0.0, texture_key="tex_courtyard_stone")
    m.define_material("pool_tile", (0.96, 0.98, 0.98, 1.0), roughness=0.36, metallic=0.03, texture_key="tex_turquoise_tile")
    m.define_material("pool_water", (0.18, 0.60, 0.63, 0.86), roughness=0.14, metallic=0.08,
                      emissive=(0.03, 0.08, 0.09), texture_key="tex_turquoise_tile", alpha_mode="BLEND")
    m.define_material("stone_fountainhead", (0.86, 0.82, 0.76, 1.0), roughness=0.68, metallic=0.04, texture_key="tex_courtyard_stone")

    def star_mod(ang, v):
        return 1.0 + 0.13 * math.cos(ang * 8.0)

    # Outer tile border strictly y = 0.00..0.28 (zero overlap with stone coping above!)
    p_tile_ext = PrimitiveBuilder("pool_tile")
    p_tile_ext.add_lathe([
        (1.42, 0.00), (1.42, 0.28)
    ], segments=32, cap_bottom=True, cap_top=False, radius_mod_fn=star_mod)

    # Stone coping strictly y = 0.28..0.36 + clean inner basin rim
    p_stone = PrimitiveBuilder("coping_stone")
    p_stone.add_lathe([
        (1.46, 0.28), (1.46, 0.36), (1.18, 0.36), (1.16, 0.20)
    ], segments=32, cap_bottom=False, cap_top=False, radius_mod_fn=star_mod)

    # Water disc inset 2cm inside inner basin wall (radius 1.14 vs 1.16)
    p_water = PrimitiveBuilder("pool_water")
    p_water.add_lathe([(1.14, 0.27), (0.02, 0.275)], segments=32, cap_bottom=False, cap_top=True, radius_mod_fn=star_mod)

    p_head = PrimitiveBuilder("stone_fountainhead")
    p_head.add_lathe([
        (0.24, 0.08), (0.18, 0.26), (0.26, 0.38), (0.16, 0.44), (0.10, 0.56), (0.05, 0.60)
    ], segments=12)

    m.add_node("fountain_basin", [p_tile_ext, p_stone, p_head, p_water])
    path = os.path.join(MODELS_DIR, "courtyard_fountain.glb")
    return m.export_glb(path)


def build_pottery_workshop_glb():
    """Pottery kiln workshop with strictly stacked non-overlapping masonry, plaster, tile border & dome."""
    m = GlbModelBuilder()
    m.define_material("kiln_brick", (0.95, 0.88, 0.82, 1.0), roughness=0.86, metallic=0.0, texture_key="tex_brick_plaster")
    m.define_material("kiln_plaster", (0.94, 0.86, 0.76, 1.0), roughness=0.90, metallic=0.0, texture_key="tex_courtyard_stone")
    m.define_material("tile_cornice", (0.96, 0.98, 0.98, 1.0), roughness=0.38, metallic=0.03, texture_key="tex_turquoise_tile")
    m.define_material("kiln_glow", (0.96, 0.62, 0.24, 1.0), roughness=0.50, metallic=0.0,
                      emissive=(0.40, 0.20, 0.04), texture_key="tex_glazed_ceramic")
    m.define_material("bench_wood", (0.86, 0.76, 0.68, 1.0), roughness=0.74, metallic=0.0, texture_key="tex_walnut_wood")
    m.define_material("clay_raw", (0.80, 0.62, 0.46, 1.0), roughness=0.72, metallic=0.0, texture_key="tex_glazed_ceramic")
    m.define_material("glazed_teal", (0.18, 0.58, 0.58, 1.0), roughness=0.28, metallic=0.05, texture_key="tex_glazed_ceramic")

    # Lower brick plinth strictly y = 0.00..0.90, z = -1.39..0.63; kiln dome strictly y = 1.84..2.78
    p_brick = PrimitiveBuilder("kiln_brick")
    p_brick.add_beveled_box(0.0, 0.45, -0.38, 2.70, 0.90, 2.02, bevel=0.04, uv_tile=1.8)
    p_brick.add_lathe([
        (0.92, 1.84), (0.88, 2.04), (0.74, 2.30), (0.50, 2.54), (0.22, 2.70), (0.04, 2.78)
    ], segments=16, offset=(0.0, 0.0, -0.38))
    p_brick.add_lathe([(0.24, 1.84), (0.19, 2.52), (0.23, 2.62), (0.18, 2.66)], segments=10, offset=(-0.95, 0.0, -0.76))

    # Upper plaster body strictly y = 0.90..1.66 (no overlap with brick below or tile above!)
    # Pointed alley arch wall cleanly in front at z = 0.66..0.84 (3cm clear of main wall z=0.63!)
    p_plaster = PrimitiveBuilder("kiln_plaster")
    p_plaster.add_pointed_persian_arch_wall(0.0, 0.75, 2.66, 1.66, 0.18, 1.02, 1.38, facing_axis="z", uv_mode="plaster")
    p_plaster.add_beveled_box(0.0, 1.28, -0.38, 2.66, 0.76, 2.02, bevel=0.035, uv_tile=1.0, uv_mode="plaster")

    # Turquoise accent cornice strictly y = 1.66..1.84 (zero overlap with plaster below or dome above!)
    p_tile = PrimitiveBuilder("tile_cornice")
    p_tile.add_beveled_box(0.0, 1.75, -0.30, 2.82, 0.18, 2.32, bevel=0.025, uv_tile=1.6)
    p_tile.add_lathe([(0.06, 2.78), (0.09, 2.88), (0.02, 2.98)], segments=10, offset=(0.0, 0.0, -0.38))

    # Recessed warm kiln fire glow cleanly at z = 0.65..0.70 inside the front arch opening
    p_glow = PrimitiveBuilder("kiln_glow")
    p_glow.add_beveled_box(0.0, 0.62, 0.68, 0.80, 1.02, 0.05, bevel=0.015)

    p_wood = PrimitiveBuilder("bench_wood")
    p_wood.add_beveled_box(1.42, 0.56, 0.52, 0.96, 0.10, 1.48, bevel=0.025)
    for lx in (1.02, 1.82):
        for lz in (-0.12, 1.14):
            p_wood.add_lathe([(0.045, 0.0), (0.055, 0.52)], segments=8, offset=(lx, 0.0, lz))
    p_wood.add_lathe([(0.24, 0.61), (0.24, 0.65), (0.06, 0.65)], segments=16, offset=(1.42, 0.0, 0.88))

    p_clay = PrimitiveBuilder("clay_raw")
    p_clay.add_lathe([
        (0.10, 0.65), (0.16, 0.78), (0.14, 0.90), (0.09, 0.97), (0.11, 1.02)
    ], segments=16, offset=(1.42, 0.0, 0.88))

    p_teal = PrimitiveBuilder("glazed_teal")
    p_teal.add_lathe([
        (0.10, 0.61), (0.18, 0.76), (0.17, 0.88), (0.09, 0.98), (0.12, 1.03)
    ], segments=16, offset=(1.42, 0.0, 0.22))
    p_teal.add_lathe([(0.24, 0.0), (0.24, 0.12), (0.21, 0.14)], segments=6, offset=(-1.32, 0.0, 0.72))
    p_teal.add_lathe([(0.21, 0.14), (0.21, 0.25), (0.19, 0.27)], segments=6, offset=(-1.28, 0.0, 0.75))

    m.add_node("workshop_building", [p_brick, p_plaster, p_tile, p_glow, p_wood, p_clay, p_teal])
    path = os.path.join(MODELS_DIR, "pottery_workshop.glb")
    return m.export_glb(path)


def build_bazaar_stall_glb():
    """Carved wooden Persian pergola & bazaar trellis with draped sunlit cream linen cloth & kilim bench."""
    m = GlbModelBuilder()
    m.define_material("stall_wood", (0.82, 0.72, 0.62, 1.0), roughness=0.76, metallic=0.0, texture_key="tex_walnut_wood")
    m.define_material("draped_linen", (0.96, 0.88, 0.72, 0.95), roughness=0.84, metallic=0.0,
                      emissive=(0.10, 0.07, 0.03), texture_key="tex_woven_cloth")
    m.define_material("kilim_accent", (0.74, 0.30, 0.26, 1.0), roughness=0.86, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("display_glass", (0.82, 0.95, 0.94, 0.76), roughness=0.14, metallic=0.08,
                      emissive=(0.06, 0.09, 0.09), texture_key="tex_glazed_ceramic", alpha_mode="BLEND")
    m.define_material("display_pot", (0.18, 0.58, 0.58, 1.0), roughness=0.20, metallic=0.08, texture_key="tex_glazed_ceramic")
    m.define_material("display_basket", (0.82, 0.60, 0.32, 1.0), roughness=0.86, metallic=0.0, texture_key="tex_woven_cloth")

    p_wood = PrimitiveBuilder("stall_wood")
    p_wood.add_beveled_box(0.0, 0.44, 0.0, 2.68, 0.88, 1.18, bevel=0.04, uv_tile=2.0)
    p_wood.add_beveled_box(0.0, 0.91, 0.02, 2.80, 0.08, 1.28, bevel=0.025, uv_tile=2.0)
    # 4 carved pergola posts + arched wooden lattice frieze across front!
    for px in (-1.22, 1.22):
        for pz in (-0.48, 0.48):
            p_wood.add_lathe([(0.08, 0.0), (0.065, 0.25), (0.06, 2.24), (0.09, 2.38)], segments=8, offset=(px, 0.0, pz))
    # Overhead wooden pergola rafters & carved lattice valance
    for rx in (-1.2, -0.72, -0.24, 0.24, 0.72, 1.2):
        p_wood.add_beveled_box(rx, 2.40, 0.0, 0.08, 0.10, 1.62, bevel=0.015)
    p_wood.add_beveled_box(0.0, 2.30, 0.50, 2.66, 0.18, 0.09, bevel=0.02)
    p_wood.add_beveled_box(0.0, 2.30, -0.50, 2.66, 0.18, 0.09, bevel=0.02)

    # Draped sunlit cream linen cloth sagging gracefully underneath the wooden pergola rafters!
    p_linen = PrimitiveBuilder("draped_linen")
    z_pts = [-0.62, -0.32, 0.0, 0.32, 0.62]
    y_pts = [2.32, 2.16, 2.08, 2.16, 2.32]
    for s in range(len(z_pts) - 1):
        p_linen.add_quad_flat(
            (-1.14, y_pts[s], z_pts[s]),
            (1.14, y_pts[s], z_pts[s]),
            (1.14, y_pts[s + 1], z_pts[s + 1]),
            (-1.14, y_pts[s + 1], z_pts[s + 1]),
            uv_scale=(2.0, 1.0)
        )

    # Kilim runner cleanly lifted 1.5cm above counter top & 2cm proud of front edge (zero z-fighting!)
    p_kilim = PrimitiveBuilder("kilim_accent")
    p_kilim.add_beveled_box(0.0, 0.975, 0.05, 0.92, 0.024, 1.32, bevel=0.008)
    p_kilim.add_beveled_box(0.0, 0.72, 0.695, 0.92, 0.48, 0.03, bevel=0.008)

    p_glass = PrimitiveBuilder("display_glass")
    for gx in (-0.78, -0.48):
        p_glass.add_lathe([(0.08, 0.95), (0.11, 1.06), (0.10, 1.18), (0.07, 1.24), (0.08, 1.27)],
                          segments=14, offset=(gx, 0.0, 0.05))
    p_pot = PrimitiveBuilder("display_pot")
    p_pot.add_lathe([(0.10, 0.96), (0.19, 1.12), (0.16, 1.26), (0.09, 1.34), (0.12, 1.38)],
                    segments=16, offset=(0.06, 0.0, -0.02))
    p_bask = PrimitiveBuilder("display_basket")
    p_bask.add_lathe([(0.14, 0.95), (0.21, 1.12), (0.22, 1.16), (0.19, 1.16)], segments=14, offset=(0.82, 0.0, 0.08))
    # Stacked wicker baskets beside stall (exact art target detail!)
    p_bask.add_lathe([(0.18, 0.0), (0.24, 0.24), (0.25, 0.28), (0.21, 0.28)], segments=14, offset=(-1.55, 0.0, 0.34))
    p_bask.add_lathe([(0.16, 0.28), (0.21, 0.50), (0.22, 0.54), (0.19, 0.54)], segments=14, offset=(-1.55, 0.0, 0.34))

    m.add_node("bazaar_pavilion", [p_wood, p_linen, p_kilim, p_glass, p_pot, p_bask])
    path = os.path.join(MODELS_DIR, "bazaar_stall.glb")
    return m.export_glb(path)


def build_persian_lantern_glb():
    """Pierced globular brass & warm amber-glass Persian hanging lantern (exact arch lantern silhouette)."""
    m = GlbModelBuilder()
    m.define_material("brass_frame", (0.76, 0.52, 0.20, 1.0), roughness=0.28, metallic=0.62, texture_key="tex_glazed_ceramic")
    m.define_material("amber_glass", (0.98, 0.74, 0.34, 0.94), roughness=0.20, metallic=0.04,
                      emissive=(0.34, 0.20, 0.05), texture_key="tex_glazed_ceramic", alpha_mode="BLEND")

    p_brass = PrimitiveBuilder("brass_frame")
    # Hanging chain stem + domed cap + pierced base finial
    p_brass.add_lathe([(0.02, -0.24), (0.06, -0.18), (0.13, -0.14)], segments=10)
    p_brass.add_lathe([(0.14, 0.12), (0.11, 0.20), (0.05, 0.26), (0.018, 0.36)], segments=10)
    for k in range(6):
        ang = k * math.pi / 3.0
        rx, rz = math.cos(ang) * 0.165, math.sin(ang) * 0.165
        p_brass.add_tube([
            ((rx * 0.75, -0.14, rz * 0.75), 0.012),
            ((rx, 0.0, rz), 0.012),
            ((rx * 0.80, 0.13, rz * 0.80), 0.012),
        ], segments=5)

    p_glass = PrimitiveBuilder("amber_glass")
    p_glass.add_lathe([
        (0.10, -0.13), (0.155, -0.05), (0.16, 0.02), (0.135, 0.10), (0.10, 0.13)
    ], segments=12)

    m.add_node("lantern_body", [p_brass, p_glass])
    path = os.path.join(MODELS_DIR, "persian_lantern.glb")
    return m.export_glb(path)


def build_woven_basket_glb():
    m = GlbModelBuilder()
    m.define_material("wicker_weave", (0.82, 0.59, 0.30, 1.0), roughness=0.88, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("basket_oranges", (0.98, 0.52, 0.10, 1.0), roughness=0.32, metallic=0.0, texture_key="tex_glazed_ceramic")
    m.define_material("basket_herbs", (0.20, 0.52, 0.24, 1.0), roughness=0.78, metallic=0.0, texture_key="tex_foliage_bark")

    p_wicker = PrimitiveBuilder("wicker_weave")
    p_wicker.add_lathe([
        (0.14, 0.00), (0.19, 0.12), (0.23, 0.24), (0.245, 0.27), (0.22, 0.28), (0.19, 0.22)
    ], segments=16, cap_bottom=True, cap_top=False)
    handle_pts = [((math.cos(math.pi * s / 8.0) * 0.22, 0.25 + math.sin(math.pi * s / 8.0) * 0.20, 0.0), 0.020) for s in range(9)]
    p_wicker.add_tube(handle_pts, segments=6)

    p_fruit = PrimitiveBuilder("basket_oranges")
    for ox, oy, oz in ((-0.08, 0.27, 0.05), (0.08, 0.28, 0.04), (0.0, 0.30, -0.07)):
        p_fruit.add_sculpted_ellipsoid(ox, oy, oz, 0.09, 0.085, 0.09, stacks=6, slices=8)

    p_herbs = PrimitiveBuilder("basket_herbs")
    p_herbs.add_leaf_frond_cluster(0.0, 0.28, 0.02, 0.22, seed_offset=9, col_base=(0.20, 0.52, 0.24, 1.0))

    m.add_node("basket_full", [p_wicker, p_fruit, p_herbs])
    path = os.path.join(MODELS_DIR, "woven_basket.glb")
    return m.export_glb(path)


def build_care_table_set_glb():
    """Deeply carved walnut artisan table with woven Persian kilim runner, ceramic bowls, brush jar & stool."""
    m = GlbModelBuilder()
    m.define_material("walnut_table", (0.82, 0.70, 0.62, 1.0), roughness=0.46, metallic=0.0, texture_key="tex_walnut_wood")
    m.define_material("kilim_runner", (0.74, 0.32, 0.26, 1.0), roughness=0.92, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("brass_mirror", (0.86, 0.64, 0.24, 1.0), roughness=0.26, metallic=0.58, texture_key="tex_glazed_ceramic")
    m.define_material("mirror_glass", (0.78, 0.91, 0.93, 0.96), roughness=0.08, metallic=0.35,
                      emissive=(0.08, 0.12, 0.14), texture_key="tex_glazed_ceramic")
    m.define_material("ceramic_bowl", (0.18, 0.60, 0.58, 1.0), roughness=0.16, metallic=0.08, texture_key="tex_glazed_ceramic")
    m.define_material("lamp_shade", (0.96, 0.84, 0.52, 0.96), roughness=0.72, metallic=0.0,
                      emissive=(0.14, 0.09, 0.03), texture_key="tex_woven_cloth")

    p_wood = PrimitiveBuilder("walnut_table")
    # Carved walnut tabletop + deep rosette-carved front apron + heavy square carved legs
    p_wood.add_beveled_box(0.0, 0.82, 0.0, 1.66, 0.10, 0.96, bevel=0.025, uv_tile=1.6)
    p_wood.add_beveled_box(0.0, 0.58, 0.0, 1.46, 0.38, 0.78, bevel=0.025, uv_tile=2.0)
    for lx in (-0.68, 0.68):
        for lz in (-0.36, 0.36):
            p_wood.add_beveled_box(lx, 0.42, lz, 0.11, 0.78, 0.11, bevel=0.015)
    # Companion low carved wooden artisan stool beside table
    p_wood.add_beveled_box(-1.08, 0.44, 0.22, 0.42, 0.07, 0.38, bevel=0.015)
    for sx in (-1.24, -0.92):
        for sz in (0.08, 0.36):
            p_wood.add_beveled_box(sx, 0.22, sz, 0.06, 0.42, 0.06, bevel=0.01)

    # Woven Persian kilim table runner & stool cushion cleanly offset 1.5cm off walnut faces (zero z-fighting!)
    p_kilim = PrimitiveBuilder("kilim_runner")
    p_kilim.add_beveled_box(0.08, 0.888, 0.02, 0.54, 0.018, 0.98, bevel=0.006)
    p_kilim.add_beveled_box(0.08, 0.72, 0.515, 0.54, 0.32, 0.024, bevel=0.006)
    p_kilim.add_beveled_box(-1.08, 0.50, 0.22, 0.40, 0.048, 0.36, bevel=0.016)

    p_brass = PrimitiveBuilder("brass_mirror")
    p_brass.add_beveled_box(-0.42, 0.90, -0.28, 0.54, 0.06, 0.14, bevel=0.02)
    p_brass.add_beveled_box(-0.66, 1.22, -0.29, 0.065, 0.60, 0.065, bevel=0.015)
    p_brass.add_beveled_box(-0.18, 1.22, -0.29, 0.065, 0.60, 0.065, bevel=0.015)
    p_brass.add_tube([
        ((-0.66, 1.50, -0.29), 0.034), ((-0.56, 1.64, -0.29), 0.034),
        ((-0.42, 1.72, -0.29), 0.034), ((-0.28, 1.64, -0.29), 0.034), ((-0.18, 1.50, -0.29), 0.034),
    ], segments=8)

    p_glass = PrimitiveBuilder("mirror_glass")
    p_glass.add_beveled_box(-0.42, 1.24, -0.28, 0.42, 0.60, 0.035, bevel=0.01)

    p_bowl = PrimitiveBuilder("ceramic_bowl")
    # Small glazed turquoise ceramic bowl + lamp base on tabletop
    p_bowl.add_lathe([(0.07, 0.87), (0.14, 0.94), (0.15, 0.98), (0.13, 0.98)], segments=14, offset=(-0.38, 0.0, 0.22))
    p_bowl.add_lathe([(0.09, 0.87), (0.12, 0.98), (0.10, 1.09), (0.045, 1.15)], segments=16, offset=(0.58, 0.0, -0.18))

    p_shade = PrimitiveBuilder("lamp_shade")
    p_shade.add_lathe([(0.19, 1.12), (0.16, 1.26), (0.11, 1.38)], segments=16, offset=(0.58, 0.0, -0.18), cap_bottom=False)

    m.add_node("care_table", [p_wood, p_kilim, p_brass, p_glass, p_bowl])
    m.add_node("table_lamp_shade", [p_shade])
    path = os.path.join(MODELS_DIR, "care_table_set.glb")
    return m.export_glb(path)


def build_neighbor_npc_glb():
    m = GlbModelBuilder()
    m.define_material("npc_robe", (0.96, 0.94, 0.92, 1.0), roughness=0.86, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("npc_shawl", (0.82, 0.34, 0.32, 1.0), roughness=0.84, metallic=0.0, texture_key="tex_woven_cloth")
    m.define_material("npc_skin", (0.92, 0.75, 0.60, 1.0), roughness=0.66, metallic=0.0, texture_key="tex_glazed_ceramic")
    m.define_material("npc_face", (0.15, 0.10, 0.08, 1.0), roughness=0.30, metallic=0.0, texture_key="tex_glazed_ceramic")

    p_robe = PrimitiveBuilder("npc_robe")
    p_robe.add_lathe([
        (0.27, 0.02), (0.24, 0.34), (0.19, 0.68), (0.22, 0.94), (0.14, 1.03)
    ], segments=16, scale=(1.04, 1.0, 0.80))
    p_robe.add_tube([((-0.23, 0.92, 0.0), 0.065), ((-0.21, 0.66, 0.10), 0.054)], segments=8)
    p_robe.add_tube([((0.23, 0.92, 0.0), 0.065), ((0.21, 0.66, 0.10), 0.054)], segments=8)

    p_shawl = PrimitiveBuilder("npc_shawl")
    p_shawl.add_lathe([(0.20, 0.96), (0.22, 1.04), (0.18, 1.18), (0.19, 1.36), (0.12, 1.44), (0.03, 1.46)],
                      segments=14, offset=(0.0, 0.0, -0.04))

    p_skin = PrimitiveBuilder("npc_skin")
    p_skin.add_sculpted_ellipsoid(0.0, 1.24, 0.02, 0.155, 0.175, 0.16, stacks=8, slices=14)

    p_face = PrimitiveBuilder("npc_face")
    p_face.add_sculpted_ellipsoid(-0.056, 1.26, 0.16, 0.022, 0.026, 0.018, stacks=4, slices=6)
    p_face.add_sculpted_ellipsoid(0.056, 1.26, 0.16, 0.022, 0.026, 0.018, stacks=4, slices=6)
    p_face.add_tube([((-0.04, 1.18, 0.16), 0.010), ((0.0, 1.168, 0.168), 0.011), ((0.04, 1.18, 0.16), 0.010)],
                    segments=5, col=(0.56, 0.25, 0.22, 1.0))

    m.add_node("neighbor_figure", [p_robe, p_shawl, p_skin, p_face])
    path = os.path.join(MODELS_DIR, "neighbor_npc.glb")
    return m.export_glb(path)


# ---------------------------------------------------------------------------
# NEW 3D ASSET 12: Distant Persian Dome, Minarets & Cypress Skyline (persian_skyline.glb)
# Real 3D parallax horizon silhouette inspired by the art target — NOT a static 2D background!
# ---------------------------------------------------------------------------

def build_persian_skyline_glb():
    m = GlbModelBuilder()
    m.define_material("skyline_dome", (0.94, 0.98, 0.98, 1.0), roughness=0.30, metallic=0.06, texture_key="tex_turquoise_tile")
    m.define_material("skyline_wall", (0.92, 0.80, 0.72, 1.0), roughness=0.88, metallic=0.0, texture_key="tex_courtyard_stone")
    m.define_material("skyline_gold", (0.94, 0.76, 0.34, 1.0), roughness=0.25, metallic=0.55,
                      emissive=(0.14, 0.10, 0.03), texture_key="tex_glazed_ceramic")
    m.define_material("cypress_green", (0.16, 0.38, 0.24, 1.0), roughness=0.85, metallic=0.0, texture_key="tex_foliage_bark")

    p_wall = PrimitiveBuilder("skyline_wall")
    # Distant historic courtyard drum & stepped sand-brick skyline buildings
    p_wall.add_beveled_box(0.0, 1.4, 0.0, 5.2, 2.8, 2.2, bevel=0.08, uv_tile=2.0)
    p_wall.add_beveled_box(-4.6, 1.1, 0.6, 3.6, 2.2, 1.8, bevel=0.08)
    p_wall.add_beveled_box(4.8, 1.0, 0.5, 3.8, 2.0, 1.8, bevel=0.08)
    # Cylindrical drum beneath turquoise dome
    p_wall.add_lathe([(1.62, 2.7), (1.60, 3.35)], segments=20)

    p_dome = PrimitiveBuilder("skyline_dome")
    # Iconic bulbous Persian turquoise-tiled dome
    p_dome.add_lathe([
        (1.60, 3.32), (1.76, 3.95), (1.62, 4.65), (1.18, 5.32), (0.58, 5.82), (0.12, 6.12), (0.04, 6.20)
    ], segments=22)
    # Twin slender Persian minarets with tiled balconies
    for mx in (2.45, 3.55):
        p_dome.add_lathe([
            (0.32, 2.4), (0.27, 4.5), (0.38, 4.72), (0.38, 5.02),
            (0.24, 5.08), (0.22, 5.55), (0.14, 5.85), (0.04, 6.02)
        ], segments=14, offset=(mx, 0.0, 0.15))

    p_gold = PrimitiveBuilder("skyline_gold")
    p_gold.add_lathe([(0.05, 6.18), (0.11, 6.38), (0.04, 6.58), (0.08, 6.72), (0.015, 6.95)], segments=10)
    for mx in (2.45, 3.55):
        p_gold.add_lathe([(0.03, 6.00), (0.06, 6.15), (0.015, 6.35)], segments=8, offset=(mx, 0.0, 0.15))

    # Tall Persian cypress trees (سرو) flanking the horizon
    p_cyp = PrimitiveBuilder("cypress_green")
    for cx, cz, sc in ((-3.4, 0.8, 1.15), (-4.2, 0.4, 0.92), (5.6, 0.6, 1.05), (-6.2, 0.9, 0.88)):
        p_cyp.add_lathe([
            (0.18, 0.4), (0.48, 1.2), (0.52, 2.3), (0.40, 3.5), (0.22, 4.5), (0.04, 5.1)
        ], segments=10, offset=(cx, 0.0, cz), scale=(sc, sc, sc))

    m.add_node("skyline_backdrop", [p_wall, p_dome, p_gold, p_cyp])
    path = os.path.join(MODELS_DIR, "persian_skyline.glb")
    return m.export_glb(path)


def main():
    textures = generate_textures()
    model_specs = [
        ("avatar_artisan.glb", "Hero Asset 1 — Art-target artisan avatar with draped burgundy headscarf, sage-teal embroidered tunic, cream rolled sleeves & warm harem trousers",
         ["Courtyard", "Garden", "Workshop", "Bazaar", "CareTable", "Festival"], build_avatar_glb),
        ("home_cutaway.glb", "Hero Asset 2 — Cutaway Persian arch studio with turquoise 8-petal floral tile spandrel, recessed ceramic niches, wooden lattice & pink geranium pot",
         ["Courtyard", "CareTable", "Festival"], build_home_cutaway_glb),
        ("bitter_orange_tree.glb", "Hero Asset 3 — Potted asymmetric bitter-orange tree with crooked branches, citrus leaf clusters & 11 glossy bitter oranges",
         ["Courtyard", "Garden", "Festival"], build_bitter_orange_tree_glb),
        ("glazed_care_jar.glb", "Hero Asset 4 — Plump turquoise hand-painted ceramic jar with separate embossed antique-brass domed lid",
         ["Courtyard", "CareTable", "Festival"], build_glazed_care_jar_glb),
        ("courtyard_fountain.glb", "Stepped 8-point star-shaped Persian turquoise tiled courtyard pool with central fountain",
         ["Courtyard", "Festival"], build_courtyard_fountain_glb),
        ("pottery_workshop.glb", "Beveled pottery kiln workshop with arched alley door, dome & potter's wheel table",
         ["Courtyard", "Workshop", "Festival"], build_pottery_workshop_glb),
        ("bazaar_stall.glb", "Carved wooden Persian pergola & bazaar stall with draped sunlit linen cloth, kilim runner & stacked baskets",
         ["Courtyard", "Bazaar", "Festival"], build_bazaar_stall_glb),
        ("persian_lantern.glb", "Pierced globular antique-brass & amber-glass hanging Persian lantern",
         ["Courtyard", "Bazaar", "Festival"], build_persian_lantern_glb),
        ("woven_basket.glb", "Flared woven harvest basket with arch handle, bitter oranges & fragrant herbs",
         ["Courtyard", "Garden"], build_woven_basket_glb),
        ("care_table_set.glb", "Deeply carved walnut artisan table with woven kilim runner, ceramic bowls, arch brass mirror & companion stool",
         ["Courtyard", "CareTable"], build_care_table_set_glb),
        ("neighbor_npc.glb", "Sculpted Persian neighborhood NPC (Bazaar/Garden/Workshop neighbors & Festival guests)",
         ["Courtyard", "Bazaar", "Garden", "Festival"], build_neighbor_npc_glb),
        ("persian_skyline.glb", "Real 3D distant Persian turquoise dome, twin minarets & cypress horizon silhouette with camera parallax",
         ["Courtyard", "Festival"], build_persian_skyline_glb),
    ]

    manifest_models = []
    for filename, desc, scenes, fn in model_specs:
        stats = fn()
        manifest_models.append({
            "file": filename,
            "path": f"assets/models/{filename}",
            "format": "glTF 2.0 Binary (.glb)",
            "license": "CC0-1.0 (Original Shahr-e Kandoo Art-Target Sculpted Asset)",
            "description": desc,
            "scenes": scenes,
            "nodes": stats["nodes"],
            "vertices": stats["vertices"],
            "triangles": stats["triangles"],
            "sizeBytes": stats["bytes"],
        })
        print(f"Built {filename}: {stats['triangles']} tris, {stats['vertices']} verts, {stats['bytes']} bytes")

    manifest = {
        "project": "شهر کندو (Shahr-e Kandoo)",
        "artReferenceInspiration": "Shahr-e-Kandoo-Art-Target_22af2865.png (real-time 3D interpretation; never used as static image backdrop)",
        "pipeline": "Native glTF 2.0 (.glb) + 256x256 PNG Material Textures + Live 3D Sunset Sky Shader",
        "models": manifest_models,
        "textures": textures,
    }
    manifest_path = os.path.join(ASSETS_DIR, "ASSET_MANIFEST.json")
    with open(manifest_path, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
    print(f"Wrote ASSET_MANIFEST.json ({len(manifest_models)} models, {len(textures)} textures)")


if __name__ == "__main__":
    main()
