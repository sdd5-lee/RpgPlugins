"""맵을 게임에 넣기 전에 그림으로 확인하는 도구. 클라이언트 jar에서 푼 모델과 텍스처(MC_ASSETS)를 읽는다."""
import json, math, os
import numpy as np
from numba import njit, prange
from PIL import Image
from vox import PAL, parse, B, BLOCKS

ASSETS = os.environ.get("MC_ASSETS", "/tmp/client/x/assets/minecraft")
FACES = ["down", "up", "north", "south", "west", "east"]
TINT = {}
for _n in ("grass_block", "short_grass", "fern", "tall_grass", "large_fern", "bush", "pink_petals", "wildflowers"): TINT[_n] = 1
for _n in ("oak_leaves", "jungle_leaves", "acacia_leaves", "dark_oak_leaves", "mangrove_leaves", "vine"): TINT[_n] = 2
TINT.update(water=3, spruce_leaves=4, birch_leaves=5, lily_pad=6, leaf_litter=7)
FIXED = {4: (0x61, 0x99, 0x61), 5: (0x80, 0xA7, 0x55), 6: (0x20, 0x80, 0x30), 7: (0xA3, 0x75, 0x46)}
_models, _tex, _atlas = {}, {}, []


def _json(p):
    p = p.replace("minecraft:", "")
    with open(os.path.join(ASSETS, p)) as f: return json.load(f)


def _texture(name):
    name = name.replace("minecraft:", "")
    if name not in _tex:
        try:
            im = np.array(Image.open(os.path.join(ASSETS, "textures", name + ".png")).convert("RGBA"))[:16, :16]
            if im.shape[:2] != (16, 16): im = np.array(Image.fromarray(im).resize((16, 16), 0))
        except FileNotFoundError:
            im = np.full((16, 16, 4), (200, 60, 200, 255), np.uint8)
        _tex[name] = len(_atlas)
        _atlas.append(im)
    return _tex[name]


def _model(name):
    name = name.replace("minecraft:", "")
    if name in _models: return _models[name]
    j = _json(f"models/{name}.json")
    tex, el = {}, None
    if "parent" in j and not j["parent"].endswith("builtin/generated"):
        try:
            tex, el = _model(j["parent"])
            tex = dict(tex)
        except FileNotFoundError: pass
    for k, v in j.get("textures", {}).items(): tex[k] = v["sprite"] if isinstance(v, dict) else v
    if "elements" in j: el = j["elements"]
    _models[name] = (tex, el)
    return _models[name]


def _pick(when, props):
    if "OR" in when: return any(_pick(w, props) for w in when["OR"])
    if "AND" in when: return all(_pick(w, props) for w in when["AND"])
    return all(props.get(k) in str(v).lower().split("|") for k, v in when.items())


def _instances(state):
    name, props = parse(state)
    j = _json(f"blockstates/{name}.json")
    out = []
    if "variants" in j:
        for key, v in j["variants"].items():
            if all(props.get(p.split("=")[0]) == p.split("=")[1] for p in key.split(",") if p):
                out.append(v[0] if isinstance(v, list) else v)
                break
    else:
        for part in j["multipart"]:
            if "when" not in part or _pick(part["when"], props):
                a = part["apply"]
                out.append(a[0] if isinstance(a, list) else a)
    return out


# 모델이 없는 블록(상자, 깃발 등)은 비슷한 상자로 그린다
def _special(name, props):
    if "chest" in name: return [([1, 0, 1], [15, 14, 15], "block/spruce_planks")]
    if name.endswith("banner"):
        c = name.replace("_wall_banner", "").replace("_banner", "")
        if "wall" in name:
            f = props["facing"]
            return [({"north": [1, -14, 14], "south": [1, -14, 0], "west": [14, -14, 1], "east": [0, -14, 1]}[f],
                     {"north": [15, 14, 16], "south": [15, 14, 2], "west": [16, 14, 15], "east": [2, 14, 15]}[f], f"block/{c}_wool")]
        return [([1, 3, 7], [15, 30, 8], f"block/{c}_wool"), ([7, 0, 8], [9, 30, 10], "block/spruce_planks")]
    if name.endswith("_bed"): return [([0, 0, 0], [16, 9, 16], f"block/{name[:-4]}_wool")]
    if "skull" in name or "head" in name: return [([4, 0, 4], [12, 8, 12], "block/bone_block_side")]
    if "sign" in name:
        t = "block/" + name.split("_sign")[0].replace("_wall", "").replace("_hanging", "") + "_planks"
        return [([1, 4, 7], [15, 13, 9], t), ([7, 0, 7], [9, 4, 9], t)]
    if name in ("end_portal", "end_gateway"): return [([0, 0, 0], [16, 12, 16], "block/black_concrete")]
    if name == "decorated_pot": return [([1, 0, 1], [15, 16, 15], "block/terracotta")]
    if name == "conduit": return [([5, 5, 5], [11, 11, 11], "block/prismarine")]
    if "copper_golem" in name: return [([4, 0, 4], [12, 14, 12], "block/copper_block")]
    if "shulker" in name: return [([0, 0, 0], [16, 16, 16], "block/purple_wool")]
    return None


def compile_palette():
    st, inst, el = [], [], dict(a=[], b=[], ax=[], ang=[], org=[], tex=[], uv=[], tint=[], rot=[])

    def add(e, tex, tint):
        a, b = e["from"], e["to"]
        el["a"].append(a); el["b"].append(b)
        r = e.get("rotation")
        if r and "axis" in r and r.get("angle"):
            el["ax"].append("xyz".index(r["axis"])); el["ang"].append(math.radians(r["angle"])); el["org"].append(r["origin"])
        else: el["ax"].append(-1); el["ang"].append(0.0); el["org"].append([8, 8, 8])
        T, U, C, R = [], [], [], []
        dflt = {"down": (a[0], 16 - b[2], b[0], 16 - a[2]), "up": (a[0], a[2], b[0], b[2]), "north": (16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]),
                "south": (a[0], 16 - b[1], b[0], 16 - a[1]), "west": (a[2], 16 - b[1], b[2], 16 - a[1]), "east": (16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1])}
        for f in FACES:
            q = e.get("faces", {}).get(f)
            if q is None: T.append(-1); U.append((0, 0, 1, 1)); C.append(0); R.append(0); continue
            t = q["texture"]
            for _ in range(9):
                if not t.startswith("#"): break
                t = tex.get(t[1:], "block/stone")
            T.append(_texture(t)); U.append(q.get("uv", dflt[f])); C.append(tint if "tintindex" in q or tint in (3, 6) else 0); R.append(q.get("rotation", 0) // 90)
        el["tex"].append(T); el["uv"].append(U); el["tint"].append(C); el["rot"].append(R)

    whole = {f: {"texture": "#t"} for f in FACES}
    for s in PAL:
        name, props = parse(s)
        first = len(inst)
        if name in ("air", "cave_air", "barrier", "light", "structure_void"): st.append((first, 0)); continue
        tint = TINT.get(name, 0)
        sp = _special(name, props)
        if name in ("water", "lava"):
            h = 14 if props.get("level", "0") == "0" else 16
            sp = [([0, 0, 0], [16, h, 16], f"block/{name}_still")]
        if sp:
            i0 = len(el["a"])
            for a, b, t in sp: add({"from": a, "to": b, "faces": whole}, {"t": t}, tint)
            inst.append((i0, len(el["a"]), 0, 0))
        else:
            for v in _instances(s):
                tex, e = _model(v["model"])
                if not e: continue
                i0 = len(el["a"])
                for q in e: add(q, tex, tint)
                inst.append((i0, len(el["a"]), v.get("x", 0) // 90, v.get("y", 0) // 90))
        st.append((first, len(inst) - first))
    M = dict(st=np.array(st, np.int32), inst=np.array(inst, np.int32).reshape(-1, 4), a=np.array(el["a"], np.float64) / 16, b=np.array(el["b"], np.float64) / 16,
             ax=np.array(el["ax"], np.int32), ang=np.array(el["ang"], np.float64), org=np.array(el["org"], np.float64) / 16,
             tex=np.array(el["tex"], np.int32), uv=np.array(el["uv"], np.float64), tint=np.array(el["tint"], np.int32), rot=np.array(el["rot"], np.int32),
             atlas=np.array(_atlas, np.uint8))
    full = np.zeros(len(PAL), np.bool_); opaque = np.zeros(len(PAL), np.bool_)
    for i, (f, n) in enumerate(st):
        for k in range(f, f + n):
            for e in range(inst[k][0], inst[k][1]):
                if el["a"][e] == [0, 0, 0] and el["b"][e] == [16, 16, 16]: full[i] = True
        if full[i]:
            e = inst[f][0]
            opaque[i] = all(t >= 0 and M["atlas"][t][..., 3].min() > 250 for t in el["tex"][e])
    M["full"], M["opaque"] = full, opaque
    M["emit"] = np.array([emission(s) for s in PAL], np.uint8)
    return M


EMIT = dict(glowstone=15, sea_lantern=15, shroomlight=15, lantern=15, soul_lantern=10, torch=14, wall_torch=14, soul_torch=10, soul_wall_torch=10, jack_o_lantern=15,
            lava=15, fire=15, soul_fire=10, end_rod=14, magma_block=3, crying_obsidian=10, glow_lichen=7, amethyst_cluster=5, large_amethyst_bud=4, beacon=15, conduit=15,
            ochre_froglight=15, verdant_froglight=15, pearlescent_froglight=15, enchanting_table=7, brewing_stand=1, end_gateway=15, end_portal=15, open_eyeblossom=0, sculk_catalyst=6,
            copper_lantern=15, copper_torch=14, copper_wall_torch=14, firefly_bush=2, respawn_anchor=0)


def emission(s):
    name, p = parse(s)
    if name.startswith("waxed_") : name = name[6:]
    if p.get("lit") == "false": return 0
    if name in ("campfire", "furnace", "blast_furnace", "smoker"): return 15 if name == "campfire" else 13 if p.get("lit") == "true" else 0
    if name == "soul_campfire": return 10
    if name == "redstone_lamp": return 15
    if name.endswith("candle"): return 3 * int(p["candles"]) if p.get("lit") == "true" else 0
    if name in ("cave_vines", "cave_vines_plant"): return 14 if p.get("berries") == "true" else 0
    if name == "sea_pickle": return 3 + 3 * int(p["pickles"]) if p.get("waterlogged") == "true" else 0
    if name == "light": return int(p["level"])
    if name.endswith("copper_bulb"): return 15 if p.get("lit") == "true" else 0
    if name.endswith("copper_lantern"): return 15
    if name == "respawn_anchor": return [0, 3, 7, 11, 15][int(p["charges"])]
    return EMIT.get(name, 0)


def dims_light():
    """막지는 않지만 빛을 1씩 줄이는 블록."""
    return np.array([p[0].endswith("leaves") or p[0] in ("water", "lava", "ice", "frosted_ice", "slime_block", "honey_block", "cobweb", "bubble_column", "chorus_plant") or p[1].get("waterlogged") == "true"
                     for p in map(parse, PAL)])


@njit(cache=True)
def _light(b, opaque, clear, emit, has_sky):
    """하늘빛과 블록 빛. clear가 아닌 블록(잎, 물, 얼음)을 지나면 하늘빛도 한 칸에 1씩 줄어든다."""
    ny, nz, nx = b.shape
    out = np.zeros((2, ny, nz, nx), np.uint8)
    off = np.array([nz * nx, -nz * nx, nx, -nx, 1, -1], np.int64)
    flat = b.ravel()
    for kind in range(2):
        L = out[kind].ravel()
        if kind == 0 and not has_sky: continue
        cap = 1 << 20
        cur = np.empty(cap, np.int64); nc = 0
        lists = 15
        if kind == 0:
            top = np.zeros((nz, nx), np.int32)
            for z in range(nz):
                for x in range(nx):
                    y = ny - 1
                    while y >= 0 and clear[b[y, z, x]]:
                        out[0, y, z, x] = 15
                        y -= 1
                    top[z, x] = y + 1
            for z in range(1, nz - 1):
                for x in range(1, nx - 1):
                    m = max(top[z - 1, x], top[z + 1, x], top[z, x - 1], top[z, x + 1])
                    for y in range(top[z, x], min(max(m, top[z, x] + 1), ny)):
                        if nc == cur.size: cur = np.concatenate((cur, np.empty(cur.size, np.int64)))
                        cur[nc] = (y * nz + z) * nx + x; nc += 1
        for lev in range(15, 0, -1):
            if kind == 1:
                for i in range(flat.size):
                    if emit[flat[i]] == lev and L[i] < lev:
                        L[i] = lev
                        if nc == cur.size: cur = np.concatenate((cur, np.empty(cur.size, np.int64)))
                        cur[nc] = i; nc += 1
            new = np.empty(max(1024, nc * 2), np.int64); nn = 0
            for q in range(nc):
                i = cur[q]
                x = i % nx; z = (i // nx) % nz
                if x == 0 or x == nx - 1 or z == 0 or z == nz - 1: continue
                for o in off:
                    j = i + o
                    if j < 0 or j >= flat.size: continue
                    if L[j] < lev - 1 and not opaque[flat[j]]:
                        L[j] = lev - 1
                        if nn == new.size: new = np.concatenate((new, np.empty(new.size, np.int64)))
                        new[nn] = j; nn += 1
            cur = new; nc = nn
    return out


@njit(cache=True, inline="always")
def _rotinv(px, py, pz, xr, yr):
    # 세계 -> 모델. 가운데를 기준으로 돌린다
    for _ in range(yr): px, pz = pz, -px
    for _ in range(xr): py, pz = pz, -py
    return px, py, pz


@njit(cache=True, inline="always")
def _rotfwd(px, py, pz, xr, yr):
    for _ in range(xr): py, pz = -pz, py
    for _ in range(yr): px, pz = -pz, px
    return px, py, pz


@njit(cache=True)
def _hit(s, ox, oy, oz, dx, dy, dz, st, inst, A, Bb, ax, ang, org, tex, uv, tint, rot, atlas):
    """한 칸 안에서 가장 가까운 면. (t, r, g, b, a, tint, nx, ny, nz)"""
    best = 1e9; R = G = Bl = Al = 0.0; tn = 0; N = (0.0, 1.0, 0.0)
    f, n = st[s]
    for k in range(f, f + n):
        e0, e1, xr, yr = inst[k]
        px, py, pz = _rotinv(ox - .5, oy - .5, oz - .5, xr, yr)
        qx, qy, qz = _rotinv(dx, dy, dz, xr, yr)
        px += .5; py += .5; pz += .5
        for e in range(e0, e1):
            ux, uy, uz, vx, vy, vz = px, py, pz, qx, qy, qz
            if ax[e] >= 0:
                c, sn = math.cos(-ang[e]), math.sin(-ang[e])
                a0, a1, a2 = ux - org[e, 0], uy - org[e, 1], uz - org[e, 2]
                if ax[e] == 0: a1, a2 = a1 * c - a2 * sn, a1 * sn + a2 * c; vy, vz = vy * c - vz * sn, vy * sn + vz * c
                elif ax[e] == 1: a0, a2 = a0 * c + a2 * sn, -a0 * sn + a2 * c; vx, vz = vx * c + vz * sn, -vx * sn + vz * c
                else: a0, a1 = a0 * c - a1 * sn, a0 * sn + a1 * c; vx, vy = vx * c - vy * sn, vx * sn + vy * c
                ux, uy, uz = a0 + org[e, 0], a1 + org[e, 1], a2 + org[e, 2]
            O = (ux, uy, uz); D = (vx, vy, vz)
            for face in range(6):
                T = tex[e, face]
                if T < 0: continue
                axis = 1 if face < 2 else 2 if face < 4 else 0
                if abs(D[axis]) < 1e-9: continue
                plane = Bb[e, axis] if face in (1, 3, 5) else A[e, axis]
                t = (plane - O[axis]) / D[axis]
                if t < -6e-3 or t >= best: continue
                x, y, z = O[0] + t * D[0], O[1] + t * D[1], O[2] + t * D[2]
                eps = 1e-4
                if axis != 0 and (x < A[e, 0] - eps or x > Bb[e, 0] + eps): continue
                if axis != 1 and (y < A[e, 1] - eps or y > Bb[e, 1] + eps): continue
                if axis != 2 and (z < A[e, 2] - eps or z > Bb[e, 2] + eps): continue
                back = (D[axis] > 0) == (face in (1, 3, 5))
                if back and (A[e, axis] != Bb[e, axis]): continue
                wx, wy, wz = max(1e-6, Bb[e, 0] - A[e, 0]), max(1e-6, Bb[e, 1] - A[e, 1]), max(1e-6, Bb[e, 2] - A[e, 2])
                fx, fy, fz = (x - A[e, 0]) / wx, (y - A[e, 1]) / wy, (z - A[e, 2]) / wz
                if face == 0: u, v = fx, 1 - fz
                elif face == 1: u, v = fx, fz
                elif face == 2: u, v = 1 - fx, 1 - fy
                elif face == 3: u, v = fx, 1 - fy
                elif face == 4: u, v = fz, 1 - fy
                else: u, v = 1 - fz, 1 - fy
                for _ in range(rot[e, face]): u, v = v, 1 - u
                U = uv[e, face, 0] + (uv[e, face, 2] - uv[e, face, 0]) * u
                V = uv[e, face, 1] + (uv[e, face, 3] - uv[e, face, 1]) * v
                c = atlas[T, min(15, max(0, int(V))), min(15, max(0, int(U)))]
                if c[3] < 25: continue
                best = t; R, G, Bl, Al = c[0] / 255, c[1] / 255, c[2] / 255, c[3] / 255; tn = tint[e, face]
                sg = 1.0 if face in (1, 3, 5) else -1.0
                if ax[e] >= 0: N = (0.0, 1.0, 0.0)
                else: N = _rotfwd(sg if axis == 0 else 0.0, sg if axis == 1 else 0.0, sg if axis == 2 else 0.0, xr, yr)
    return best, R, G, Bl, Al, tn, N


@njit(cache=True)
def _occ(b, s):
    ny, nz, nx = b.shape
    o = np.zeros((ny // s + 1, nz // s + 1, nx // s + 1), np.bool_)
    for y in range(ny):
        for z in range(nz):
            for x in range(nx):
                if b[y, z, x]: o[y // s, z // s, x // s] = True
    return o


@njit(parallel=True, cache=True, fastmath=True)
def _trace(b, occ, light, biome, colors, W, H, pos, fwd, right, up, fov, ortho, sun, sunc, amb, blockc, skyt, skyb, fogc, fog, maxd,
           st, inst, A, Bb, ax, ang, org, tex, uv, tint, rot, atlas, full, opaque, leaf, fixed, cut):
    ny, nz, nx = b.shape
    img = np.zeros((H, W, 3), np.float32)
    tanf = math.tan(fov / 2)
    for j in prange(H):
        for i in range(W):
            sx, sy = (2 * (i + .5) / W - 1), (1 - 2 * (j + .5) / H) * H / W
            if ortho > 0:
                p = pos + right * (sx * ortho) + up * (sy * ortho); d = fwd.copy()
            else:
                p = pos.copy(); d = fwd + right * (sx * tanf) + up * (sy * tanf); d /= math.sqrt((d * d).sum())
            for k in range(3):
                if abs(d[k]) < 1e-7: d[k] = 1e-7
            t = 0.0
            # 캔버스 안으로 들어간다
            t0 = 0.0; t1 = maxd
            dims = (nx, min(ny, cut), nz)
            for k in range(3):
                a = (0 - p[k]) / d[k]; c = (dims[k] - p[k]) / d[k]
                if a > c: a, c = c, a
                t0 = max(t0, a); t1 = min(t1, c)
            cr = cg = cb = 0.0; trans = 1.0
            t = t0 + 1e-4; last = 0; dist = maxd
            while t < t1 and trans > 0.03:
                x, y, z = p[0] + t * d[0], p[1] + t * d[1], p[2] + t * d[2]
                ix, iy, iz = int(math.floor(x)), int(math.floor(y)), int(math.floor(z))
                if ix < 0 or iy < 0 or iz < 0 or ix >= nx or iy >= dims[1] or iz >= nz: break
                s = 1
                if not occ[iy >> 3, iz >> 3, ix >> 3]: s = 8
                bx, by, bz = ix // s * s, iy // s * s, iz // s * s
                te = min(((bx + s if d[0] > 0 else bx) - x) / d[0], ((by + s if d[1] > 0 else by) - y) / d[1], ((bz + s if d[2] > 0 else bz) - z) / d[2])
                if s == 1:
                    v = b[iy, iz, ix]
                    if v and not (v == last and not opaque[v] and not leaf[v]):
                        h, R, G, Bl, Al, tn, N = _hit(v, x - ix, y - iy, z - iz, d[0], d[1], d[2], st, inst, A, Bb, ax, ang, org, tex, uv, tint, rot, atlas)
                        if h <= te + 2e-3:
                            hx, hy, hz = x + h * d[0], y + h * d[1], z + h * d[2]
                            if tn:
                                if tn <= 3: c = colors[biome[min(iy // 4, biome.shape[0] - 1), iz // 4, ix // 4], tn - 1]
                                else: c = fixed[tn]
                                R *= c[0]; G *= c[1]; Bl *= c[2]
                            if Al > 0.9: Al = 1.0
                            # 빛은 면 바로 앞 칸에서 읽는다
                            lx, ly, lz = int(math.floor(hx + N[0] * .51)), int(math.floor(hy + N[1] * .51)), int(math.floor(hz + N[2] * .51))
                            if not full[v]: lx, ly, lz = ix, iy, iz
                            lx = min(max(lx, 0), nx - 1); ly = min(max(ly, 0), ny - 1); lz = min(max(lz, 0), nz - 1)
                            sk, bl = light[0, ly, lz, lx] / 15.0, light[1, ly, lz, lx] / 15.0
                            ao = 1.0
                            if full[v]:
                                # 모서리 그늘
                                cnt = 0.0
                                if N[1] != 0: fa, fb = hx - math.floor(hx) - .5, hz - math.floor(hz) - .5
                                elif N[0] != 0: fa, fb = hy - math.floor(hy) - .5, hz - math.floor(hz) - .5
                                else: fa, fb = hx - math.floor(hx) - .5, hy - math.floor(hy) - .5
                                for da in range(-1, 2):
                                    for db in range(-1, 2):
                                        if da == 0 and db == 0: continue
                                        w = max(0.0, 1 - abs(da - fa)) if da else 1 - 0.0
                                        w2 = max(0.0, 1 - abs(db - fb)) if db else 1 - 0.0
                                        if N[1] != 0: qx, qy, qz = lx + da, ly, lz + db
                                        elif N[0] != 0: qx, qy, qz = lx, ly + da, lz + db
                                        else: qx, qy, qz = lx + da, ly + db, lz
                                        if 0 <= qx < nx and 0 <= qy < ny and 0 <= qz < nz and full[b[qy, qz, qx]]:
                                            cnt += w * w2 * (0.55 if da == 0 or db == 0 else 0.4)
                                ao = max(0.35, 1 - 0.55 * cnt)
                            nl = max(0.0, N[0] * sun[0] + N[1] * sun[1] + N[2] * sun[2])
                            face = 1.0 if N[1] > .5 else .55 if N[1] < -.5 else .82 if abs(N[2]) > .5 else .68
                            sh = 0.0
                            if nl > 0 and sk > 0.2 and sunc[0] + sunc[1] + sunc[2] > 0:
                                sh = 1.0
                                qx, qy, qz = hx + N[0] * .02 + sun[0] * .02, hy + N[1] * .02 + sun[1] * .02, hz + N[2] * .02 + sun[2] * .02
                                tt = 0.0
                                while tt < 260:
                                    X, Y, Z = qx + tt * sun[0], qy + tt * sun[1], qz + tt * sun[2]
                                    kx, ky, kz = int(math.floor(X)), int(math.floor(Y)), int(math.floor(Z))
                                    if kx < 0 or ky < 0 or kz < 0 or kx >= nx or ky >= ny or kz >= nz: break
                                    s2 = 1 if occ[ky >> 3, kz >> 3, kx >> 3] else 8
                                    if s2 == 1:
                                        q = b[ky, kz, kx]
                                        if q and (opaque[q] or leaf[q]) and not (kx == ix and ky == iy and kz == iz): sh = 0.0; break
                                    ex, ey, ez = kx // s2 * s2, ky // s2 * s2, kz // s2 * s2
                                    tt += max(1e-3, min(((ex + s2 if sun[0] > 0 else ex) - X) / sun[0], ((ey + s2 if sun[1] > 0 else ey) - Y) / sun[1], ((ez + s2 if sun[2] > 0 else ez) - Z) / sun[2])) + 1e-3
                            bk = bl ** 1.6 * 1.25
                            Lr = face * ao * (max(amb[0] * (.15 + .85 * sk), amb[3]) + bk * blockc[0]) + sh * nl * sunc[0]
                            Lg = face * ao * (max(amb[1] * (.15 + .85 * sk), amb[4]) + bk * blockc[1]) + sh * nl * sunc[1]
                            Lb = face * ao * (max(amb[2] * (.15 + .85 * sk), amb[5]) + bk * blockc[2]) + sh * nl * sunc[2]
                            D = t + h
                            F = 1 - math.exp(-(D * fog) ** 1.5) if ortho == 0 else 0.0
                            w = trans * Al
                            cr += w * (R * Lr * (1 - F) + fogc[0] * F); cg += w * (G * Lg * (1 - F) + fogc[1] * F); cb += w * (Bl * Lb * (1 - F) + fogc[2] * F)
                            trans *= 1 - Al
                    last = v
                else: last = 0
                t += max(te, 0) + 1e-3
            if trans > 0.03:
                g = min(1.0, max(0.0, d[1] * 1.6)) ** .6
                cr += trans * (skyb[0] * (1 - g) + skyt[0] * g); cg += trans * (skyb[1] * (1 - g) + skyt[1] * g); cb += trans * (skyb[2] * (1 - g) + skyt[2] * g)
            img[j, i, 0] = cr; img[j, i, 1] = cg; img[j, i, 2] = cb
    return img


def hexc(s): return tuple(int(s.lstrip("#")[i:i + 2], 16) / 255 for i in (0, 2, 4))


class Camera:
    """세계 하나를 그린다. look은 biomes.py의 분위기 값을 쓴다."""

    def __init__(self, w, looks):
        self.w, self.M = w, compile_palette()
        M = self.M
        self.light = _light(w.b, M["opaque"], ~M["opaque"] & ~dims_light(), M["emit"], looks[0].get("sky", True))
        self.occ = _occ(w.b, 8)
        self.leaf = np.array(["leaves" in p for p in PAL])
        self.colors = np.array([[hexc(l["grass"]), hexc(l["foliage"]), hexc(l["water"])] for l in looks], np.float64)
        self.look = looks[0]
        self.fixed = np.zeros((8, 3))
        for k, v in FIXED.items(): self.fixed[k] = np.array(v) / 255

    def shot(self, path, pos, target, size=(960, 540), fov=70, ortho=0, fog=None, aa=1, cut=9999, look=None, gain=1.0):
        l = dict(self.look, **(look or {})); w = self.w; M = self.M
        o = np.array([w.half, -w.ymin, w.half], float)
        p, q = np.array(pos, float) + o, np.array(target, float) + o
        f = q - p; f /= np.linalg.norm(f)
        r = np.cross(f, [0, 1, 0]) if abs(f[1]) < .999 else np.array([1.0, 0, 0]); r /= np.linalg.norm(r)
        u = np.cross(r, f)
        sun = np.array(l.get("sun", (-.45, .75, .48)), float); sun /= np.linalg.norm(sun)
        W, H = size[0] * aa, size[1] * aa
        a = lambda k, d: np.array(l.get(k, d), float)
        img = _trace(w.b, self.occ, self.light, w.biome, self.colors, W, H, p, f, r, u, math.radians(fov), float(ortho), sun, a("sunc", (.62, .58, .5)), np.concatenate([a("amb", (.5, .54, .62)), np.array(hexc(l.get("dark", "#0a0a0a"))) * 1.15]),
                     a("blockc", (1.0, .8, .55)), np.array(hexc(l["sky_color"])), np.array(hexc(l["fog_color"])), np.array(hexc(l["fog_color"])), fog if fog is not None else l.get("fog", 1 / 420), 1600.0,
                     M["st"], M["inst"], M["a"], M["b"], M["ax"], M["ang"], M["org"], M["tex"], M["uv"], M["tint"], M["rot"], M["atlas"], M["full"], M["opaque"], self.leaf, self.fixed, cut - w.ymin if cut < 9999 else 9999)
        if aa > 1: img = img.reshape(size[1], aa, size[0], aa, 3).mean((1, 3))
        im = Image.fromarray((np.clip(img * gain, 0, 1) ** .92 * 255).astype(np.uint8))
        im.save(path)
        return im

    def map(self, path, size=1024, cut=9999, look=None, gain=1.0):
        return self.shot(path, (0, self.w.ymax + 5, 0.001), (0, 0, 0), (size, size), ortho=self.w.half, cut=cut, look=look, gain=gain)
