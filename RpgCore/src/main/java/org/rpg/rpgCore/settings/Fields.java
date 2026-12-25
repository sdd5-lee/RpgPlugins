package org.rpg.rpgCore.settings;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.NumberConversions;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.Menu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 설정 창의 칸을 만든다. {@code path}는 설정 파일의 자리, {@code help}는 창에 보여 줄 설명이다.
 * 여기서 거르지 못한 잘못된 값은 {@link ConfigFile}이 저장하기 전에 거절한다.
 */
public final class Fields {

    private static final String NOTHING = "없음";
    /** 이보다 많으면 눌러서 넘기지 않고 목록에서 고른다. */
    private static final int MAX_CYCLE = 8;
    private static final double PRECISION = 10_000;

    private Fields() {
    }

    // ==========================================
    // 값 하나
    // ==========================================

    public static Field integer(String path, String name, int fallback, int min, int max, String... help) {
        return new NumberField(path, name, (double) fallback, 1, min, max, true, null, help);
    }

    /** 채팅으로만 바꾸는 정수. 유저의 레벨이나 포인트처럼 되돌릴 수 없는 것이 잘못 눌러서 바뀌지 않게 할 때 쓴다. */
    public static Field typed(String path, String name, int fallback, int min, int max, String... help) {
        return new NumberField(path, name, (double) fallback, 0, min, max, true, null, help);
    }

    /** @param step 한 번 누를 때 바뀌는 크기 */
    public static Field decimal(String path, String name, double fallback, double step, double min, double max, String... help) {
        return new NumberField(path, name, fallback, step, min, max, false, null, help);
    }

    /** 0이면 파일에서 지우는 숫자. {@code none}은 0일 때 보여 줄 글자. */
    public static Field optional(String path, String name, double step, double min, double max, String none, String... help) {
        return new NumberField(path, name, null, step, min, max, false, none, help);
    }

    private static final class NumberField extends ValueField {
        private final Double fallback;
        /** 0이면 채팅으로만 바꾼다. */
        private final double step;
        private final double min;
        private final double max;
        private final boolean whole;
        private final String none;

        private NumberField(String path, String name, Double fallback, double step, double min, double max, boolean whole, String none, String... help) {
            super(path, name, help);
            this.fallback = fallback;
            this.step = step;
            this.min = min;
            this.max = max;
            this.whole = whole;
            this.none = none;
        }

        private double now(ConfigurationSection section) {
            return section.getDouble(path, fallback == null ? 0 : fallback);
        }

        @Override
        String value(ConfigurationSection now) {
            return none != null && now(now) == 0 ? "§7" + none : Sections.number(now(now));
        }

        @Override
        Material material(ConfigurationSection now) {
            return none != null && now(now) == 0 ? Material.GRAY_DYE : Material.PAPER;
        }

        @Override
        List<String> controls() {
            if (step == 0) return List.of("§8클릭: 채팅으로 입력");
            return List.of("§8왼쪽 +" + Sections.number(step) + " · 오른쪽 -" + Sections.number(step) + " · 쉬프트 10배",
                    none == null ? TYPE_HELP : "§8Q: 직접 입력 · F: " + none);
        }

        private void set(ConfigurationSection section, double value) {
            section.set(path, none != null && value == 0 ? null : Sections.compact(value));
        }

        @Override
        protected void click(SettingsMenu menu, Player player, ClickType click) {
            if (step == 0 || click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
                menu.ask(player, name + "에 넣을 숫자를 입력하세요.", text -> {
                    double value = parse(text);
                    menu.node().change(section -> set(section, value));
                });
            } else if (click == ClickType.SWAP_OFFHAND) {
                menu.change(player, section -> set(section, fallback == null ? 0 : fallback));
            } else if (click.isLeftClick() || click.isRightClick()) {
                double delta = (click.isRightClick() ? -step : step) * (click.isShiftClick() ? 10 : 1);
                menu.change(player, section -> set(section, Math.clamp(round(now(section) + delta), min, max)));
            }
        }

        private double parse(String text) {
            double value;
            try {
                value = Double.parseDouble(text.replace(",", ""));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("숫자가 아닙니다: " + text);
            }
            if (!(value >= min && value <= max)) {
                throw new IllegalArgumentException(name + "에는 " + Sections.number(min) + "부터 " + Sections.number(max) + "까지 쓸 수 있습니다.");
            }
            if (whole && value != Math.rint(value)) throw new IllegalArgumentException(name + "에는 정수만 쓸 수 있습니다.");
            return round(value);
        }

        private static double round(double value) {
            return Math.round(value * PRECISION) / PRECISION;
        }

        @Override
        protected void fill(ConfigurationSection draft) {
            if (fallback != null && !draft.contains(path)) set(draft, fallback);
        }
    }

    public static Field toggle(String path, String name, boolean fallback, String... help) {
        return new ValueField(path, name, help) {
            @Override
            String value(ConfigurationSection now) {
                return now.getBoolean(path, fallback) ? "§a켜짐" : "§7꺼짐";
            }

            @Override
            Material material(ConfigurationSection now) {
                return now.getBoolean(path, fallback) ? Material.LIME_DYE : Material.GRAY_DYE;
            }

            @Override
            List<String> controls() {
                return List.of(CLICK_HELP);
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                menu.change(player, section -> section.set(path, !section.getBoolean(path, fallback)));
            }
        };
    }

    /** @param fallback 적지 않았을 때의 값. null이면 꼭 적어야 하는 값 */
    public static Field text(String path, String name, String fallback, String... help) {
        return text(path, name, fallback, null, help);
    }

    /** 꼭 있어야 하는 글자. {@code first}는 새로 만들 때 넣는 값이다. */
    public static Field required(String path, String name, String first, String... help) {
        return text(path, name, null, first, help);
    }

    private static Field text(String path, String name, String fallback, String first, String... help) {
        return new ValueField(path, name, help) {
            @Override
            String value(ConfigurationSection now) {
                String text = now.getString(path, fallback);
                return text == null ? "§c입력해 주세요" : text.isEmpty() ? "§7" + NOTHING : text;
            }

            @Override
            Material material(ConfigurationSection now) {
                return Material.NAME_TAG;
            }

            @Override
            List<String> controls() {
                return List.of("§8클릭: 채팅으로 입력. &로 색을 넣을 수 있습니다");
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                String question = name + "에 넣을 글자를 입력하세요." + (fallback == null ? "" : " 비우려면 '" + NOTHING + "'을 입력하세요.");
                menu.ask(player, question, text -> menu.node().change(section ->
                        section.set(path, fallback != null && text.equals(NOTHING) ? "" : text)));
            }

            @Override
            protected void fill(ConfigurationSection draft) {
                complete(draft);
            }

            @Override
            protected void complete(ConfigurationSection section) {
                if (first != null && !section.contains(path)) section.set(path, first);
            }
        };
    }

    /** 설명처럼 여러 줄인 글자. */
    public static Field lines(String path, String name, String... help) {
        return new ValueField(path, name, help) {
            @Override
            String value(ConfigurationSection now) {
                int count = now.getStringList(path).size();
                return count == 0 ? "§7" + NOTHING : count + "줄";
            }

            @Override
            List<String> details(ConfigurationSection now) {
                return now.getStringList(path).stream().map(line -> "§f" + line).toList();
            }

            @Override
            Material material(ConfigurationSection now) {
                return Material.WRITABLE_BOOK;
            }

            @Override
            List<String> controls() {
                return List.of("§8클릭: 채팅으로 입력. 줄은 | 로 나눕니다");
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                menu.ask(player, name + "을(를) 입력하세요. 줄은 | 로 나누고, 지우려면 '" + NOTHING + "'을 입력하세요.",
                        text -> menu.node().change(section -> section.set(path, text.equals(NOTHING) ? List.of()
                                : Arrays.stream(text.split("\\|")).map(String::strip).toList())));
            }
        };
    }

    /**
     * 정해진 것 중 하나.
     *
     * @param fallback 적지 않았을 때의 값. null이면 꼭 골라야 하는 값
     * @param options  파일에 적는 이름과 보여 줄 이름
     */
    public static Field choice(String path, String name, String fallback, Supplier<Map<String, String>> options, String... help) {
        return choice(path, name, fallback, options, SettingsMenu::change, help);
    }

    /** 고른 값에 따라 창의 다른 칸이 바뀌는 것. 바꾸면 새 종류에 꼭 필요한 값을 함께 채운다. */
    public static Field kind(String path, String name, String fallback, Supplier<Map<String, String>> options, String... help) {
        return choice(path, name, fallback, options, SettingsMenu::changeKind, help);
    }

    private interface Change {
        void apply(SettingsMenu menu, Player player, Consumer<ConfigurationSection> edit);
    }

    private static Field choice(String path, String name, String fallback, Supplier<Map<String, String>> options, Change change, String... help) {
        return new ValueField(path, name, help) {
            @Override
            String value(ConfigurationSection now) {
                String value = now.getString(path, fallback);
                return value == null ? "§c골라 주세요" : options.get().getOrDefault(value, value);
            }

            @Override
            List<String> details(ConfigurationSection now) {
                Map<String, String> all = options.get();
                if (all.size() > MAX_CYCLE) return List.of();
                String value = now.getString(path, fallback);
                List<String> result = new ArrayList<>();
                all.forEach((id, label) -> result.add((id.equals(value) ? "§a▶ " : "§8· ") + label));
                return result;
            }

            @Override
            Material material(ConfigurationSection now) {
                return Material.COMPASS;
            }

            @Override
            List<String> controls() {
                return List.of(options.get().size() > MAX_CYCLE ? "§8클릭: 목록에서 고르기" : "§8왼쪽 다음 · 오른쪽 이전");
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                List<String> ids = new ArrayList<>(options.get().keySet()); // 아직 고르지 않았으면 null을 찾는다
                if (ids.isEmpty()) throw new IllegalArgumentException("고를 수 있는 것이 없습니다.");
                if (ids.size() > MAX_CYCLE) {
                    new ChoiceMenu(menu.plugin(), "§8" + name, options.get(), id -> change.apply(menu, player, section -> section.set(path, id)),
                            menu.returnTo(player)).open(player);
                    return;
                }
                change.apply(menu, player, section -> section.set(path,
                        ids.get(Math.floorMod(ids.indexOf(section.getString(path, fallback)) + (click.isRightClick() ? -1 : 1), ids.size()))));
            }

            @Override
            protected void fill(ConfigurationSection draft) {
                if (fallback != null && !draft.contains(path)) draft.set(path, fallback);
            }

            @Override
            protected void complete(ConfigurationSection section) {
                Map<String, String> all = options.get();
                if (!all.isEmpty() && !all.containsKey(section.getString(path, fallback))) section.set(path, all.keySet().iterator().next());
            }
        };
    }

    /** 목록에서 고르거나 직접 적는 글자. 목록에 없는 것도 쓸 수 있을 때 쓴다. */
    public static Field suggest(String path, String name, String fallback, Supplier<Map<String, String>> options, String... help) {
        return new ValueField(path, name, help) {
            @Override
            String value(ConfigurationSection now) {
                String value = now.getString(path, fallback);
                return value == null ? "§c골라 주세요" : value.isEmpty() ? "§7" + NOTHING : options.get().getOrDefault(value, value);
            }

            @Override
            Material material(ConfigurationSection now) {
                return Material.COMPASS;
            }

            @Override
            List<String> controls() {
                return List.of("§8클릭: 목록에서 고르기", "§8Q: 직접 입력" + (fallback == null ? "" : " · F: 비우기"));
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
                    menu.ask(player, name + "에 넣을 글자를 입력하세요.", text -> menu.node().change(section -> section.set(path, text)));
                } else if (click == ClickType.SWAP_OFFHAND) {
                    if (fallback != null) menu.change(player, section -> section.set(path, null));
                } else {
                    new ChoiceMenu(menu.plugin(), "§8" + name, options.get(), id -> menu.change(player, section -> section.set(path, id)),
                            menu.returnTo(player)).open(player);
                }
            }

            @Override
            protected void complete(ConfigurationSection section) {
                Map<String, String> all = options.get();
                if (fallback == null && !section.contains(path) && !all.isEmpty()) section.set(path, all.keySet().iterator().next());
            }
        };
    }

    /** 바닐라 아이템 종류. 자기 인벤토리에서 고른다. */
    public static Field material(String path, String name, Material fallback, String... help) {
        return new ValueField(path, name, help) {
            private Material now(ConfigurationSection section) {
                Material material = Material.matchMaterial(section.getString(path, ""));
                return material == null || !material.isItem() || material.isAir() ? fallback : material;
            }

            @Override
            String value(ConfigurationSection now) {
                return now.getString(path, fallback.name());
            }

            @Override
            Material material(ConfigurationSection now) {
                return now(now);
            }

            @Override
            List<String> controls() {
                return List.of("§8클릭: 아래 인벤토리에서 고르기");
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                menu.pick(player, item -> menu.node().change(section -> section.set(path, item.getType().name())));
            }

            @Override
            protected void fill(ConfigurationSection draft) {
                if (!draft.contains(path)) draft.set(path, fallback.name());
            }
        };
    }

    /** RpgCore의 아이템 이름. 예: minecraft:bread, rpgitem:uruz_1 */
    public static Field item(String path, String name, String fallback, String... help) {
        return new ValueField(path, name, help) {
            @Override
            String value(ConfigurationSection now) {
                return now.getString(path, fallback);
            }

            @Override
            Material material(ConfigurationSection now) {
                Material material = Material.matchMaterial(now.getString(path, fallback));
                return material == null || !material.isItem() || material.isAir() ? Material.CHEST : material;
            }

            @Override
            List<String> controls() {
                return List.of("§8클릭: 아래 인벤토리에서 고르기", "§8Q: 이름을 직접 입력");
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
                    menu.ask(player, "아이템 이름을 입력하세요. 예: minecraft:bread, rpgitem:uruz_1", text -> set(menu, text));
                } else {
                    menu.pick(player, item -> set(menu, itemId(menu.editing().core(), item)));
                }
            }

            private void set(SettingsMenu menu, String id) {
                menu.editing().core().createItems(id, 1); // 없는 아이템이면 여기서 거절한다
                menu.node().change(section -> section.set(path, id));
            }

            @Override
            protected void fill(ConfigurationSection draft) {
                if (!draft.contains(path)) draft.set(path, fallback);
            }
        };
    }

    /** @throws IllegalArgumentException 이름으로 다시 만들 수 없는 아이템이면 */
    public static String itemId(RpgCoreApi core, ItemStack item) {
        String id = core.findItemId(item);
        if (id == null) throw new IllegalArgumentException("다시 만들 수 없는 아이템입니다. 이름이나 인챈트를 붙인 아이템은 /장비관리 재료등록으로 먼저 등록해 주세요.");
        return id;
    }

    /** 한 곳. {@code world, x, y, z, yaw, pitch}로 적고, 지금 서 있는 곳으로 정한다. */
    public static Field place(String path, String name, String... help) {
        return new ValueField(path, name, help) {
            private void set(ConfigurationSection section, Location place) {
                section.set(path + ".world", place == null ? null : place.getWorld().getName());
                section.set(path + ".x", place == null ? null : place.getX());
                section.set(path + ".y", place == null ? null : place.getY());
                section.set(path + ".z", place == null ? null : place.getZ());
                section.set(path + ".yaw", place == null ? null : (double) place.getYaw());
                section.set(path + ".pitch", place == null ? null : (double) place.getPitch());
            }

            @Override
            String value(ConfigurationSection now) {
                String world = now.getString(path + ".world");
                return world == null ? "§7정하지 않음" : world + " " + NumberConversions.floor(now.getDouble(path + ".x")) + ", "
                        + NumberConversions.floor(now.getDouble(path + ".y")) + ", " + NumberConversions.floor(now.getDouble(path + ".z"));
            }

            @Override
            Material material(ConfigurationSection now) {
                return now.contains(path + ".world") ? Material.FILLED_MAP : Material.GRAY_DYE;
            }

            @Override
            List<String> controls() {
                return List.of("§8클릭: 지금 서 있는 곳으로 정하기 · F: 지우기");
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                if (click == ClickType.SWAP_OFFHAND) menu.change(player, section -> set(section, null));
                else if (click == ClickType.LEFT) menu.change(player, section -> set(section, player.getLocation()));
            }
        };
    }

    /** {@code [최소, 최대]}. 채팅으로 1~10처럼 적는다. */
    public static Field range(String path, String name, int min, int max, String... help) {
        return new ValueField(path, name, help) {
            @Override
            String value(ConfigurationSection now) {
                List<String> range = Sections.list(now, path).stream().map(String::valueOf).distinct().toList();
                return range.isEmpty() ? "§c입력해 주세요" : String.join("~", range);
            }

            @Override
            Material material(ConfigurationSection now) {
                return Material.PAPER;
            }

            @Override
            List<String> controls() {
                return List.of("§8클릭: 채팅으로 입력. 예: 1~10");
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                menu.ask(player, name + "을(를) 입력하세요. 예: 1~10", text -> {
                    List<Integer> range = parse(text);
                    menu.node().change(section -> section.set(path, range));
                });
            }

            private List<Integer> parse(String text) {
                String[] parts = text.split("~", 2);
                int low;
                int high;
                try {
                    low = Integer.parseInt(parts[0].strip());
                    high = Integer.parseInt(parts[parts.length - 1].strip());
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("5나 1~10처럼 정수로 적어 주세요: " + text);
                }
                if (low < min || high > max || low > high) throw new IllegalArgumentException(name + "에는 " + min + "부터 " + max + "까지, 작은 수를 먼저 적습니다: " + text);
                return List.of(low, high);
            }
        };
    }

    // ==========================================
    // 여러 값
    // ==========================================

    /** 정해진 것 중 여러 개. */
    public static Field choices(String path, String name, Supplier<Map<String, String>> options, String... help) {
        return choices(path, name, NOTHING, options, help);
    }

    /** 하나도 고르지 않으면 모두라는 뜻인 것. */
    public static Field choicesOrAll(String path, String name, Supplier<Map<String, String>> options, String... help) {
        return choices(path, name, "모두", options, help);
    }

    private static Field choices(String path, String name, String empty, Supplier<Map<String, String>> options, String... help) {
        return new ValueField(path, name, help) {
            @Override
            String value(ConfigurationSection now) {
                List<String> chosen = now.getStringList(path);
                Map<String, String> all = options.get();
                return chosen.isEmpty() ? "§7" + empty : String.join(", ", chosen.stream().map(id -> all.getOrDefault(id, id)).toList());
            }

            @Override
            Material material(ConfigurationSection now) {
                return Material.CHEST_MINECART;
            }

            @Override
            List<String> controls() {
                return List.of("§8클릭: 고르기");
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                List<Field> toggles = new ArrayList<>();
                Map<String, String> all = new LinkedHashMap<>(options.get());
                menu.node().get().getStringList(path).forEach(id -> all.putIfAbsent(id, id)); // 파일에 직접 적은 것도 끌 수 있게 한다
                all.forEach((id, label) -> toggles.add(new ChoiceToggle(path, id, label)));
                new SettingsMenu(menu.editing(), "§8" + name, menu.node(), toggles, menu.returnTo(player)).open(player);
            }
        };
    }

    private static final class ChoiceToggle extends Field {
        private final String path;
        private final String id;
        private final String label;

        private ChoiceToggle(String path, String id, String label) {
            this.path = path;
            this.id = id;
            this.label = label;
        }

        @Override
        protected ItemStack icon(ConfigurationSection now) {
            boolean on = now.getStringList(path).contains(id);
            return Menu.button(on ? Material.LIME_DYE : Material.GRAY_DYE, (on ? "§a" : "§7") + label, List.of("§8클릭: 켜고 끄기"));
        }

        @Override
        protected void click(SettingsMenu menu, Player player, ClickType click) {
            menu.change(player, section -> {
                List<String> chosen = new ArrayList<>(section.getStringList(path));
                if (!chosen.remove(id)) chosen.add(id);
                section.set(path, chosen.isEmpty() ? null : chosen);
            });
        }
    }

    /** 채팅으로 하나씩 더하는 글자 목록. */
    public static Field texts(String path, String name, String... help) {
        return new TextsField(path, name, TextListMenu.Kind.TEXT, help);
    }

    /** 바닐라 아이템 종류의 목록. 인벤토리에서 고르거나 {@code *_SWORD}처럼 직접 적는다. */
    public static Field materials(String path, String name, String... help) {
        return new TextsField(path, name, TextListMenu.Kind.MATERIAL, help);
    }

    /** RpgCore의 아이템 이름의 목록. 인벤토리에서 고른다. */
    public static Field items(String path, String name, String... help) {
        return new TextsField(path, name, TextListMenu.Kind.ITEM, help);
    }

    private static final class TextsField extends ValueField {
        private final TextListMenu.Kind kind;

        private TextsField(String path, String name, TextListMenu.Kind kind, String... help) {
            super(path, name, help);
            this.kind = kind;
        }

        @Override
        String value(ConfigurationSection now) {
            List<String> all = now.getStringList(path);
            return all.isEmpty() ? "§7" + NOTHING : all.size() <= 5 ? String.join(", ", all) : all.size() + "개";
        }

        @Override
        Material material(ConfigurationSection now) {
            return kind == TextListMenu.Kind.TEXT ? Material.BOOKSHELF : Material.CHEST;
        }

        @Override
        List<String> controls() {
            return List.of("§8클릭: 더하고 빼기");
        }

        @Override
        protected void click(SettingsMenu menu, Player player, ClickType click) {
            new TextListMenu(menu.editing(), "§8" + name, menu.node(), path, kind, menu.returnTo(player)).open(player);
        }
    }

    /** I, II, III단계의 숫자 3개. 하나만 적혀 있으면 셋이 같다. */
    public static Field tiers(String path, String name, double fallback, double step, double min, double max, String... help) {
        return new TiersField(path, name, fallback, step, min, max, help);
    }

    /** 모두 0이면 파일에서 지우는 숫자 3개. */
    public static Field optionalTiers(String path, String name, double step, double min, double max, String... help) {
        return new TiersField(path, name, null, step, min, max, help);
    }

    private static final class TiersField extends ValueField {
        private static final List<String> TIERS = List.of("1", "2", "3");
        private final Double fallback;
        private final double step;
        private final double min;
        private final double max;

        private TiersField(String path, String name, Double fallback, double step, double min, double max, String... help) {
            super(path, name, help);
            this.fallback = fallback;
            this.step = step;
            this.min = min;
            this.max = max;
        }

        private ConfigurationSection read(ConfigurationSection parent) {
            Object raw = parent.get(path);
            ConfigurationSection result = Sections.copy(null);
            for (int i = 0; i < TIERS.size(); i++) {
                Object value = raw instanceof List<?> list && i < list.size() ? list.get(i) : raw;
                result.set(TIERS.get(i), value instanceof Number number ? number : (Number) (fallback == null ? 0 : fallback));
            }
            return result;
        }

        private void write(ConfigurationSection parent, ConfigurationSection edited) {
            List<Number> values = TIERS.stream().map(tier -> Sections.compact(edited.getDouble(tier))).toList();
            parent.set(path, fallback == null && values.stream().allMatch(value -> value.doubleValue() == 0) ? null : values);
        }

        @Override
        String value(ConfigurationSection now) {
            if (fallback == null && !now.contains(path)) return "§7" + NOTHING;
            ConfigurationSection values = read(now);
            return String.join(" / ", TIERS.stream().map(tier -> Sections.number(values.getDouble(tier))).toList());
        }

        @Override
        Material material(ConfigurationSection now) {
            return now.contains(path) ? Material.MAP : Material.GRAY_DYE;
        }

        @Override
        List<String> controls() {
            return List.of("§8I / II / III단계. 클릭하면 고칩니다");
        }

        @Override
        protected void click(SettingsMenu menu, Player player, ClickType click) {
            List<Field> fields = TIERS.stream().map(tier -> decimal(tier, "I".repeat(Integer.parseInt(tier)) + "단계", fallback == null ? 0 : fallback, step, min, max)).toList();
            new SettingsMenu(menu.editing(), "§8" + name, new MappedNode(menu.node(), this::read, this::write), fields, menu.returnTo(player)).open(player);
        }

        @Override
        protected void fill(ConfigurationSection draft) {
            if (fallback != null && !draft.contains(path)) write(draft, read(draft));
        }
    }

    // ==========================================
    // 다른 창
    // ==========================================

    /** 아래 묶음을 고치는 창. */
    public static Field page(String path, String name, Material icon, List<Field> fields, String... help) {
        return button(icon, name, now -> summary(fields, Sections.copy(now.getConfigurationSection(path))),
                (menu, player) -> new SettingsMenu(menu.editing(), "§8" + name, menu.node().child(path), fields, menu.returnTo(player)).open(player), help);
    }

    /** 같은 묶음의 값을 창만 나누어 보여 준다. */
    public static Field group(String name, Material icon, List<Field> fields, String... help) {
        return button(icon, name, now -> summary(fields, now),
                (menu, player) -> new SettingsMenu(menu.editing(), "§8" + name, menu.node(), fields, menu.returnTo(player)).open(player), help);
    }

    /** 이름을 붙여 여러 개 넣는 항목들. */
    public static Field entries(String path, String name, Material icon, SectionType type, String... help) {
        return button(icon, name, now -> List.of("§f" + Sections.copy(now.getConfigurationSection(path)).getKeys(false).size() + "개"),
                (menu, player) -> new SectionListMenu(menu.editing(), "§8" + name, menu.node().child(path), type, menu.returnTo(player)).open(player), help);
    }

    /** 순서가 있고 이름이 없는 항목들. */
    public static Field list(String path, String name, Material icon, ElementType type, String... help) {
        return button(icon, name, now -> summary(type, now, path),
                (menu, player) -> new ElementListMenu(menu.editing(), "§8" + name, menu.node(), path, type, menu.returnTo(player)).open(player), help);
    }

    /** 칸마다 종류가 다른 목록. 종류는 파일의 type에 적는다. */
    public static Field typedList(String path, String name, Material icon, String noun, Supplier<? extends Collection<EntryType>> types, String... help) {
        ElementType shown = new ElementType(noun, icon, now -> TypedListMenu.find(types.get(), now).name(), now -> List.of(), draft -> { });
        return button(icon, name, now -> summary(shown, now, path),
                (menu, player) -> new TypedListMenu(menu.editing(), noun, "§8" + name, menu.node(), path, types, List.of(), menu.returnTo(player)).open(player), help);
    }

    /** RpgCore의 조건 목록. 모두 만족해야 한다. */
    public static Field conditions(String path, String name, String... help) {
        return entryList(path, name, EntryKind.CONDITION, List.of(), help);
    }

    /** RpgCore의 보상 목록. */
    public static Field rewards(String path, String name, String... help) {
        return entryList(path, name, EntryKind.REWARD, List.of(), help);
    }

    /** @param extra 조건이나 보상마다 이 모듈만 더 적는 값. 예: 화면에 보일 문구 */
    public static Field entryList(String path, String name, EntryKind kind, List<Field> extra, String... help) {
        return button(kind == EntryKind.REWARD ? Material.CHEST : Material.TRIPWIRE_HOOK, name,
                now -> List.of("§f" + Sections.list(now, path).size() + "개"),
                (menu, player) -> new EntryListMenu(menu.editing(), kind, "§8" + name, menu.node(), path, extra, menu.returnTo(player)).open(player), help);
    }

    /** 이름을 붙인 조건 묶음이나 보상 묶음들. */
    public static Field entrySets(String path, String name, EntryKind kind, String... help) {
        return button(kind == EntryKind.REWARD ? Material.CHEST : Material.TRIPWIRE_HOOK, name,
                now -> List.of("§f" + Sections.copy(now.getConfigurationSection(path)).getKeys(false).size() + "개"),
                (menu, player) -> new EntrySetsMenu(menu.editing(), kind, "§8" + name, menu.node().child(path), menu.returnTo(player)).open(player), help);
    }

    /** {@code {world, from: [x, y, z], to: [x, y, z]}}의 목록. */
    public static Field areas(String path, String name, String... help) {
        return button(Material.FILLED_MAP, name, now -> List.of("§f" + Sections.list(now, path).size() + "곳"),
                (menu, player) -> new AreaListMenu(menu.editing(), "§8" + name, menu.node(), path, menu.returnTo(player)).open(player), help);
    }

    /** 구역 하나. 아직 정하지 않았으면 두 모서리에 직접 가서 정한다. */
    public static Field area(String path, String name, String... help) {
        return button(Material.FILLED_MAP, name, now -> List.of(now.isConfigurationSection(path) ? "§f" + AreaListMenu.describe(now.getConfigurationSection(path)) : "§7정하지 않음"),
                (menu, player) -> AreaListMenu.openOne(menu, player, path, name), help);
    }

    /** 다른 창을 여는 버튼. {@code open}은 유저와 뒤로 갈 때 할 일을 받는다. */
    public static Field link(String name, Material icon, BiConsumer<Player, Runnable> open, String... help) {
        return button(icon, name, now -> List.of(), (menu, player) -> open.accept(player, menu.returnTo(player)), help);
    }

    /**
     * 모듈이 만든 창을 여는 버튼.
     *
     * @param summary 버튼에 보여 줄 지금 값
     * @param open    {@link SettingsMenu#node}의 값을 고치는 창을 연다. 뒤로 갈 때는 {@link SettingsMenu#returnTo}를 쓴다
     */
    public static Field button(Material icon, String name, Function<ConfigurationSection, List<String>> summary,
                               BiConsumer<SettingsMenu, Player> open, String... help) {
        return new Field() {
            @Override
            protected ItemStack icon(ConfigurationSection now) {
                List<String> lore = new ArrayList<>();
                for (String line : help) lore.add("§7" + line);
                lore.addAll(summary.apply(now));
                lore.add("§e클릭하면 엽니다.");
                return Menu.button(icon, "§b" + name, lore);
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                open.accept(menu, player);
            }
        };
    }

    // ==========================================
    // 목록에 보여 줄 줄
    // ==========================================

    private static final int SUMMARY_LINES = 12;

    /** 값마다 한 줄. */
    public static List<String> summary(List<Field> fields, ConfigurationSection now) {
        List<String> lines = new ArrayList<>();
        for (Field field : fields) {
            String line = field.describe(now);
            if (line != null) lines.add(line);
        }
        return shorten(lines);
    }

    private static List<String> summary(ElementType type, ConfigurationSection now, String path) {
        List<String> lines = new ArrayList<>();
        for (Object raw : Sections.list(now, path)) {
            if (raw instanceof Map<?, ?> map) lines.add("§7- " + type.title().apply(Sections.fromMap(map)));
        }
        return shorten(lines);
    }

    static List<String> shorten(List<String> lines) {
        if (lines.size() <= SUMMARY_LINES) return lines;
        List<String> result = new ArrayList<>(lines.subList(0, SUMMARY_LINES));
        result.add("§8외 " + (lines.size() - SUMMARY_LINES) + "개");
        return result;
    }

    /** {@link #choice}에 쓸 목록. 이름과 보여 줄 이름을 번갈아 적는다. */
    public static Map<String, String> options(String... idsAndLabels) {
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < idsAndLabels.length; i += 2) result.put(idsAndLabels[i], idsAndLabels[i + 1]);
        return result;
    }
}
