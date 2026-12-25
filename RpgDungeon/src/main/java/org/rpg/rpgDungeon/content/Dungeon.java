package org.rpg.rpgDungeon.content;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;

import java.util.List;

/**
 * 들어갈 수 있는 던전.
 *
 * @param levels     화면에 보일 레벨
 * @param gate       입구. 정하지 않았으면 null이고 어디서나 들어간다
 * @param boss       보스. 없으면 null
 * @param waves      보스보다 먼저 나오는 무리
 * @param time       제한 시간(틱). 0이면 없다
 * @param puzzle     싸우는 대신 풀 수 있는 퍼즐. 없으면 null
 * @param world      끄는 불씨의 세계. 불씨가 아니면 null
 * @param record     깨면 RpgCore에 한 번만 남기는 출처. 없으면 null
 * @param rewards    record와 함께 한 번만 주는 보상
 * @param ragnarok   깨면 결말을 정하는지
 */
public record Dungeon(String id, String name, Kind kind, Material icon, List<String> description, String room, int minPlayers, int maxPlayers,
                      String levels, Gate gate, ConditionSet conditions, String boss, List<Wave> waves, int time, Puzzle puzzle, String world,
                      String record, RewardSet rewards, boolean ragnarok) {

    public enum Kind {
        BOSS("보스 던전", Material.DRAGON_HEAD), EMBER("불씨", Material.CAMPFIRE), TRIAL("시험", Material.NETHER_STAR);

        private final String displayName;
        private final Material icon;

        Kind(String displayName, Material icon) {
            this.displayName = displayName;
            this.icon = icon;
        }

        public String displayName() {
            return displayName;
        }

        public String id() {
            return Step.idOf(this);
        }
    }

    /** 맵에 있는 입구. */
    public record Gate(String world, double x, double y, double z) {
        static Gate read(ConfigurationSection section) {
            if (section == null) return null;
            Point point = Point.read(section.getParent(), section.getName());
            return new Gate(Yaml.text(section, "world"), point.x(), point.y(), point.z());
        }

        public boolean isNear(Location location, double range) {
            if (location.getWorld() == null || !location.getWorld().getName().equals(world)) return false;
            double dx = location.getX() - x;
            double dy = location.getY() - y;
            double dz = location.getZ() - z;
            return dx * dx + dy * dy + dz * dz <= range * range;
        }

        public String describe() {
            return (int) Math.floor(x) + ", " + (int) Math.floor(y) + ", " + (int) Math.floor(z);
        }
    }

    /** @param mobs 차례로 돌아가며 나온다 */
    public record Wave(List<String> mobs, int count, int level) {
        static Wave read(ConfigurationSection section) {
            List<String> mobs = section.getStringList("mobs");
            if (mobs.isEmpty()) throw new IllegalArgumentException("무리에 나올 몬스터를 골라 주세요");
            return new Wave(List.copyOf(mobs), Yaml.whole(section, "count", mobs.size(), 1, 50), Yaml.whole(section, "level", 1, 1, 1000));
        }
    }

    public boolean hasBattle() {
        return boss != null || !waves.isEmpty();
    }

    static Dungeon read(String id, ConfigurationSection section, RpgCoreApi core, Content content) {
        Kind kind = Step.find(Kind.class, section.getString("kind", Kind.BOSS.id()), "던전 종류");
        int[] players = Yaml.range(section, "players", kind == Kind.BOSS ? 4 : 1, kind == Kind.TRIAL ? 1 : 8, 1, 8);
        ConfigurationSection puzzle = section.getConfigurationSection("puzzle");
        String record = Yaml.optional(section, "record");
        RewardSet rewards = Yaml.rewards(core, section.getList("rewards"));
        if (record == null && !rewards.rewards().isEmpty()) throw new IllegalArgumentException("한 번만 주는 보상을 쓰려면 record에 남길 기록의 이름을 적어 주세요");
        return new Dungeon(id, Yaml.text(section, "name"), kind, Yaml.material(section, "icon", kind.icon), Yaml.lines(section, "description"),
                Yaml.reference(section, "room", "방", content.rooms()), players[0], players[1], section.getString("levels", ""),
                Gate.read(section.getConfigurationSection("gate")), Yaml.conditions(core, section.getList("conditions")),
                Yaml.reference(section, "boss", "보스", content.bosses()), Yaml.list(section, "waves", Wave::read),
                Yaml.whole(section, "minutes", 0, 0, 600) * 60 * Yaml.SECOND, puzzle == null || puzzle.getKeys(false).isEmpty() ? null : Puzzle.read(puzzle),
                Yaml.optional(section, "world"), record, rewards, section.getBoolean("ragnarok"));
    }

    /** 아직 들어갈 수 없는 이유. 들어갈 수 있으면 null. */
    public String problem(Content content) {
        if (room == null) return "방을 정하지 않았습니다";
        Room found = content.rooms().get(room);
        if (found == null) return "방이 잠겨 있습니다: " + room;
        if (found.problem() != null) return "방 " + found.name() + ": " + found.problem();
        if (!hasBattle() && puzzle == null) return "보스나 퍼즐을 정하지 않았습니다";
        if (boss != null && content.bosses().get(boss) == null) return "보스가 잠겨 있습니다: " + boss;
        if (puzzle != null && puzzle.problem() != null) return "퍼즐의 " + puzzle.problem();
        if (kind == Kind.EMBER && world == null) return "어느 세계의 불씨인지 정하지 않았습니다";
        if (kind == Kind.TRIAL && record == null) return "남길 기록을 정하지 않았습니다";
        return null;
    }
}
