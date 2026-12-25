"""마무리: 울타리와 담장 잇기, 계단 모서리, 덮인 잔디를 흙으로. 그리고 서버가 읽는 파일로 쓰기."""
import os, struct, zlib
import numpy as np
from concurrent.futures import ProcessPoolExecutor
import multiprocessing as mp
from vox import PAL, B, parse, canon, BLOCKS, RING, DIRS
import nbt
from numba import njit, prange

SMALL = ("air", "slab", "stairs", "fence", "wall", "pane", "bars", "torch", "lantern", "chain", "door", "carpet", "button", "pressure_plate", "sign", "banner", "bed", "candle",
         "skull", "head", "flower", "tulip", "dandelion", "poppy", "allium", "orchid", "bluet", "daisy", "lily", "grass", "fern", "bush", "sapling", "vine", "lichen", "roots", "mushroom",
         "snow", "ladder", "rail", "chest", "pot", "campfire", "anvil", "cauldron", "hopper", "lectern", "stonecutter", "grindstone", "bell", "rod", "petals", "wildflowers", "litter", "coral",
         "kelp", "seagrass", "pickle", "web", "fire", "water", "lava", "amethyst_bud", "cluster", "dripstone", "egg", "scaffolding", "composter", "brewing", "enchanting", "cactus", "bamboo",
         "sugar_cane", "wheat", "carrots", "potatoes", "beetroots", "stem", "tripwire", "lever", "conduit", "portal", "frame", "shelf", "statue", "blossom", "propagule", "cocoa", "path", "farmland",
         "dripleaf", "peony", "lilac", "sunflower", "sprouts", "fungus", "moss_carpet", "heavy_core", "crop", "eyeblossom", "cornflower", "azalea", "sculk_vein", "sculk_sensor", "shrieker", "cake", "barrier")
FULL_ANYWAY = ("grass_block", "snow_block", "mushroom_block", "mushroom_stem", "flowering_azalea_leaves", "glazed", "bedrock", "copper_grate", "lightning", "sea_lantern", "jack_o_lantern", "red_mushroom_block")


def is_full(state):
    name = parse(state)[0]
    if any(s in name for s in FULL_ANYWAY) and "slab" not in name: return True
    if name in ("snow", "light"): return False
    if name in ("bookshelf", "chiseled_bookshelf", "snow_block", "dried_kelp_block", "bricks", "stripped_bamboo_block", "bamboo_block", "bamboo_planks", "bamboo_mosaic"): return True
    if name.endswith(("_wool", "_concrete", "_terracotta", "terracotta", "_log", "_wood", "_planks", "_bricks", "_ore", "_block")) and "moss_carpet" not in name: return True
    return not any(s in name for s in SMALL)


def tables():
    names = [parse(p) for p in PAL]
    full = np.array([is_full(p) for p in PAL])
    grip = full & np.array(["leaves" not in n and "pumpkin" not in n and "melon" not in n and "shulker" not in n for n, _ in names])
    return names, full, grip


def connect(w):
    """이웃을 보고 모양이 정해지는 블록을 맞춘다. 게임은 불러온 청크의 모양을 다시 계산하지 않는다."""
    names, full, grip = tables()
    n0 = len(PAL)
    kind = np.zeros(n0, np.uint8)     # 1 나무 울타리, 2 벽돌 울타리, 3 유리판과 쇠창살, 4 담장, 5 계단
    gate = np.zeros(n0, bool)
    for i, (n, p) in enumerate(names):
        if n.endswith("_fence"): kind[i] = 2 if n == "nether_brick_fence" else 1
        elif n.endswith("glass_pane") or n.endswith("bars"): kind[i] = 3
        elif n.endswith("_wall"): kind[i] = 4
        elif n.endswith("_stairs"): kind[i] = 5
        elif n.endswith("_fence_gate"): gate[i] = True
    b = w.b
    ny, nz, nx = b.shape
    flat = b.ravel()
    pos = np.concatenate([np.flatnonzero(kind[flat[i:i + (1 << 26)]]) + i for i in range(0, flat.size, 1 << 26)])
    y, z, x = pos // (nz * nx), pos // nx % nz, pos % nx
    cur = flat[pos]; kd = kind[cur]

    def near(dy, dz, dx):
        a, c, d = y + dy, z + dz, x + dx
        ok = (a >= 0) & (a < ny) & (c >= 0) & (c < nz) & (d >= 0) & (d < nx)
        r = np.zeros(len(pos), np.uint16)
        r[ok] = b[a[ok], c[ok], d[ok]]
        return r
    side = {f: near(0, dz, dx) for f, (dx, dz) in DIRS.items()}
    up = near(1, 0, 0)
    new = cur.copy()
    link = {}
    for f in RING:
        s = side[f]; k = kind[s]; g = grip[s]
        ga = gate[s] & np.array([names[i][1].get("facing") in (("east", "west") if f in ("north", "south") else ("north", "south")) for i in range(n0)])[s]
        link[f] = np.where(kd == 1, (k == 1) | g | ga, np.where(kd == 2, (k == 2) | g | ga, np.where(kd == 3, (k == 3) | (k == 4) | g, (k == 4) | (k == 3) | g | ga)))
    cache = {}
    code = sum(link[f].astype(np.int64) << i for i, f in enumerate(RING))
    ku = kind[up]; fu = full[up]
    m = (kd >= 1) & (kd <= 4)
    key = cur.astype(np.int64) * 64 + code * 4 + (fu | (ku == 4)).astype(np.int64) * 2 + ((up != 0) & ~fu).astype(np.int64)
    for q in np.unique(key[m]):
        s, c, tall, some = int(q // 64), int(q // 4 % 16), int(q // 2 % 2), int(q % 2)
        n, p = names[s]; p = dict(p)
        if kind[s] == 4:
            for i, f in enumerate(RING): p[f] = ("tall" if tall else "low") if c >> i & 1 else "none"
            p["up"] = "false" if c in (5, 10) and not tall and not some else "true"
        else:
            for i, f in enumerate(RING): p[f] = "true" if c >> i & 1 else "false"
        new[m & (key == q)] = B(n + "[" + ",".join(f"{a}={v}" for a, v in p.items()) + "]")
    # 계단 모서리
    face = np.full(n0, -1); half = np.zeros(n0, np.int8)
    for i, (n, p) in enumerate(names):
        if n.endswith("_stairs"): face[i] = RING.index(p["facing"]); half[i] = p["half"] == "top"
    st = np.flatnonzero(kd == 5)
    f, h = face[cur[st]], half[cur[st]]
    nb = np.stack([side[r][st] for r in RING])
    rows = np.arange(len(st))
    front, back = nb[f, rows], nb[(f + 2) % 4, rows]
    left, right = (f + 3) % 4, (f + 1) % 4

    def free(d):
        s = nb[d, rows]
        return ~((face[s] == f) & (half[s] == h))
    shape = np.zeros(len(st), np.int8)     # 0 곧음, 1 바깥 왼쪽, 2 바깥 오른쪽, 3 안쪽 왼쪽, 4 안쪽 오른쪽
    ff, bf = face[front], face[back]
    c1 = (ff >= 0) & (half[front] == h) & ((ff - f) % 2 == 1) & free((ff + 2) % 4)
    shape[c1] = np.where(ff[c1] == left[c1], 1, 2)
    c2 = ~c1 & (bf >= 0) & (half[back] == h) & ((bf - f) % 2 == 1) & free(bf % 4)
    shape[c2] = np.where(bf[c2] == left[c2], 3, 4)
    word = ["straight", "outer_left", "outer_right", "inner_left", "inner_right"]
    key = cur[st].astype(np.int64) * 8 + shape
    out = np.zeros(len(st), np.uint16)
    for q in np.unique(key):
        n, p = names[int(q // 8)]
        out[key == q] = B(n + "[" + ",".join(f"{a}={v}" for a, v in dict(p, shape=word[q % 8]).items()) + "]")
    new[st] = out
    flat[pos] = new
    # 덮인 잔디
    names, full, grip = tables()
    for a, c in (("grass_block", "dirt"), ("mycelium", "dirt"), ("podzol", "dirt"), ("dirt_path", "dirt")):
        s = B(a)
        for yy in range(ny - 1):
            m = b[yy] == s
            if m.any(): b[yy][m & full[b[yy + 1]]] = B(c)
    # 눈 아래의 잔디는 하얗게
    g, gs = B("grass_block"), B("grass_block[snowy=true]")
    snow = np.array([n in ("snow", "snow_block") for n, _ in [parse(p) for p in PAL]])
    for yy in range(ny - 1):
        m = b[yy] == g
        if m.any(): b[yy][m & snow[b[yy + 1]]] = gs


ENTITY = {"chest": "chest", "trapped_chest": "trapped_chest", "barrel": "barrel", "campfire": "campfire", "soul_campfire": "campfire", "enchanting_table": "enchanting_table", "bell": "bell",
          "lectern": "lectern", "decorated_pot": "decorated_pot", "brewing_stand": "brewing_stand", "furnace": "furnace", "blast_furnace": "blast_furnace", "smoker": "smoker", "hopper": "hopper",
          "beacon": "beacon", "conduit": "conduit", "ender_chest": "ender_chest", "chiseled_bookshelf": "chiseled_bookshelf", "jukebox": "jukebox", "end_portal": "end_portal", "end_gateway": "end_gateway"}


def entity_id(name):
    if name in ENTITY: return ENTITY[name]
    if name.endswith("_banner"): return "banner"
    if name.endswith(("_skull", "_head")): return "skull"
    if name.endswith("hanging_sign"): return "hanging_sign"
    if name.endswith("_sign"): return "sign"
    if name.endswith("shulker_box"): return "shulker_box"
    if name.endswith("_chest"): return "chest"
    if name.endswith("copper_golem_statue"): return "copper_golem_statue"
    if name.endswith("_shelf"): return "shelf"
    return None


def _state(p):
    n, q = parse(p)
    return {"id": "minecraft:" + n, "properties": q} if q else {"id": "minecraft:" + n}


def _bits(ids, bits):
    per = 64 // bits
    pad = -len(ids) % per
    v = np.concatenate([ids, np.zeros(pad, ids.dtype)]).astype(np.uint64).reshape(-1, per)
    return np.bitwise_or.reduce(v << (np.arange(per, dtype=np.uint64) * np.uint64(bits)), axis=1).astype(np.int64)


_W = None


def _region(args):
    w, (path, rx, rz) = _W, args
    states = [_state(p) for p in PAL]
    ent = [entity_id(parse(p)[0]) for p in PAL]
    eid = np.array([e is not None for e in ent])
    extra = {}
    for (x, y, z), d in w.entities.items():
        if x >> 9 == rx and z >> 9 == rz: extra.setdefault((x >> 4, z >> 4), {})[(x, y, z)] = d
    body, loc, off = [], bytearray(4096), 2
    for cz in range(rz * 32, rz * 32 + 32):
        for cx in range(rx * 32, rx * 32 + 32):
            i, j = cx * 16 + w.half, cz * 16 + w.half
            if not (0 <= i < w.n and 0 <= j < w.n): continue
            col = w.b[:, j:j + 16, i:i + 16]
            sec = []
            for k in range(0, col.shape[0], 16):
                s = col[k:k + 16].ravel()
                u, inv = np.unique(s, return_inverse=True)
                bs = {"palette": [states[v] for v in u]}
                if len(u) > 1: bs["data"] = _bits(inv, max(4, int(len(u) - 1).bit_length()))
                bi = w.biome[k // 4:k // 4 + 4, j // 4:j // 4 + 4, i // 4:i // 4 + 4].ravel()
                bu, binv = np.unique(bi, return_inverse=True)
                bm = {"palette": ["rpg:" + w.biomes[v] for v in bu]}
                if len(bu) > 1: bm["data"] = _bits(binv, int(len(bu) - 1).bit_length())
                sec.append({"Y": nbt.byte((k + w.ymin) // 16), "block_states": bs, "biomes": bm})
            es, more = [], extra.get((cx, cz), {})
            if eid[np.unique(col)].any():
                for yy, zz, xx in zip(*np.nonzero(eid[col])):
                    p = (cx * 16 + int(xx), int(yy) + w.ymin, cz * 16 + int(zz))
                    es.append({"id": "minecraft:" + ent[col[yy, zz, xx]], "x": p[0], "y": p[1], "z": p[2], "keepPacked": nbt.byte(0), **more.get(p, {})})
            c = {"DataVersion": 5023, "xPos": cx, "yPos": w.ymin // 16, "zPos": cz, "Status": "minecraft:full", "LastUpdate": nbt.long(0), "InhabitedTime": nbt.long(0),
                 "sections": sec, "block_entities": es, "Heightmaps": {}, "structures": {"starts": {}, "References": {}}, "block_ticks": [], "fluid_ticks": [],
                 "PostProcessing": [[] for _ in sec], "isLightOn": nbt.byte(0)}
            data = zlib.compress(nbt.dump(c), 3)
            raw = struct.pack(">IB", len(data) + 1, 2) + data
            raw += b"\0" * (-len(raw) % 4096)
            n = len(raw) // 4096
            struct.pack_into(">I", loc, 4 * ((cx & 31) + (cz & 31) * 32), off << 8 | n)
            off += n
            body.append(raw)
    with open(os.path.join(path, f"r.{rx}.{rz}.mca"), "wb") as f: f.write(bytes(loc) + bytes(4096) + b"".join(body))


@njit(parallel=True, cache=True)
def _bury(b, solid, ymin, up, low, far):
    """사방 far칸 안에 빈칸이 없는 블록을 up이나 low 하나로 바꾼다."""
    ny, nz, nx = b.shape
    open_ = np.zeros((ny, nz, nx), np.uint8)
    for z in prange(nz):
        for y in range(ny):
            for x in range(nx): open_[y, z, x] = not solid[b[y, z, x]]
    # 축마다 한 번씩 번지게 한다
    for z in prange(nz):
        row = np.zeros(nx, np.uint8); col = np.zeros(ny, np.uint8)
        for y in range(ny):
            last = -far - 1
            for x in range(nx):
                if open_[y, z, x]: last = x
                row[x] = x - last <= far
            last = nx + far + 1
            for x in range(nx - 1, -1, -1):
                if open_[y, z, x]: last = x
                if last - x <= far: row[x] = 1
            open_[y, z, :] = row
        for x in range(nx):
            last = -far - 1
            for y in range(ny):
                if open_[y, z, x]: last = y
                col[y] = y - last <= far
            last = ny + far + 1
            for y in range(ny - 1, -1, -1):
                if open_[y, z, x]: last = y
                if last - y <= far: col[y] = 1
            open_[:, z, x] = col
    n = 0
    for y in prange(ny):
        fill = up if y + ymin >= 0 else low
        line = np.zeros(nz, np.uint8)
        for x in range(nx):
            last = -far - 1
            for z in range(nz):
                if open_[y, z, x]: last = z
                line[z] = z - last <= far
            last = nz + far + 1
            for z in range(nz - 1, -1, -1):
                if open_[y, z, x]: last = z
                if last - z <= far: line[z] = 1
            for z in range(nz):
                if not line[z] and y > 0: b[y, z, x] = fill; n += 1
    return n


def bury(w, far=5):
    """보이지 않는 깊은 속을 한 가지 돌로 바꾼다. 파일이 훨씬 작아지고 청크도 빨리 열린다."""
    up, low = B("stone"), B("deepslate")
    solid = np.array([is_full(p) and not any(t in p for t in ("glass", "leaves", "slime", "honey", "spawner")) and parse(p)[0] not in ("ice", "frosted_ice") for p in PAL])
    return _bury(w.b, solid, w.ymin, up, low, far) / w.b.size


def brighten(w, seen, need, sky=True):
    """걸을 수 있는 자리의 밝기가 need보다 낮으면 보이지 않는 light 블록을 머리 위에 놓는다. 놓은 수를 돌려준다."""
    from land import walk_table
    from render import _light, dims_light, emission
    t = walk_table()
    stand = seen & (t[w.b] == 0)
    stand[1:] &= t[w.b[:-1]] == 1; stand[0] = False
    placed = 0
    for _ in range(3):
        air, lit = B("air"), B(f"light[level={min(15, need + 4)}]")
        # 반 블록과 계단은 놓인 방향으로만 빛을 막지만, 여기서는 모두 막는 것으로 보고 넉넉하게 놓는다
        solid = np.array([is_full(p) and not any(k in p for k in ("glass", "leaves", "slime", "honey", "spawner")) and parse(p)[0] not in ("ice", "frosted_ice") or parse(p)[0].endswith(("_slab", "_stairs", "farmland", "dirt_path")) for p in PAL])
        light = _light(w.b, solid, ~solid & ~dims_light(), np.array([emission(p) for p in PAL], np.uint8), sky).max(0)
        y, z, x = np.nonzero(stand & (light < need))
        if not len(y): break
        cell = (y // 4) * 100_000_000 + (z // 6) * 10_000 + x // 6
        off = np.abs(z % 6 - 2.5) + np.abs(x % 6 - 2.5)
        o = np.lexsort((off, cell)); first = o[np.unique(cell[o], return_index=True)[1]]
        for i in first:
            for up in (2, 1, 0):
                if w.b[y[i] + up, z[i], x[i]] == air: w.b[y[i] + up, z[i], x[i]] = lit; placed += 1; break
    return placed


def save(w, path):
    """region 폴더를 쓴다."""
    global _W
    os.makedirs(path, exist_ok=True)
    _W = w
    r = -(-w.half // 512)
    jobs = [(path, x, z) for z in range(-r, r) for x in range(-r, r)]
    with ProcessPoolExecutor(4, mp_context=mp.get_context("fork")) as ex: list(ex.map(_region, jobs))
