package org.rpg.rpgHud.draw;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * 화면에 놓는 그림들. 높이(top)는 액션바의 글이 시작하는 곳에서 아래로 센 칸 수다. 핫바 위쪽의 하트는 33부터 시작한다.
 * 그림을 그리는 코드는 art/hud.py에 있다.
 */
public final class Sprites {

    private static final String HUD = "rpghud:hud/";
    private static final String ICONS = "assets/rpghud/textures/icon/";
    private static final String CUSTOM = "custom/";
    private static final String GOOD = "good";
    private static final String BAD = "bad";
    private static final int[] PIECES = {1, 2, 4, 8, 16, 32, 64};
    private static final int MAX_ICON_PIXELS = 256;

    static final int HEALTH_TOP = 30;
    private static final int LEVEL_TOP = 24;
    /** 버프와 디버프의 높이. 채팅은 핫바의 18칸 위까지 내려오므로 그 아래에 두 줄로 놓는다. */
    private static final int BUFF_TOP = 33;
    private static final int DEBUFF_TOP = 52;
    /** 그림의 아래쪽에 겹치는 숫자가 그림의 위에서 얼마나 내려오는지. */
    private static final int LABEL_DOWN = 12;
    static final int ICON_SIZE = 16;
    static final int SHADES = 13;
    private static final String NUMBERS = "0123456789,/+.%MAX";
    private static final String LABELS = "0123456789m/+";

    /** 버프의 그림. 앞의 둘은 버프 줄과 디버프 줄에 놓는 것이고, small은 글 안에 넣는 것이다. */
    public record Icon(char buff, char debuff, char small) {
    }

    /** 버프 줄이나 디버프 줄에서 그림 위에 겹치는 것들. */
    record Row(char[] shades, char blink, char[] tiers, char[] labels) {

        /** 남은 시간처럼 작게 쓰는 숫자. */
        String label(String text) {
            return translate(text, LABELS, labels);
        }
    }

    /** 채움의 종류마다 너비가 1, 2, 4...인 조각. */
    enum Fill {HEALTH, DANGER, TRAIL, HEAL, EXP}

    public final Glyphs glyphs = new Glyphs();
    private final Map<String, byte[]> files;
    private final Map<String, Icon> icons = new HashMap<>();

    final char healthFrame;
    final char healthGloss;
    final char heart;
    final char expFrame;
    final char expGloss;
    final char level;
    private final Map<Fill, char[]> healthFills = new HashMap<>();
    final char[] shield;
    private final char[] numbers;
    final Row buffRow;
    final Row debuffRow;

    /** 몬스터 머리 위 체력바의 조각. 테두리까지 들어 있어서 겹치지 않고 옆으로 잇는다. */
    record MonsterBar(char left, char[] health, char[] trail, char[] empty, char right) {
    }

    final MonsterBar monster;
    final MonsterBar elite;

    /**
     * @param pack     그림이 모두 든 리소스팩의 파일
     * @param custom   관리자가 넣은 버프 그림. 버프의 이름과 PNG 파일
     * @param problems 쓸 수 없는 그림의 설명을 받는다
     */
    public Sprites(Map<String, byte[]> pack, Map<String, byte[]> custom, TextWidth widths, Consumer<String> problems) throws IOException {
        files = new TreeMap<>(pack);
        healthFrame = hud("health_frame", 12, HEALTH_TOP);
        healthGloss = hud("health_gloss", 12, HEALTH_TOP);
        heart = hud("health_heart", 15, HEALTH_TOP - 2);
        expFrame = hud("exp_frame", 12, HEALTH_TOP);
        expGloss = hud("exp_gloss", 12, HEALTH_TOP);
        level = hud("level", 24, LEVEL_TOP);
        for (Fill fill : Fill.values()) healthFills.put(fill, pieces("health_" + fill.name().toLowerCase(), 8, HEALTH_TOP + 2, PIECES.length));
        shield = pieces("health_shield", 3, HEALTH_TOP + 2, PIECES.length);
        numbers = glyphs.addVanilla(new Art("minecraft:font/ascii", 8, HEALTH_TOP + 2, 16, 16), NUMBERS, widths);
        buffRow = row(BUFF_TOP);
        debuffRow = row(DEBUFF_TOP);

        monster = monsterBar("monster");
        elite = monsterBar("elite");

        for (String path : pack.keySet()) {
            if (path.startsWith(ICONS) && path.endsWith(".png")) {
                String name = path.substring(ICONS.length(), path.length() - ".png".length());
                icons.put(name, icon("rpghud:icon/" + name, image(path)));
            }
        }
        addCustom(custom, problems);
        files.put("assets/minecraft/font/default.json", glyphs.fontJson().getBytes(StandardCharsets.UTF_8));
    }

    private void addCustom(Map<String, byte[]> custom, Consumer<String> problems) {
        int number = 0;
        for (Map.Entry<String, byte[]> entry : new TreeMap<>(custom).entrySet()) {
            BufferedImage image;
            try {
                image = ImageIO.read(new ByteArrayInputStream(entry.getValue()));
            } catch (IOException e) {
                image = null;
            }
            if (image == null || image.getWidth() != image.getHeight() || image.getWidth() > MAX_ICON_PIXELS) {
                problems.accept("icons/" + entry.getKey() + ".png: 가로와 세로가 같고 " + MAX_ICON_PIXELS + "픽셀 이하인 PNG 그림이어야 합니다.");
                continue;
            }
            // 버프의 이름에는 리소스팩의 파일 이름으로 쓸 수 없는 글자가 있을 수 있다
            String name = CUSTOM + number++;
            files.put("assets/rpghud/textures/" + name + ".png", entry.getValue());
            icons.put(entry.getKey(), icon("rpghud:" + name, image));
        }
    }

    private Icon icon(String texture, BufferedImage image) {
        return new Icon(glyphs.add(new Art(texture, ICON_SIZE, BUFF_TOP), image)[0], glyphs.add(new Art(texture, ICON_SIZE, DEBUFF_TOP), image)[0],
                glyphs.add(new Art(texture, 9, -1), image)[0]);
    }

    private Row row(int top) throws IOException {
        char[] tiers = {hud("icon_tier_1", ICON_SIZE, top), hud("icon_tier_2", ICON_SIZE, top), hud("icon_tier_3", ICON_SIZE, top)};
        return new Row(sheet("icon_shade", ICON_SIZE, top, 1, SHADES), hud("icon_blink", ICON_SIZE, top), tiers,
                sheet("digits", 7, top + LABEL_DOWN, LABELS.length(), 1));
    }

    private MonsterBar monsterBar(String kind) throws IOException {
        int count = PIECES.length - 1;
        return new MonsterBar(hud(kind + "_left", 8, 0), pieces(kind + "_health", 8, 0, count), pieces(kind + "_trail", 8, 0, count),
                pieces(kind + "_empty", 8, 0, count), hud(kind + "_right", 8, 0));
    }

    private char hud(String name, int height, int top) throws IOException {
        return sheet(name, height, top, 1, 1)[0];
    }

    private char[] pieces(String name, int height, int top, int count) throws IOException {
        return sheet(name, height, top, 1, count);
    }

    private char[] sheet(String name, int height, int top, int columns, int rows) throws IOException {
        return glyphs.add(new Art(HUD + name, height, top, columns, rows), image("assets/rpghud/textures/hud/" + name + ".png"));
    }

    private BufferedImage image(String path) throws IOException {
        byte[] data = files.get(path);
        BufferedImage image = data == null ? null : ImageIO.read(new ByteArrayInputStream(data));
        if (image == null) throw new IOException("리소스팩의 그림을 읽을 수 없습니다: " + path);
        return image;
    }

    /** 리소스팩의 모든 파일. */
    public Map<String, byte[]> files() {
        return files;
    }

    /** 버프의 그림. 전용 그림이 없으면 버프나 디버프의 기본 그림. */
    public Icon icon(String buff, boolean harmful) {
        Icon icon = icons.get(buff);
        return icon != null ? icon : icons.get(harmful ? BAD : GOOD);
    }

    char[] health(Fill fill) {
        return healthFills.get(fill);
    }

    /** 체력바와 경험치 바 안의 숫자. */
    String number(String text) {
        return translate(text, NUMBERS, numbers);
    }

    private static String translate(String text, String from, char[] to) {
        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) result.append(to[from.indexOf(text.charAt(i))]);
        return result.toString();
    }

    /** 조각을 이어 붙여 원하는 너비를 채운다. */
    static void fill(Canvas canvas, char[] pieces, int from, int to) {
        int x = from;
        for (int i = pieces.length - 1; i >= 0; i--) {
            for (; to - x >= PIECES[i]; x += PIECES[i]) canvas.put(x, pieces[i]);
        }
    }
}
