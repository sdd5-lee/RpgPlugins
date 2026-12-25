"""python make.py <세계> [shots] [save]. 세계 하나를 만들고, 그림을 그리거나 서버 파일로 쓴다.
python make.py pack. 데이터팩과 처음 한 번 넣을 콘솔 명령어를 쓴다."""
import importlib, json, os, sys, time
import numpy as np
import vox, looks, finish

OUT = os.environ.get("NINE_OUT", "/tmp/nine")


def main(name, what):
    t = time.time()
    m = importlib.import_module("w_" + name)
    w = m.build()
    print(name, "build", round(time.time() - t, 1), flush=True)
    finish.connect(w)
    print("connect", round(time.time() - t, 1), flush=True)
    os.makedirs(f"{OUT}/shots/{name}", exist_ok=True)
    check(w)
    snap(w)
    look = looks.LOOKS[name]
    print("  어두운 곳에 놓은 빛", finish.brighten(w, w.seen, look.get("bright", 7), look.get("sky", True)), "개", round(time.time() - t, 1), flush=True)
    info = {"points": {k: [round(float(v), 1) for v in p] for k, p in w.points.items()}, "areas": {k: [int(v) for v in a] for k, a in w.areas.items()}}
    json.dump(info, open(f"{OUT}/{name}.json", "w"), ensure_ascii=False, indent=1)
    if "save" in what:
        folder = f"{OUT}/world/dimensions/" + ("minecraft/overworld" if name == "midgard" else f"rpg/{name}") + "/region"
        print(f"속을 채운 비율 {finish.bury(w):.0%}", flush=True)
        finish.save(w, folder)
        print("save", round(time.time() - t, 1), flush=True)
    if any(s.startswith("shots") for s in what):
        import render
        c = render.Camera(w, looks.looks_for(w))
        print("light", round(time.time() - t, 1), flush=True)
        pick = [s[6:].split(",") for s in what if s.startswith("shots=")]
        if not pick or "map" in pick[0]: c.map(f"{OUT}/shots/{name}/00_map.png", 1024, **getattr(m, "MAP", {}))
        for label, pos, target, opt in m.SHOTS:
            if pick and not any(label.startswith(p) for p in pick[0]): continue
            o = dict(opt)
            if "biome" in o: o["look"] = looks.LOOKS[name]["biomes"][o.pop("biome")]
            c.shot(f"{OUT}/shots/{name}/{label}.png", pos, target, size=(960, 540), aa=1, **o)
        print("shots", round(time.time() - t, 1), flush=True)
    return w


def check(w):
    """도착 지점에서 모든 장소까지 걸어갈 수 있는지 본다."""
    from land import walkable, walk_table
    seen = walkable(w, [w.points["arrival"][:3]], walk_table())
    bad = 0
    for k, p in w.points.items():
        x, y, z = (int(round(v)) for v in p[:3])
        i, j, q = x + w.half, z + w.half, y - w.ymin
        near = seen[max(0, q - 3):q + 4, max(0, j - 3):j + 4, max(0, i - 3):i + 4].any()
        if not near: bad += 1; print("  갈 수 없음:", k, p)
    flat = seen.any(0)
    for k, a in w.areas.items():
        s = flat[a[2] + w.half:a[5] + w.half, a[0] + w.half:a[3] + w.half]
        print(f"  사냥터 {k}: 걸을 수 있는 땅 {s.mean():.0%} ({int(s.sum())}칸)")
    print("  장소", len(w.points), "곳 중 갈 수 없는 곳", bad)
    w.seen = seen
    return bad


def snap(w):
    """장소의 좌표를 가장 가까운, 걸어서 갈 수 있는 자리로 맞춘다. 설정 파일에 그대로 쓴다. 포털은 고리의 가운데라서 높이만 맞춘다."""
    from land import walk_table
    t = walk_table()
    for k, p in w.points.items():
        x, y, z = (int(round(v)) for v in p[:3]); i, j, q = x + w.half, z + w.half, y - w.ymin; r = 7
        lo = (max(1, q - r), max(0, j - r), max(0, i - r)); cut = tuple(slice(a, c + r + 1) for a, c in zip(lo, (q, j, i)))
        ok = w.seen[cut] & (t[w.b[cut]] == 0) & (t[w.b[cut[0].start - 1:cut[0].stop - 1, cut[1], cut[2]]] == 1)
        at = np.argwhere(ok) + np.array(lo)
        if not len(at): continue
        a = at[np.argmin(((at - np.array([q, j, i])) ** 2).sum(1))]
        w.points[k] = (x, int(a[0]) + w.ymin, z, *p[3:]) if k.startswith("portal_") else (int(a[2]) - w.half, int(a[0]) + w.ymin, int(a[1]) - w.half, *p[3:])


def pack():
    """데이터팩과, 서버를 처음 켰을 때 콘솔에 넣을 명령어를 쓴다."""
    looks.write_datapack(f"{OUT}/world/datapacks/ninerealms")
    p = json.load(open(f"{OUT}/midgard.json"))["points"]["arrival"]
    with open(f"{OUT}/commands.txt", "w") as f: f.write("\n".join(looks.commands([int(v) for v in p])) + "\n")


if __name__ == "__main__":
    if sys.argv[1] == "pack": pack()
    else: main(sys.argv[1], sys.argv[2:])
