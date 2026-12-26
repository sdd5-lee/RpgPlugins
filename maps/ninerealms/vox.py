"""블록을 쌓는 캔버스. 좌표는 게임과 같다(북쪽이 -z, 동쪽이 +x). 세계의 가운데가 0, 0이다."""
import json, math, os
import numpy as np
from numba import njit, prange

HERE = os.path.dirname(os.path.abspath(__file__))
BLOCKS = json.load(open(os.path.join(HERE, "data/blocks.json")))
PAL = ["air"]            # 번호 -> 상태
_IDS = {"air": 0}        # 적은 그대로의 글자 -> 번호
RNG = np.random.default_rng(1)

DIRS = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}
RING = ["north", "east", "south", "west"]


def parse(state):
    if "[" not in state: return state, {}
    name, rest = state[:-1].split("[", 1)
    return name, dict(p.split("=") for p in rest.split(",")) if rest else {}


def canon(state):
    """이름과 속성이 맞는지 확인하고, 모든 속성을 적은 상태로 바꾼다."""
    name, props = parse(state)
    if name not in BLOCKS: raise ValueError("없는 블록: " + state)
    default, allowed = BLOCKS[name]
    full = dict(default)
    if "leaves" in name: full["persistent"] = "true"
    for k, v in props.items():
        if k not in allowed or v not in allowed[k]: raise ValueError("없는 속성: " + state)
        full[k] = v
    return name + ("[" + ",".join(f"{k}={full[k]}" for k in sorted(full)) + "]" if full else "")


def B(state):
    i = _IDS.get(state)
    if i is None:
        c = canon(state)
        i = _IDS.get(c)
        if i is None:
            i = len(PAL)
            PAL.append(c)
            _IDS[c] = i
        _IDS[state] = i
    return i


class Mix:
    """여러 블록을 섞는다. Mix("stone", 5, "andesite", 2)"""

    def __init__(self, *a):
        self.names = a[0::2]
        w = np.array(a[1::2], float)
        self.cum = np.cumsum(w / w.sum())

    def pick(self, n):
        ids = np.array([B(s) for s in self.names], np.uint16)
        return ids[np.minimum(np.searchsorted(self.cum, RNG.random(n)), len(ids) - 1)]

    def one(self):
        return self.names[min(int(np.searchsorted(self.cum, RNG.random())), len(self.names) - 1)]


def one(block):
    return block.one() if isinstance(block, Mix) else block


def part(name, suffix):
    """같은 재료의 반 블록, 계단, 담장 이름. part("deepslate_tiles", "slab") -> deepslate_tile_slab"""
    for a in (name, name[:-1] if name.endswith("s") else name, name.replace("_planks", ""), name.replace("_block", ""), name.replace("_pillar", "")):
        if f"{a}_{suffix}" in BLOCKS: return f"{a}_{suffix}"
    raise ValueError(f"{name}의 {suffix}가 없다")


def turn(state, k):
    """상태를 위에서 보아 시계 방향으로 k번 90도 돌린다."""
    k %= 4
    if k == 0 or "[" not in state: return state
    name, p = parse(state)
    q = {}
    for key, v in p.items():
        if key == "facing" and v in RING: v = RING[(RING.index(v) + k) % 4]
        elif key == "axis" and k % 2 and v in "xz": v = "z" if v == "x" else "x"
        elif key == "rotation": v = str((int(v) + 4 * k) % 16)
        elif key == "orientation" and v.split("_")[0] in RING:
            a = v.split("_")
            v = "_".join([RING[(RING.index(a[0]) + k) % 4]] + a[1:])
        if key in RING: key = RING[(RING.index(key) + k) % 4]
        q[key] = v
    return name + "[" + ",".join(f"{a}={b}" for a, b in q.items()) + "]"


# ---------------------------------------------------------------- 노이즈

@njit(cache=True)
def _hash(ix, iy, iz, seed):
    h = (ix * 374761393 + iy * 668265263 + iz * 2147483647 + seed * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 16)) * 2246822519) & 0xFFFFFFFF
    return h ^ (h >> 13)


@njit(cache=True)
def _grad3(h, x, y, z):
    h &= 15
    u = x if h < 8 else y
    v = y if h < 4 else (x if h == 12 or h == 14 else z)
    return (u if h & 1 == 0 else -u) + (v if h & 2 == 0 else -v)


@njit(cache=True)
def perlin(x, y, z, seed):
    fx, fy, fz = math.floor(x), math.floor(y), math.floor(z)
    ix, iy, iz = int(fx), int(fy), int(fz)
    x -= fx; y -= fy; z -= fz
    u = x * x * x * (x * (x * 6 - 15) + 10)
    v = y * y * y * (y * (y * 6 - 15) + 10)
    w = z * z * z * (z * (z * 6 - 15) + 10)
    r = 0.0
    for dz in range(2):
        for dy in range(2):
            for dx in range(2):
                g = _grad3(_hash(ix + dx, iy + dy, iz + dz, seed), x - dx, y - dy, z - dz)
                r += g * (u if dx else 1 - u) * (v if dy else 1 - v) * (w if dz else 1 - w)
    return r


@njit(cache=True)
def fbm(x, y, z, seed, octaves, ridged):
    s = 0.0; a = 1.0; t = 0.0
    for o in range(octaves):
        n = perlin(x, y, z, seed + o * 17)
        if ridged: n = 1 - 2 * abs(n)
        s += a * n; t += a
        a *= 0.5; x *= 2.03; y *= 2.03; z *= 2.03
    return s / t


@njit(parallel=True, cache=True)
def _noise2(n, scale, octaves, seed, ridged, wx, wz):
    out = np.empty((n, n), np.float32)
    for j in prange(n):
        for i in range(n):
            out[j, i] = fbm((i - n / 2 + wx[j, i]) / scale, 0.37, (j - n / 2 + wz[j, i]) / scale, seed, octaves, ridged)
    return out


def noise2(n, scale, octaves=4, seed=0, ridged=False, warp=None):
    z = np.zeros((n, n), np.float32)
    wx, wz = warp if warp else (z, z)
    return _noise2(n, scale, octaves, seed, ridged, wx, wz) * (1.0 if ridged else 1.6)


@njit(parallel=True, cache=True)
def _noise3(x0, y0, z0, ny, nz, nx, sx, sy, sz, octaves, seed, ridged):
    out = np.empty((ny, nz, nx), np.float32)
    for y in prange(ny):
        for z in range(nz):
            for x in range(nx):
                out[y, z, x] = fbm((x0 + x) / sx, (y0 + y) / sy, (z0 + z) / sz, seed, octaves, ridged)
    return out


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def lerp(a, b, t): return a + (b - a) * t


# ---------------------------------------------------------------- 캔버스

@njit(parallel=True, cache=True)
def _columns(b, H, W0, W1, top, sub, deep, depth, ymin, amp, wx, wz, floor):
    """높이 지도로 땅을 채운다. 비탈에서는 노이즈로 옆을 밀어 튀어나온 바위를 만든다."""
    ny, n, _ = b.shape
    for z in prange(n):
        for x in range(n):
            above = 0
            hm = H[z, x]
            hi = int(min(ny - 1, hm - ymin + 14))
            for yi in range(hi, -1, -1):
                y = yi + ymin
                if y < floor: break
                h = hm
                a = amp[z, x]
                if a > 0:
                    k = (y // 2) % W0.shape[0]
                    dx = W0[k, z % W0.shape[1], x % W0.shape[2]] * a
                    dz = W1[k, z % W0.shape[1], x % W0.shape[2]] * a
                    px = min(max(x + dx, 0), n - 1.001); pz = min(max(z + dz, 0), n - 1.001)
                    ix, iz = int(px), int(pz)
                    fx, fz = px - ix, pz - iz
                    h = (H[iz, ix] * (1 - fx) + H[iz, ix + 1] * fx) * (1 - fz) + (H[iz + 1, ix] * (1 - fx) + H[iz + 1, ix + 1] * fx) * fz
                if y <= h:
                    if above == 0: b[yi, z, x] = top[z, x]
                    elif above <= depth[z, x]: b[yi, z, x] = sub[z, x]
                    else: b[yi, z, x] = deep[(yi * 7 + int(wx[z, x])) % deep.shape[0], (z + yi // 3) % deep.shape[1], (x + int(wz[z, x])) % deep.shape[2]]
                    above += 1
                else:
                    above = 0


@njit(cache=True)
def _stamp(b, P, ids, x, y, z, only, keep):
    ny, nz, nx = b.shape
    for i in range(ids.size):
        a, c, d = x + P[i, 0], y + P[i, 1], z + P[i, 2]
        if 0 <= a < nx and 0 <= c < ny and 0 <= d < nz:
            if only.size == 0 or only[b[c, d, a]]: b[c, d, a] = ids[i]


@njit(parallel=True, cache=True)
def _surface(b, solid):
    ny, nz, nx = b.shape
    out = np.full((nz, nx), -1, np.int32)
    for z in prange(nz):
        for x in range(nx):
            for y in range(ny - 1, -1, -1):
                if solid[b[y, z, x]]:
                    out[z, x] = y
                    break
    return out


NOT_GROUND = ("air", "leaves", "log", "grass", "fern", "flower", "vine", "lantern", "torch", "snow[", "petals", "carpet",
              "mushroom", "wood[", "roots", "sapling", "bush", "tulip", "dandelion", "poppy", "bluet", "allium", "daisy", "lily_of", "eyeblossom", "chain", "lichen", "light[")


class World:
    def __init__(self, name, size, ymin, ymax, biome):
        self.name, self.n, self.half, self.ymin, self.ymax = name, size, size // 2, ymin, ymax
        self.b = np.zeros((ymax - ymin, size, size), np.uint16)
        self.biomes = [biome]
        self.biome = np.zeros(((ymax - ymin) // 4, size // 4, size // 4), np.uint8)
        self.entities = {}     # (x, y, z) -> 블록에 붙는 자료
        self.H = None          # 땅 높이. H[z, x]는 서 있을 수 있는 칸 바로 아래 블록의 y
        self.points = {}       # 이름 -> 좌표. 포털, 장소, 인물 자리
        self.areas = {}        # 사냥터 이름 -> 상자
        r = np.arange(size, dtype=np.float32) - self.half
        self.X, self.Z = np.meshgrid(r, r)

    # 좌표
    def dist(self, x, z): return np.hypot(self.X - x, self.Z - z)

    def noise(self, scale, octaves=4, seed=0, ridged=False, warp=None):
        return noise2(self.n, scale, octaves, seed, ridged, warp)

    def noise3(self, x0, y0, z0, x1, y1, z1, scale, octaves=3, seed=0, ridged=False):
        s = scale if isinstance(scale, tuple) else (scale,) * 3
        return _noise3(x0, y0, z0, y1 - y0 + 1, z1 - z0 + 1, x1 - x0 + 1, s[0], s[1], s[2], octaves, seed, ridged) * (1 if ridged else 1.6)

    def path_dist(self, pts):
        """꺾은선까지의 거리와, 선을 따라 0에서 1까지의 위치."""
        best = np.full((self.n, self.n), 1e9, np.float32); along = np.zeros_like(best)
        seg = [math.dist(a[:2], b[:2]) for a, b in zip(pts, pts[1:])]
        total, run = sum(seg), 0
        for (a, b), L in zip(zip(pts, pts[1:]), seg):
            dx, dz = b[0] - a[0], b[1] - a[1]
            t = np.clip(((self.X - a[0]) * dx + (self.Z - a[1]) * dz) / max(L * L, 1e-6), 0, 1)
            d = np.hypot(self.X - a[0] - t * dx, self.Z - a[1] - t * dz)
            m = d < best
            best[m] = d[m]; along[m] = ((run + t * L) / total)[m]
            run += L
        return best, along

    def g(self, x, z):
        """그 자리의 땅 높이."""
        i, j = int(round(x)) + self.half, int(round(z)) + self.half
        return int(math.floor(self.H[min(max(j, 0), self.n - 1), min(max(i, 0), self.n - 1)]))

    def get(self, x, y, z):
        i, j, k = x + self.half, z + self.half, y - self.ymin
        if 0 <= i < self.n and 0 <= j < self.n and 0 <= k < self.b.shape[0]: return PAL[self.b[k, j, i]]
        return "air"

    # 놓기
    def set(self, x, y, z, block, data=None):
        i, j, k = int(x) + self.half, int(z) + self.half, int(y) - self.ymin
        if 0 <= i < self.n and 0 <= j < self.n and 0 <= k < self.b.shape[0]:
            self.b[k, j, i] = B(one(block))
            if data is not None: self.entities[(int(x), int(y), int(z))] = data

    def put(self, x0, y0, z0, mask, block, only=None):
        """mask[y, z, x]가 참인 곳에 놓는다. only는 'air', 'solid', 또는 블록 이름들."""
        ny, nz, nx = mask.shape
        i, j, k = int(x0) + self.half, int(z0) + self.half, int(y0) - self.ymin
        a0, a1 = max(0, -k), min(ny, self.b.shape[0] - k)
        b0, b1 = max(0, -j), min(nz, self.n - j)
        c0, c1 = max(0, -i), min(nx, self.n - i)
        if a0 >= a1 or b0 >= b1 or c0 >= c1: return
        view = self.b[k + a0:k + a1, j + b0:j + b1, i + c0:i + c1]
        m = mask[a0:a1, b0:b1, c0:c1]
        if only == "air": m = m & (view == 0)
        elif only == "solid": m = m & (view != 0)
        elif only is not None: m = m & np.isin(view, [B(s) for s in only])
        if isinstance(block, Mix): view[m] = block.pick(int(m.sum()))
        elif isinstance(block, np.ndarray): view[m] = block[a0:a1, b0:b1, c0:c1][m]
        else: view[m] = B(block)

    def box(self, x0, y0, z0, x1, y1, z1, block, only=None):
        x0, x1 = sorted((int(x0), int(x1))); y0, y1 = sorted((int(y0), int(y1))); z0, z1 = sorted((int(z0), int(z1)))
        self.put(x0, y0, z0, np.ones((y1 - y0 + 1, z1 - z0 + 1, x1 - x0 + 1), bool), block, only)

    def walls(self, x0, y0, z0, x1, y1, z1, block, t=1):
        self.box(x0, y0, z0, x1, y1, z0 + t - 1, block); self.box(x0, y0, z1 - t + 1, x1, y1, z1, block)
        self.box(x0, y0, z0, x0 + t - 1, y1, z1, block); self.box(x1 - t + 1, y0, z0, x1, y1, z1, block)

    def shape(self, x0, y0, z0, x1, y1, z1, f, block, only=None):
        """f(x, y, z)가 참인 곳. x, y, z는 게임 좌표의 배열."""
        x0, y0, z0, x1, y1, z1 = (int(math.floor(v)) for v in (x0, y0, z0, x1, y1, z1))
        Y, Z, X = np.ogrid[y0:y1 + 1, z0:z1 + 1, x0:x1 + 1]
        m = np.broadcast_to(f(X, Y, Z), (y1 - y0 + 1, z1 - z0 + 1, x1 - x0 + 1))
        self.put(x0, y0, z0, m, block, only)

    def cyl(self, cx, cz, r, y0, y1, block, inner=None, only=None, r1=None):
        """원기둥. r1을 적으면 위로 갈수록 그 크기로 바뀐다. inner는 속이 빈 안쪽 반지름."""
        y0, y1 = int(y0), int(y1)
        R = max(r, r1 or 0) + 1

        def f(X, Y, Z):
            d = np.hypot(X - cx, Z - cz)
            rr = r if r1 is None else r + (r1 - r) * (Y - y0) / max(1, y1 - y0)
            m = d <= rr + 0.3
            if inner is not None: m = m & (d > (inner if r1 is None else rr - (r - inner)) + 0.3)
            return m
        self.shape(cx - R, y0, cz - R, cx + R, y1, cz + R, f, block, only)

    def ball(self, cx, cy, cz, rx, ry, rz, block, only=None, rough=0, seed=0, shell=None):
        x0, y0, z0, x1, y1, z1 = (int(math.floor(v)) for v in (cx - rx - 2, cy - ry - 2, cz - rz - 2, cx + rx + 2, cy + ry + 2, cz + rz + 2))
        Y, Z, X = np.ogrid[y0:y1 + 1, z0:z1 + 1, x0:x1 + 1]
        d = np.sqrt(((X - cx) / rx) ** 2 + ((Y - cy) / ry) ** 2 + ((Z - cz) / rz) ** 2)
        if rough: d = d + rough * self.noise3(x0, y0, z0, x1, y1, z1, max(3, min(rx, ry, rz) * 0.8), 2, seed)
        m = d <= 1
        if shell is not None: m = m & (d > 1 - shell)
        self.put(x0, y0, z0, m, block, only)

    def tube(self, pts, r, block, only=None, flat=1.0, rough=0, seed=0):
        """점들을 잇는 굵은 선. 점마다 (x, y, z) 또는 (x, y, z, 반지름). flat은 위아래 납작함."""
        for a, b in zip(pts, pts[1:]):
            ra = a[3] if len(a) > 3 else r; rb = b[3] if len(b) > 3 else r
            R = max(ra, rb) * (1 + rough) + 1
            lo = [math.floor(min(a[i], b[i]) - R) for i in range(3)]; hi = [math.ceil(max(a[i], b[i]) + R) for i in range(3)]
            Y, Z, X = np.ogrid[lo[1]:hi[1] + 1, lo[2]:hi[2] + 1, lo[0]:hi[0] + 1]
            d = [b[i] - a[i] for i in range(3)]
            L = sum(v * v for v in d) or 1e-6
            t = np.clip(((X - a[0]) * d[0] + (Y - a[1]) * d[1] + (Z - a[2]) * d[2]) / L, 0, 1)
            D = np.sqrt((X - a[0] - t * d[0]) ** 2 + ((Y - a[1] - t * d[1]) / flat) ** 2 + (Z - a[2] - t * d[2]) ** 2)
            rr = ra + (rb - ra) * t
            if rough: rr = rr * (1 + rough * self.noise3(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2], max(3, R * 0.9), 2, seed))
            self.put(lo[0], lo[1], lo[2], D <= rr, block, only)

    def line(self, a, b, block, only=None):
        n = int(max(abs(b[i] - a[i]) for i in range(3))) or 1
        for t in range(n + 1):
            p = [int(round(a[i] + (b[i] - a[i]) * t / n)) for i in range(3)]
            if only == "air" and self.get(*p) != "air": continue
            self.set(*p, block)

    # 땅
    def terrain(self, H, top, sub, deep, depth=3, cliffs=None, seed=5, floor=None):
        """H: 높이(실수). top, sub: 블록 번호의 2차원 배열. deep: Mix. cliffs: 비탈의 바위가 튀어나오는 정도."""
        self.H = H.astype(np.float32)
        r = 128
        W0 = _noise3(0, 0, 0, 160, r * 2, r * 2, 22, 11, 22, 3, seed, False) * 1.6
        W1 = _noise3(0, 0, 0, 160, r * 2, r * 2, 22, 11, 22, 3, seed + 99, False) * 1.6
        # 이어 붙인 자리가 보이지 않게 가장자리를 겹친다
        for W in (W0, W1):
            t = np.linspace(0, 1, 32, dtype=np.float32)
            W[:, :, :32] = W[:, :, :32] * t + W[:, :, r:r + 32] * (1 - t)
            W[:, :32, :] = W[:, :32, :] * t[:, None] + W[:, r:r + 32, :] * (1 - t[:, None])
        W0, W1 = W0[:, :r, :r].copy(), W1[:, :r, :r].copy()
        shape = (37, 64, 64)
        d = deep.pick(int(np.prod(shape))).reshape(shape)
        # 깊은 돌은 줄무늬가 지게 섞는다
        amp = np.zeros((self.n, self.n), np.float32) if cliffs is None else cliffs.astype(np.float32)
        jit = (self.noise(40, 2, seed + 7) * 9).astype(np.float32)
        dep = np.full((self.n, self.n), depth, np.int32) if np.isscalar(depth) else depth.astype(np.int32)
        _columns(self.b, self.H, W0, W1, top.astype(np.uint16), sub.astype(np.uint16), d, dep, self.ymin, amp, jit + 20, jit + 20, self.ymin if floor is None else floor)

    def solid_table(self, also=()):
        B("water")
        t = np.array([not any(s in p for s in NOT_GROUND) or "grass_block" in p for p in PAL])
        t[B("water")] = False
        for s in also: t[B(s)] = True
        return t

    def rescan(self):
        """쌓은 뒤의 땅 높이를 다시 잰다."""
        s = _surface(self.b, self.solid_table())
        self.H = (s + self.ymin).astype(np.float32)

    def water(self, level, mask=None, block="water", bottom=None):
        """level 높이까지 빈 곳을 물로 채운다."""
        k = level - self.ymin
        lo = 0 if bottom is None else bottom - self.ymin
        v = self.b[lo:k + 1]
        m = v == 0
        if mask is not None: m &= mask[None]
        v[m] = B(block)

    def paint(self, mask, block, only=None):
        """땅의 맨 위 블록을 바꾼다."""
        z, x = np.nonzero(mask)
        y = np.floor(self.H[z, x]).astype(int) - self.ymin
        cur = self.b[y, z, x]
        ok = cur != 0
        if only: ok &= np.isin(cur, [B(s) for s in only])
        z, x, y = z[ok], x[ok], y[ok]
        self.b[y, z, x] = block.pick(len(x)) if isinstance(block, Mix) else B(block)

    def grow(self, mask, chance, plants, on=None):
        """땅 위 빈칸에 풀과 꽃을 심는다. 두 칸짜리는 위아래를 함께 놓는다."""
        z, x = np.nonzero(mask & (RNG.random(mask.shape) < chance))
        y = np.floor(self.H[z, x]).astype(int) - self.ymin
        ok = (self.b[np.minimum(y + 1, len(self.b) - 1), z, x] == 0) & (self.b[np.minimum(y + 2, len(self.b) - 1), z, x] == 0)
        if on: ok &= np.isin(self.b[y, z, x], [B(s) for s in on])
        z, x, y = z[ok], x[ok], y[ok]
        ids = plants.pick(len(x)) if isinstance(plants, Mix) else np.full(len(x), B(plants), np.uint16)
        self.b[y + 1, z, x] = ids
        for name in set(plants.names if isinstance(plants, Mix) else [plants]):
            if "half" in BLOCKS[parse(name)[0]][1] and "slab" not in name:
                m = ids == B(name)
                self.b[y[m] + 1, z[m], x[m]] = B(parse(name)[0] + "[half=lower]")
                self.b[y[m] + 2, z[m], x[m]] = B(parse(name)[0] + "[half=upper]")

    def scatter(self, mask, gap, seed=0, limit=None):
        """mask 안에서 서로 gap만큼 떨어진 자리들. gap은 숫자나 2차원 배열."""
        rng = np.random.default_rng(seed)
        z, x = np.nonzero(mask)
        o = rng.permutation(len(x))
        g = np.full(len(x), gap, np.float32) if np.isscalar(gap) else gap[z, x].astype(np.float32)
        k = _poisson(x[o].astype(np.int32), z[o].astype(np.int32), g[o], self.n)
        p = [(int(a) - self.half, int(c) - self.half) for a, c in zip(x[o][k], z[o][k])]
        return p[:limit] if limit else p

    def set_biome(self, name, mask=None, y0=None, y1=None):
        if name not in self.biomes: self.biomes.append(name)
        i = self.biomes.index(name)
        a = 0 if y0 is None else (y0 - self.ymin) // 4
        b = self.biome.shape[0] if y1 is None else (y1 - self.ymin) // 4
        if mask is None: self.biome[a:b] = i
        else: self.biome[a:b, mask[2::4, 2::4]] = i


@njit(cache=True)
def _poisson(xs, zs, gap, n):
    cell = 4
    m = n // cell + 1
    head = np.full((m, m), -1, np.int32); nxt = np.full(xs.size, -1, np.int32)
    keep = np.zeros(xs.size, np.bool_)
    for i in range(xs.size):
        cx, cz = xs[i] // cell, zs[i] // cell
        R = int(gap[i] // cell) + 1
        ok = True
        for a in range(max(0, cz - R), min(m, cz + R + 1)):
            for c in range(max(0, cx - R), min(m, cx + R + 1)):
                j = head[a, c]
                while j >= 0:
                    d = (xs[i] - xs[j]) ** 2 + (zs[i] - zs[j]) ** 2
                    if d < gap[i] * gap[i]:
                        ok = False; break
                    j = nxt[j]
                if not ok: break
            if not ok: break
        if ok:
            keep[i] = True
            nxt[i] = head[cz, cx]; head[cz, cx] = i
    return np.nonzero(keep)[0]


# ---------------------------------------------------------------- 작은 건축물

class Struct:
    """돌려서 여러 번 놓을 수 있는 건축물. 원점은 바닥 가운데로 잡는다."""

    def __init__(self):
        self.d = {}
        self.e = {}
        self._cache = {}

    def set(self, x, y, z, block, data=None):
        self.d[(int(x), int(y), int(z))] = one(block)
        if data is not None: self.e[(int(x), int(y), int(z))] = data

    def get(self, x, y, z): return self.d.get((x, y, z), "air")

    def box(self, x0, y0, z0, x1, y1, z1, block, only=None):
        for y in range(min(y0, y1), max(y0, y1) + 1):
            for z in range(min(z0, z1), max(z0, z1) + 1):
                for x in range(min(x0, x1), max(x0, x1) + 1):
                    if only == "air" and self.d.get((x, y, z), "air") != "air": continue
                    self.d[(x, y, z)] = one(block)

    def walls(self, x0, y0, z0, x1, y1, z1, block):
        self.box(x0, y0, z0, x1, y1, z0, block); self.box(x0, y0, z1, x1, y1, z1, block)
        self.box(x0, y0, z0, x0, y1, z1, block); self.box(x1, y0, z0, x1, y1, z1, block)

    def ball(self, cx, cy, cz, r, block, ry=None, rough=0.0, rng=None, only=None):
        ry = ry or r
        for y in range(math.floor(cy - ry), math.ceil(cy + ry) + 1):
            for z in range(math.floor(cz - r), math.ceil(cz + r) + 1):
                for x in range(math.floor(cx - r), math.ceil(cx + r) + 1):
                    d = ((x - cx) / r) ** 2 + ((y - cy) / ry) ** 2 + ((z - cz) / r) ** 2
                    if d <= 1 - (rough * rng.random() if rough else 0):
                        if only == "air" and (x, y, z) in self.d: continue
                        self.d[(x, y, z)] = one(block)

    def line(self, a, b, block, r=0, only=None):
        n = int(max(abs(b[i] - a[i]) for i in range(3)) * (2 if r else 1)) or 1
        last = None
        for t in range(n + 1):
            p = [a[i] + (b[i] - a[i]) * t / n for i in range(3)]
            rr = r if not isinstance(r, tuple) else r[0] + (r[1] - r[0]) * t / n
            if rr < 0.6:
                q = tuple(int(round(v)) for v in p)
                if only == "air" and q in self.d: continue
                # 모서리끼리만 닿으면 끊어져 보인다. 사이를 채운다
                if last and sum(q[i] != last[i] for i in range(3)) > 1: self.d.setdefault((last[0], q[1], last[2]) if q[1] != last[1] else (q[0], q[1], last[2]), one(block))
                self.d[q] = one(block); last = q
            else: self.ball(p[0], p[1], p[2], rr, block, only=only)

    def _arrays(self, k):
        if k not in self._cache:
            P, I = [], []
            for (x, y, z), s in self.d.items():
                for _ in range(k): x, z = -z, x
                P.append((x, y, z)); I.append(B(turn(s, k)))
            self._cache[k] = np.array(P, np.int32).reshape(-1, 3), np.array(I, np.uint16)
        return self._cache[k]

    def place(self, w, x, y, z, k=0, only=None):
        """only='air'면 빈칸에만 놓는다."""
        P, I = self._arrays(k % 4)
        if only is None: t = np.zeros(0, np.bool_)
        else:
            t = np.zeros(len(PAL), np.bool_)
            if only == "air": only = ["air"]
            for s in only: t[B(s)] = True
        _stamp(w.b, P, I, int(x) + w.half, int(y) - w.ymin, int(z) + w.half, t, 0)
        for (a, c, d), data in self.e.items():
            for _ in range(k % 4): a, d = -d, a
            w.entities[(int(x) + a, int(y) + c, int(z) + d)] = data
