"""세계의 하늘, 안개, 풀빛, 소리, 떠다니는 입자. 데이터팩의 생물 군계와 차원 종류를 여기서 만든다.

세계마다 첫 번째가 바탕 생물 군계다. dark는 빛이 없는 곳의 밝기, light는 하늘빛의 세기, bright는 걸을 수 있는 곳의 가장 낮은 밝기(없으면 7)다. sky, sunc, amb, blockc, fog, sun은 미리 보기에만 쓴다.
"""
import json, os

NIGHT = dict(sunc=(.10, .12, .2), amb=(.20, .24, .36))

LOOKS = {
    "midgard": dict(min_y=-64, height=384, time=None, biomes={
        "midgard": dict(sky_color="#7fb2ff", fog_color="#c6dcf5", water="#3d6fc4", grass="#7fae55", foliage="#6a9c46", temp=.6, rain=True),
        "midgard_hill": dict(sky_color="#7fb2ff", fog_color="#c6dcf5", water="#3d6fc4", grass="#6f9f58", foliage="#5c8a4a", temp=.4, rain=True, music="music.overworld.old_growth_taiga"),
        "midgard_swamp": dict(sky_color="#8fa3a6", fog_color="#a9b8ae", water="#4c6b4a", grass="#6a7a45", foliage="#5f6e3c", temp=.8, rain=True, fog_end=110, particle=("white_ash", .006), music="music.overworld.swamp"),
        "midgard_field": dict(sky_color="#9bb0c4", fog_color="#c9c4b4", water="#556b6e", grass="#a0a061", foliage="#8c8a50", temp=.5, rain=True, fog_end=220, music="music.overworld.stony_peaks"),
        "midgard_peak": dict(sky_color="#86b4ff", fog_color="#d4e4f7", water="#3d57d6", grass="#80a890", foliage="#70987c", temp=-.5, rain=True),
        "midgard_barrow": dict(sky_color="#59636e", fog_color="#1d2420", water="#4c6b4a", grass="#6a7a45", foliage="#5f6e3c", temp=.5, rain=False, fog_end=60, particle=("ash", .01), loop="ambient.soul_sand_valley.loop"),
    }),
    "alfheim": dict(min_y=-64, height=384, time=1500, stars=0.0, dark="#2c2838", biomes={
        "alfheim": dict(sky_color="#8fc0ff", fog_color="#e6e4ff", water="#5fbcf0", grass="#b4e48a", foliage="#b4e48a", temp=.6, particle=("end_rod", .0009), music="music.overworld.cherry_grove"),
        "alfheim_dusk": dict(sky_color="#4b3f86", fog_color="#6a5798", water="#5a6fc0", grass="#6a4f9a", foliage="#6a5a9c", temp=.6, particle=("witch", .0012), fog_end=130, music="music.overworld.lush_caves"),
        "alfheim_lake": dict(sky_color="#8fb4ff", fog_color="#d6e0ff", water="#4fa8f0", grass="#b4e48a", foliage="#b4e48a", temp=.6, particle=("end_rod", .0012), music="music.overworld.lush_caves"),
    }),
    "nidavellir": dict(bright=8, min_y=-64, height=320, time=2500, stars=0.0, ambient=.12, dark="#4a433b", biomes={
        "nidavellir": dict(sky_color="#7fb2ff", fog_color="#c9d8ea", water="#3f76c4", grass="#7fa860", foliage="#5f8a4c", temp=.4, music="music.overworld.stony_peaks"),
        "nidavellir_city": dict(sky_color="#1a1410", fog_color="#2a2018", water="#3f76c4", grass="#7d8a55", foliage="#7d8a55", temp=.8, fog_end=260, sky=False, amb=(.16, .15, .15), sunc=(0, 0, 0), fog=1 / 520, music="music.overworld.dripstone_caves"),
        "nidavellir_mine": dict(sky_color="#0e0c0b", fog_color="#15120f", water="#3f5a74", grass="#7d8a55", foliage="#7d8a55", temp=.8, fog_end=90, loop="ambient.basalt_deltas.loop", particle=("ash", .004), music="music.overworld.dripstone_caves"),
        "nidavellir_gnoll": dict(sky_color="#1c1206", fog_color="#2b1c0c", water="#5c5a3a", grass="#8a7d45", foliage="#8a7d45", temp=.8, fog_end=130, music="music.nether.crimson_forest"),
        "nidavellir_vein": dict(sky_color="#141030", fog_color="#4a3a86", amb=(.26, .22, .34), water="#5f8cff", grass="#7d8a90", foliage="#7d8a90", temp=.8, fog_end=150, particle=("end_rod", .0015), music="music.overworld.lush_caves"),
        "nidavellir_fafnir": dict(sky_color="#0b1408", fog_color="#1c2c12", water="#6fae3a", grass="#7d8a55", foliage="#7d8a55", temp=.8, fog_end=80, particle=("spore_blossom_air", .004), loop="ambient.warped_forest.loop"),
    }),
    "vanaheim": dict(min_y=-64, height=384, time=None, biomes={
        "vanaheim": dict(sky_color="#77b8ff", fog_color="#cfe7f5", water="#2fa3c8", grass="#8fb94e", foliage="#7aa83c", temp=.9, rain=True),
        "vanaheim_goblin": dict(sky_color="#86b27a", fog_color="#a8bf8f", water="#4c7d4a", grass="#5f8f2f", foliage="#6aa838", temp=.9, rain=True, fog_end=150, music="music.overworld.jungle"),
        "vanaheim_orc": dict(sky_color="#d9b07a", fog_color="#e3c79b", water="#6f8a6a", grass="#bdb04c", foliage="#a59a40", temp=2.0, music="music.overworld.badlands"),
        "vanaheim_troll": dict(sky_color="#7d8f86", fog_color="#7f8f7c", water="#3f4f2c", grass="#55662f", foliage="#4a5a2a", temp=.8, rain=True, fog_end=100, particle=("spore_blossom_air", .002), music="music.overworld.swamp"),
        "vanaheim_ogre": dict(sky_color="#9fb4cc", fog_color="#d6cdbf", water="#4f7f8f", grass="#9a9a58", foliage="#86864a", temp=.3, rain=True, music="music.overworld.stony_peaks"),
        "vanaheim_ruin": dict(sky_color="#b0a8b8", fog_color="#d0c6cc", water="#5f7f9f", grass="#9aa572", foliage="#8a9562", temp=.7, particle=("white_ash", .004), music="music.overworld.meadow"),
    }),
    "niflheim": dict(min_y=-64, height=384, time=14500, stars=.35, dark="#262c38", skylight="#dbe8ff", light=.8, biomes={
        "niflheim": dict(sky_color="#8ea6bf", fog_color="#b9cbdb", water="#2f4f8f", grass="#8fa8a0", foliage="#809890", temp=-.6, rain=True, fog_end=130, sunc=(.22, .26, .34), amb=(.46, .53, .66), fog=1 / 300, music="music.overworld.snowy_slopes"),
        "niflheim_grave": dict(sky_color="#5f7894", fog_color="#8fa5ba", water="#27406f", grass="#8fa8a0", foliage="#809890", temp=-.7, rain=True, fog_end=100, particle=("white_ash", .03), loop="ambient.soul_sand_valley.loop"),
        "niflheim_river": dict(sky_color="#3f5480", fog_color="#6f8bb0", water="#2a5fc0", grass="#8fa8a0", foliage="#809890", temp=-.9, rain=True, fog_end=120, particle=("snowflake", .008), loop="ambient.soul_sand_valley.loop"),
        "niflheim_tomb": dict(sky_color="#2f4468", fog_color="#4d6a94", water="#2a5fc0", grass="#8fa8a0", foliage="#809890", temp=-.9, fog_end=70, particle=("snowflake", .012)),
    }),
    "helheim": dict(min_y=-64, height=320, time=18000, stars=0.0, ambient=.2, light=.85, dark="#3a434c", skylight="#c3d2e2", biomes={
        "helheim": dict(sky_color="#5c6d82", fog_color="#74818f", water="#16262e", grass="#6a6f72", foliage="#5f6668", temp=.2, fog_end=190, particle=("white_ash", .01), loop="ambient.soul_sand_valley.loop", amb=(.52, .56, .62), sunc=(.34, .36, .40), blockc=(.75, 1.0, .95), fog=1 / 520),
        "helheim_palace": dict(sky_color="#1c252c", fog_color="#2a343a", water="#16262e", grass="#6a6f72", foliage="#5f6668", temp=.2, fog_end=150, particle=("ash", .004), loop="ambient.soul_sand_valley.loop"),
        "helheim_hunger": dict(sky_color="#231a1a", fog_color="#33272a", water="#16262e", grass="#6a6f72", foliage="#5f6668", temp=.2, fog_end=150, particle=("white_ash", .006), loop="ambient.crimson_forest.loop"),
        "helheim_cave": dict(sky_color="#0d1a1c", fog_color="#16282b", water="#16262e", grass="#6a6f72", foliage="#5f6668", temp=.2, fog_end=110, particle=("ash", .01), loop="ambient.basalt_deltas.loop"),
    }),
    "jotunheim": dict(min_y=-64, height=448, time=None, biomes={
        "jotunheim": dict(sky_color="#7aa7e8", fog_color="#cadbec", water="#3a63b8", grass="#7f9f72", foliage="#6f8f64", temp=.1, rain=True, music="music.overworld.grove"),
        "jotunheim_wolf": dict(sky_color="#8ba4c8", fog_color="#d5e0ec", water="#3a55a8", grass="#80a890", foliage="#70987c", temp=-.6, rain=True, fog_end=170, music="music.overworld.snowy_slopes"),
        "jotunheim_tiger": dict(sky_color="#86b4e8", fog_color="#d0dfe0", water="#3a7fb8", grass="#8fae5a", foliage="#7c9c4c", temp=.4, rain=True, music="music.overworld.meadow"),
        "jotunheim_giant": dict(sky_color="#93a9c0", fog_color="#d0d0cc", water="#4a6f98", grass="#90986a", foliage="#80885c", temp=.2, rain=True, music="music.overworld.stony_peaks"),
        "jotunheim_pass": dict(sky_color="#7c8fae", fog_color="#b8c4d2", water="#3a55a8", grass="#7f9a86", foliage="#6f8a76", temp=-.3, rain=True, fog_end=150),
        "jotunheim_peak": dict(sky_color="#6f9cf0", fog_color="#e2edfa", water="#3d57d6", grass="#80a890", foliage="#70987c", temp=-.8, rain=True, music="music.overworld.frozen_peaks"),
    }),
    "muspelheim": dict(min_y=-64, height=384, time=13000, stars=0.0, ambient=.12, dark="#46342c", skylight="#ffb08a", light=.85, biomes={
        "muspelheim": dict(sky_color="#5a1408", fog_color="#a3482a", water="#7a3a2a", grass="#7a6a4a", foliage="#7a5a3a", temp=2.0, fog_end=230, particle=("ash", .05), loop="ambient.basalt_deltas.loop", amb=(.52, .36, .32), sunc=(.42, .22, .12), blockc=(1.0, .62, .32), fog=1 / 480, music="music.nether.basalt_deltas"),
        "muspelheim_lava": dict(sky_color="#6a1806", fog_color="#b8481c", water="#7a3a2a", grass="#7a6a4a", foliage="#7a5a3a", temp=2.0, fog_end=170, particle=("lava", .0015), loop="ambient.basalt_deltas.loop", music="music.nether.nether_wastes"),
        "muspelheim_volcano": dict(sky_color="#3a0a04", fog_color="#7a220c", water="#7a3a2a", grass="#7a6a4a", foliage="#7a5a3a", temp=2.0, fog_end=150, particle=("white_ash", .06), loop="ambient.nether_wastes.loop"),
    }),
    "asgard": dict(bright=11, min_y=-64, height=384, time=1200, stars=.25, dark="#2c2a26", biomes={
        "asgard": dict(sky_color="#5c93ff", fog_color="#ffe9c2", water="#4fb4f0", grass="#93c65a", foliage="#8cbf52", temp=.7, sunc=(.66, .58, .42), amb=(.52, .52, .58), particle=("end_rod", .0003), music="music.overworld.meadow"),
        "asgard_bifrost": dict(sky_color="#5a6fe8", fog_color="#e8d0ff", water="#4fb4f0", grass="#93c65a", foliage="#8cbf52", temp=.7, particle=("end_rod", .0015), music="music.overworld.cherry_grove"),
    }),
}
NAMES = dict(midgard="미드가르드", alfheim="알브헤임", nidavellir="니다벨리르", vanaheim="바나헤임", niflheim="니플헤임", helheim="헬", jotunheim="요툰헤임", muspelheim="무스펠헤임", asgard="아스가르드")


def looks_for(w):
    v = LOOKS[w.name]
    return [dict(v["biomes"][b], dark=v.get("dark", "#0a0a0a")) for b in w.biomes]


def biome_json(v):
    a = {"minecraft:visual/sky_color": v["sky_color"], "minecraft:visual/fog_color": v["fog_color"], "minecraft:visual/water_fog_color": v["water"],
         "minecraft:audio/background_music": {"default": {"min_delay": 6000, "max_delay": 18000, "sound": "minecraft:" + v.get("music", "music.game")}}}
    if "fog_end" in v:
        a["minecraft:visual/fog_start_distance"] = 4.0
        a["minecraft:visual/fog_end_distance"] = float(v["fog_end"])
    if "particle" in v:
        a["minecraft:visual/ambient_particles"] = {"modifier": "append", "argument": [{"particle": {"type": "minecraft:" + v["particle"][0]}, "probability": v["particle"][1]}]}
    if "loop" in v: a["minecraft:audio/ambient_sounds"] = {"loop": "minecraft:" + v["loop"]}
    return {"attributes": a, "carvers": [], "features": [], "downfall": .5, "temperature": v["temp"], "has_precipitation": v.get("rain", False),
            "effects": {"water_color": v["water"], "grass_color": v["grass"], "foliage_color": v["foliage"]}}


def dimension_type(name):
    v = LOOKS[name]
    first = next(iter(v["biomes"].values()))
    a = {"minecraft:gameplay/bed_rule": {"can_set_spawn": "never", "can_sleep": "never"}, "minecraft:visual/cloud_height": 280.0, "minecraft:visual/cloud_color": "#ccffffff",
         "minecraft:visual/sky_color": first["sky_color"], "minecraft:visual/fog_color": first["fog_color"],
         "minecraft:visual/ambient_light_color": v.get("dark", "#0a0a0a"), "minecraft:visual/sky_light_color": v.get("skylight", "#ffffff")}
    d = {"ambient_light": v.get("ambient", 0.0), "attributes": a, "coordinate_scale": 1.0, "has_ceiling": v.get("ceiling", False), "has_ender_dragon_fight": False, "has_skylight": v.get("sky", True),
         "height": v["height"], "logical_height": v["height"], "min_y": v["min_y"], "infiniburn": "#minecraft:infiniburn_overworld", "monster_spawn_block_light_limit": 0, "monster_spawn_light_level": 0}
    if v["time"] if "time" in v else False:
        # 시간이 멈춘 세계. 해와 달의 자리, 빛의 세기를 정해 둔다
        t = v["time"] % 24000
        day = t < 12500 or t > 23500
        d["has_fixed_time"] = True
        angle = ((t / 24000 - .25) % 1) * 360
        a["minecraft:visual/sun_angle"] = round(angle, 2)
        a["minecraft:visual/moon_angle"] = round((angle + 180) % 360, 2)
        a["minecraft:visual/star_brightness"] = v.get("stars", 0.0)
        a["minecraft:visual/sky_light_factor"] = v.get("light", 1.0 if day else .55)
        a["minecraft:gameplay/sky_light_level"] = 15.0
        if name in ("helheim", "muspelheim"): a["minecraft:visual/cloud_color"] = "#00000000"
    elif v.get("sky", True):
        d["default_clock"] = "minecraft:overworld"
        d["timelines"] = "#minecraft:in_overworld"
    else:
        d["has_fixed_time"] = True
        d["skybox"] = "none"
        a["minecraft:visual/sky_light_factor"] = 0.0
        a["minecraft:visual/cloud_color"] = "#00000000"
    return d


def write_datapack(root):
    """미드가르드는 서버의 기본 세계라서 생물 군계만 넣는다."""
    def put(p, v):
        p = os.path.join(root, p)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, "w", encoding="utf-8") as f: json.dump(v, f, ensure_ascii=False, indent=2)
    put("pack.mcmeta", {"pack": {"description": "아홉 세계", "min_format": [121, 0], "max_format": [121, 0]}})
    for name, v in LOOKS.items():
        for b, q in v["biomes"].items(): put(f"data/rpg/worldgen/biome/{b}.json", biome_json(q))
        if name == "midgard": continue
        put(f"data/rpg/dimension_type/{name}.json", dimension_type(name))
        put(f"data/rpg/dimension/{name}.json", {"type": f"rpg:{name}", "generator": {"type": "minecraft:flat", "settings": {"biome": f"rpg:{name}", "layers": [], "structure_overrides": []}}})


SMALL = ("alfheim", "nidavellir", "helheim", "asgard")      # 768칸. 나머지는 1024칸
RULES = dict(random_tick_speed=0, fire_spread_radius_around_player=0, max_snow_accumulation_height=0, spread_vines="false", mob_griefing="false", spawn_mobs="false", spawn_phantoms="false",
             spawn_patrols="false", spawn_wandering_traders="false", raids="false", respawn_radius=0, allow_entering_nether_using_portals="false")


def commands(spawn):
    """처음 한 번 넣는 콘솔 명령어. 게임 규칙과 세계 경계는 세계마다 따로 저장된다."""
    out = [f"execute in minecraft:overworld run setworldspawn {spawn[0]} {spawn[1]} {spawn[2]} {spawn[3]} 0"]
    for name in LOOKS:
        at = "execute in " + ("minecraft:overworld" if name == "midgard" else f"rpg:{name}") + " run "
        out += [at + f"gamerule {k} {v}" for k, v in RULES.items()]
        out += [at + "worldborder center 0.0 0.0", at + f"worldborder set {764 if name in SMALL else 1020}"]
    return out + ["save-all flush"]
