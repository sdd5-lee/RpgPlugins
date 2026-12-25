"""땅의 모양을 만드는 도구. 높이 지도(실수 배열)를 고친다."""
import math
import numpy as np
from numba import njit
from scipy.ndimage import gaussian_filter, gaussian_filter1d
from vox import smooth, lerp, Mix, B, RNG


@njit(cache=True)
def _erode(H, drops, seed, mask, life, cap, ero, dep):
    np.random.seed(seed)
    n = H.shape[0]
    for _ in range(drops):
        x, z = np.random.random() * (n - 3) + 1, np.random.random() * (n - 3) + 1
        dx = dz = 0.0; v = 1.0; wat = 1.0; sed = 0.0
        for _ in range(life):
            ix, iz = int(x), int(z); fx, fz = x - ix, z - iz
            a, b, c, d = H[iz, ix], H[iz, ix + 1], H[iz + 1, ix], H[iz + 1, ix + 1]
            gx = (b - a) * (1 - fz) + (d - c) * fz; gz = (c - a) * (1 - fx) + (d - b) * fx
            h = a * (1 - fx) * (1 - fz) + b * fx * (1 - fz) + c * (1 - fx) * fz + d * fx * fz
            dx = dx * .1 - gx * .9; dz = dz * .1 - gz * .9
            L = math.hypot(dx, dz)
            if L < 1e-6: break
            dx /= L; dz /= L
            nx, nz = x + dx, z + dz
            if nx < 1 or nz < 1 or nx > n - 3 or nz > n - 3: break
            jx, jz = int(nx), int(nz); ex, ez = nx - jx, nz - jz
            h2 = H[jz, jx] * (1 - ex) * (1 - ez) + H[jz, jx + 1] * ex * (1 - ez) + H[jz + 1, jx] * (1 - ex) * ez + H[jz + 1, jx + 1] * ex * ez
            dh = h2 - h
            c_ = max(-dh, .01) * v * wat * cap
            m = mask[iz, ix]
            if sed > c_ or dh > 0:
                q = min(dh, sed) if dh > 0 else (sed - c_) * dep
                sed -= q; q *= m
                H[iz, ix] += q * (1 - fx) * (1 - fz); H[iz, ix + 1] += q * fx * (1 - fz); H[iz + 1, ix] += q * (1 - fx) * fz; H[iz + 1, ix + 1] += q * fx * fz
            else:
                q = min((c_ - sed) * ero, -dh)
                sed += q; q *= m
                for kz in range(-1, 3):
                    for kx in range(-1, 3):
                        r = max(0.0, 2 - math.hypot(kx - fx, kz - fz)) / 7.0
                        H[iz + kz, ix + kx] -= q * r
            v = math.sqrt(max(0.0, v * v - dh * 4)); wat *= .985
            x, z = nx, nz


def erode(H, drops=250000, seed=1, mask=None, life=60, cap=4.0, ero=.3, dep=.3):
    """빗물이 깎은 골짜기를 만든다."""
    H = np.pad(H.astype(np.float64), 2, "edge")
    m = np.ones_like(H) if mask is None else np.pad(mask.astype(np.float64), 2, "edge")
    _erode(H, drops, seed, m, life, cap, ero, dep)
    return H[2:-2, 2:-2].astype(np.float32)


def slope(H):
    g = np.gradient(gaussian_filter(H, 1.0))
    return np.hypot(g[0], g[1])


def curve(pts, step=6):
    """점들을 부드럽게 지나는 선."""
    p = np.array([pts[0]] + list(pts) + [pts[-1]], float)
    out = []
    for i in range(1, len(p) - 2):
        a, b, c, d = p[i - 1:i + 3]
        n = max(2, int(np.linalg.norm(c[:2] - b[:2]) / step))
        for t in np.arange(n) / n:
            out.append(.5 * ((2 * b) + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (-a + 3 * b - 3 * c + d) * t ** 3))
    out.append(p[-2])
    return [tuple(q) for q in out]


def flat(w, H, x, z, r, y, fall=20, k=1.0, wob=0.0, seed=0):
    d = w.dist(x, z)
    if wob: d = d + w.noise(28, 2, seed + 400) * wob
    return lerp(H, np.float32(y), (1 - smooth(r, r + fall, d)) * k)


def flat_box(w, H, x0, z0, x1, z1, y, fall=12):
    dx = np.maximum(np.maximum(x0 - w.X, w.X - x1), 0); dz = np.maximum(np.maximum(z0 - w.Z, w.Z - z1), 0)
    return lerp(H, np.float32(y), 1 - smooth(0, fall, np.hypot(dx, dz)))


def grade(w, H, pts, width=4, fall=14, sigma=14, steep=.42, ends=(None, None), least=None):
    """길을 따라 땅을 완만하게 고른다. pts는 curve를 거친 점들. 걸어서 다닐 수 있게 한다."""
    q = np.array([p[:2] for p in pts], float)
    seg = np.hypot(*np.diff(q, axis=0).T); s = np.concatenate([[0], np.cumsum(seg)])
    n = max(8, int(s[-1])); t = np.linspace(0, s[-1], n)
    X, Z = np.interp(t, s, q[:, 0]), np.interp(t, s, q[:, 1])
    ix = np.clip((X + w.half).astype(int), 0, w.n - 1); iz = np.clip((Z + w.half).astype(int), 0, w.n - 1)
    h = gaussian_filter(H, 2)[iz, ix].astype(float)
    if least is not None: h = np.maximum(h, least)
    if ends[0] is not None: h[:6] = ends[0]
    if ends[1] is not None: h[-6:] = ends[1]
    e = h.copy()
    h = gaussian_filter1d(h, sigma, mode="nearest")
    for i, v in ((0, ends[0]), (-1, ends[1])):
        if v is not None:
            k = np.exp(-(np.arange(n) / 30.0) ** 2)
            k = k if i == 0 else k[::-1]
            h = h * (1 - k) + v * k
    for _ in range(3):
        for i in range(1, n): h[i] = min(max(h[i], h[i - 1] - steep), h[i - 1] + steep) if ends[0] is not None or _ else h[i]
        for i in range(n - 2, -1, -1): h[i] = min(max(h[i], h[i + 1] - steep), h[i + 1] + steep)
    if least is not None: h = np.maximum(h, least)
    d, along = w.path_dist([tuple(p) for p in q])
    target = np.interp(along.ravel() * (n - 1), np.arange(n), h).reshape(H.shape).astype(np.float32)
    k = 1 - smooth(width, width + fall, d)
    return lerp(H, target, k), d


def dig(w, H, pts, width, bottom, fall=10):
    """강바닥을 판다. 원래보다 높아지지는 않는다."""
    d, _ = w.path_dist(pts)
    d = d + w.noise(24, 2, 991) * 3
    t = lerp(H, np.minimum(H, np.float32(bottom)), 1 - smooth(width * .5, width + fall, d))
    return t, d


def layers(w, H, rules, base):
    """rules: [(mask, Mix 또는 이름)]. 뒤에 적은 것이 이긴다. 맨 위에 놓을 블록 번호의 배열.
    섞은 블록은 점점이 흩어지지 않고 무리를 이룬다."""
    q = w.noise(7, 3, 777) + .22 * RNG.random(H.shape)
    v = np.empty(q.size, np.float32); v[np.argsort(q, axis=None)] = np.linspace(0, .99999, q.size, dtype=np.float32)
    U = v.reshape(H.shape)

    def fill(b, m):
        if not isinstance(b, Mix): return B(b)
        ids = np.array([B(x) for x in b.names], np.uint16)
        return ids[np.minimum(np.searchsorted(b.cum, U[m]), len(ids) - 1)]
    out = np.empty(H.shape, np.uint16)
    out[:] = fill(base, slice(None)) if not isinstance(base, Mix) else fill(base, np.ones(H.shape, bool)).reshape(H.shape)
    for m, b in rules: out[m] = fill(b, m)
    return out


def walkable(w, starts, block_table, limit=None):
    """starts에서 걸어서(한 칸 오르기, 세 칸 내리기) 갈 수 있는 자리."""
    return _walk(w.b, np.array([[x + w.half, y - w.ymin, z + w.half] for x, y, z in starts], np.int64), block_table)


@njit(cache=True)
def _walk(b, starts, cls):
    """cls: 0 지나갈 수 있음, 1 설 수 있음, 2 물이나 사다리(오르내림), 3 막힘(울타리처럼 올라설 수 없음), 4 용암."""
    ny, nz, nx = b.shape
    seen = np.zeros((ny, nz, nx), np.bool_)
    q = np.empty((1 << 20, 3), np.int32); n = 0
    for s in starts:
        x, y, z = s
        for yy in (y, y + 1, y - 1, y + 2, y - 2):
            if cls[b[yy, z, x]] in (0, 2):
                seen[yy, z, x] = True; q[n] = (yy, z, x); n += 1
                break
    i = 0
    while i < n:
        y, z, x = q[i]; i += 1
        here = cls[b[y, z, x]]
        for k in range(6):
            dx = (1, -1, 0, 0, 0, 0)[k]; dz = (0, 0, 1, -1, 0, 0)[k]
            X, Z = x + dx, z + dz
            if X < 1 or Z < 1 or X >= nx - 1 or Z >= nz - 1: continue
            Y = -1
            if k >= 4:
                Y = y + (1 if k == 4 else -1)
                if Y < 1 or Y >= ny - 2: continue
                c = cls[b[Y, Z, X]]
                if not (c == 2 or (here == 2 and c == 0 and k == 4) or (c == 0 and k == 5)): continue
            else:
                for dy in (0, 1, -1, -2, -3):
                    yy = y + dy
                    if yy < 1 or yy >= ny - 2: continue
                    if cls[b[yy, Z, X]] not in (0, 2) or cls[b[yy + 1, Z, X]] not in (0, 2): continue
                    if dy == 1 and cls[b[y + 2, z, x]] not in (0, 2): continue
                    if cls[b[yy - 1, Z, X]] == 1 or cls[b[yy, Z, X]] == 2 or cls[b[yy - 1, Z, X]] == 2: Y = yy; break
                    if dy < 0: pass
                if Y < 0: continue
                ok = True
                for yy in range(Y, y + 1):
                    if cls[b[yy + 1, Z, X]] not in (0, 2): ok = False
                if not ok: continue
            if not seen[Y, Z, X]:
                seen[Y, Z, X] = True
                if n == q.shape[0]: q = np.concatenate((q, np.empty_like(q)))
                q[n] = (Y, Z, X); n += 1
    return seen


def walk_table():
    from vox import PAL, parse
    from finish import is_full
    t = np.zeros(len(PAL), np.int8)
    for i, p in enumerate(PAL):
        n, q = parse(p)
        if n in ("water", "ladder", "vine", "scaffolding") or "vines" in n: t[i] = 2
        elif n == "lava" or "fire" in n and "campfire" not in n: t[i] = 4
        elif n.endswith(("_fence", "_wall", "_pane", "bars")) : t[i] = 3
        elif n.endswith("_fence_gate"): t[i] = 0
        elif n.endswith("door") and not n.endswith("trapdoor"): t[i] = 0
        elif n.endswith("trapdoor"): t[i] = 0 if q["open"] == "true" else 1
        elif is_full(p) or n.endswith(("_slab", "_stairs", "path", "farmland")) or n in ("chest", "barrel", "composter", "anvil", "campfire", "lectern", "enchanting_table", "stonecutter", "cauldron", "hopper", "bell", "amethyst_cluster", "pointed_dripstone", "lodestone") or "bed" in n or "leaves" in n: t[i] = 1
        elif n == "snow" and int(q["layers"]) >= 5: t[i] = 1
    return t
