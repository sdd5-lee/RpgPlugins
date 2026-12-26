package org.rpg.rpgHud.pack;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * 사람이 그린 그림을 게임이 쓰는 크기와 자리에 맞춰 리소스팩의 파일로 만든다.
 * 그림의 크기는 상관없다. 둘레의 투명한 곳은 잘라 낸다. 플러그인에 든 pictures 폴더의 그림을 쓰고, 관리자가 넣은 같은 이름의 그림이 있으면 그것을 쓴다.
 */
public final class Pictures {

    /** 편의 메뉴의 그림 이름. {@code menu_icons}에 왼쪽 위부터 이 순서로 들어 있다. */
    public static final List<String> MENU_ICONS = List.of("stat", "skill", "class", "quest", "codex", "book", "party", "dungeon", "rune",
            "dismantle", "mailbox", "money");
    /** 장비 등급의 이름. RpgItem의 등급과 같다. */
    private static final List<String> GRADES = List.of("common", "uncommon", "rare", "epic", "legendary", "mythic");

    /** 메뉴 버튼에 얹는 글자. 화면의 칸에 맞춘 점 그림이라 바꿀 수 없다. */
    private static final String LABEL = "menu_label.png";

    private static final int MENU_COLUMNS = 4;
    private static final int MENU_ROWS = 3;
    private static final int MIN_SIZE = 12;
    private static final int MAX_SIZE = 4096;

    private static final String GUI = "assets/minecraft/textures/gui/";
    private static final String HUD = "assets/rpghud/textures/hud/";

    /** 화면의 한 칸을 몇 픽셀로 그릴지. */
    private static final int WINDOW_SCALE = 4;
    private static final int BAR_SCALE = 3;
    private static final int WINDOW_TEXTURE = 256 * WINDOW_SCALE;
    private static final int WINDOW_CORNER = 13;

    private static final int TOOLTIP_SIZE = 128;
    /** 설명창의 그림이 자기 자리의 가장자리에서 들어온 칸. 클라이언트는 글에서 12칸 밖까지 그린다. */
    private static final int TOOLTIP_INSET = 4;
    /** 정사각형 그림의 모서리 장식. 그림에서는 너비의 몇 분의 일인지, 화면에서는 몇 칸인지. */
    private static final double SQUARE_CORNER = 0.24;
    private static final int SQUARE_CORNER_SIZE = 13;
    /** 가로로 긴 그림의 모서리 장식. 높이에 대한 비율과 화면의 칸 수. */
    private static final double STRIP_CORNER_X = 1.45, STRIP_CORNER_Y = 0.45;
    private static final int STRIP_CORNER_WIDTH = 29, STRIP_CORNER_HEIGHT = 9;

    private static final Color SLOT = new Color(118, 100, 72);
    private static final Color SLOT_DARK = new Color(58, 44, 28);
    private static final Color SLOT_LIGHT = new Color(240, 228, 196);
    private static final Color PORTRAIT = new Color(20, 18, 28);

    private final Map<String, byte[]> bundled;
    private final Map<String, byte[]> custom;
    private final Consumer<String> problems;

    /**
     * @param bundled  플러그인에 든 그림. 이름(확장자 포함)과 파일
     * @param custom   관리자가 넣은 그림. 이름(확장자 제외)과 파일
     * @param problems 쓸 수 없는 그림의 설명을 받는다
     */
    public Pictures(Map<String, byte[]> bundled, Map<String, byte[]> custom, Consumer<String> problems) {
        this.bundled = bundled;
        this.custom = custom;
        this.problems = problems;
    }

    /**
     * @param expBar        배고픔 자리에 경험치 바를 그릴지. 아니면 바닐라의 배고픔과 경험치 바를 그대로 둔다
     * @param inventoryMenu 인벤토리의 제작 칸 자리에 메뉴 버튼을 그릴지
     * @return 리소스팩에 더할 파일
     */
    public Map<String, byte[]> files(boolean expBar, boolean inventoryMenu) {
        Set<String> names = new TreeSet<>(bundled.keySet());
        names.remove(LABEL);
        for (String name : custom.keySet()) {
            if (!names.contains(name + ".png")) problems.accept("images/" + name + ".png: 쓰지 않는 이름입니다. 쓸 수 있는 이름: "
                    + String.join(", ", names));
        }
        Map<String, byte[]> files = new TreeMap<>();
        bars(files);
        windows(files, inventoryMenu);
        tooltips(files);
        menuIcons(files);
        if (expBar) hideVanillaBars(files);
        return files;
    }

    /** 둘레를 잘라 낸 그림. */
    private BufferedImage picture(String name) {
        return Images.trim(source(name));
    }

    /** 그린 그대로의 그림. 관리자의 그림을 쓸 수 없으면 플러그인의 것. */
    private BufferedImage source(String name) {
        byte[] data = custom.get(name);
        if (data != null) {
            BufferedImage image = Images.read(data);
            BufferedImage trimmed = image == null || image.getWidth() > MAX_SIZE || image.getHeight() > MAX_SIZE ? null : Images.trim(image);
            if (trimmed != null && trimmed.getWidth() >= MIN_SIZE && trimmed.getHeight() >= MIN_SIZE) return image;
            problems.accept("images/" + name + ".png: " + MAX_SIZE + "픽셀 이하이고 비어 있지 않은 PNG 그림이어야 합니다.");
        }
        return Images.read(bundled.get(name + ".png"));
    }

    private static void put(Map<String, byte[]> files, String path, BufferedImage image) {
        files.put(path, Images.png(image));
    }

    private static void put(Map<String, byte[]> files, String path, String json) {
        files.put(path, json.getBytes(StandardCharsets.UTF_8));
    }

    // ==========================================
    // 체력바, 경험치 바, 레벨
    // ==========================================

    private void bars(Map<String, byte[]> files) {
        BufferedImage source = picture("bar_frame");
        int height = 12 * BAR_SCALE;
        int corner = Math.max(1, Math.min(source.getWidth(), source.getHeight()) / 3);
        BufferedImage frame = Images.stretch(source, corner, 81 * BAR_SCALE, height, height / 3);
        put(files, HUD + "health_frame.png", frame);
        put(files, HUD + "exp_frame.png", frame);
        put(files, HUD + "level.png", Images.fit(picture("level"), 96, 96));
    }

    private static void hideVanillaBars(Map<String, byte[]> files) {
        BufferedImage nothing = Images.empty(1, 1);
        for (String name : List.of("food_empty", "food_half", "food_full", "food_empty_hunger", "food_half_hunger", "food_full_hunger",
                "experience_bar_background", "experience_bar_progress")) put(files, GUI + "sprites/hud/" + name + ".png", nothing);
    }

    // ==========================================
    // 인벤토리와 상자 창
    // ==========================================

    private void windows(Map<String, byte[]> files, boolean inventoryMenu) {
        BufferedImage source = picture("window");
        BufferedImage inventory = window(source, 166);
        Graphics2D graphics = inventory.createGraphics();
        graphics.scale(WINDOW_SCALE, WINDOW_SCALE);
        for (int row = 0; row < 4; row++) slot(graphics, 8, 8 + row * 18);
        slot(graphics, 77, 62);
        box(graphics, 25, 7, 51, 72, PORTRAIT);
        ownSlots(graphics, 84);
        if (!inventoryMenu) {
            for (int i = 0; i < 4; i++) slot(graphics, 98 + i % 2 * 18, 18 + i / 2 * 18);
            slot(graphics, 154, 28);
            graphics.setColor(SLOT_DARK);
            graphics.fillRect(136, 35, 8, 2);
            graphics.fillPolygon(new int[]{143, 149, 143}, new int[]{31, 36, 41}, 3);
        }
        graphics.dispose();
        if (inventoryMenu) menuButton(files, inventory);
        put(files, GUI + "container/inventory.png", texture(inventory, 0, 0, inventory.getHeight()));

        // 상자 창은 윗부분을 줄 수만큼만 보여 주고, 내 인벤토리는 126번째 줄부터 따로 읽는다
        BufferedImage chest = window(source, 222);
        graphics = chest.createGraphics();
        graphics.scale(WINDOW_SCALE, WINDOW_SCALE);
        for (int i = 0; i < 54; i++) slot(graphics, 8 + i % 9 * 18, 18 + i / 9 * 18);
        ownSlots(graphics, 139);
        graphics.dispose();
        BufferedImage texture = texture(chest, 0, 0, 125 * WINDOW_SCALE);
        Images.copy(texture, chest.getSubimage(0, 125 * WINDOW_SCALE, chest.getWidth(), 97 * WINDOW_SCALE), 0, 126 * WINDOW_SCALE);
        put(files, GUI + "container/generic_54.png", texture);
    }

    private static BufferedImage window(BufferedImage source, int height) {
        int corner = Math.min(source.getWidth(), source.getHeight()) / 8;
        return Images.stretch(source, corner, 176 * WINDOW_SCALE, height * WINDOW_SCALE, WINDOW_CORNER * WINDOW_SCALE);
    }

    private static BufferedImage texture(BufferedImage window, int x, int y, int height) {
        BufferedImage texture = Images.empty(WINDOW_TEXTURE, WINDOW_TEXTURE);
        Images.copy(texture, window.getSubimage(x, y, window.getWidth(), height), 0, 0);
        return texture;
    }

    /** 내 인벤토리 세 줄과 핫바. */
    private static void ownSlots(Graphics2D graphics, int top) {
        for (int i = 0; i < 27; i++) slot(graphics, 8 + i % 9 * 18, top + i / 9 * 18);
        for (int i = 0; i < 9; i++) slot(graphics, 8 + i * 18, top + 58);
    }

    /** 아이템 한 칸. x와 y는 아이템이 놓이는 자리다. */
    private static void slot(Graphics2D graphics, int x, int y) {
        box(graphics, x - 1, y - 1, 18, 18, SLOT);
    }

    private static void box(Graphics2D graphics, int x, int y, int width, int height, Color inside) {
        graphics.setColor(SLOT_LIGHT);
        graphics.fillRect(x, y, width, height);
        graphics.setColor(SLOT_DARK);
        graphics.fillRect(x, y, width - 1, height - 1);
        graphics.setColor(inside);
        graphics.fillRect(x + 1, y + 1, width - 2, height - 2);
    }

    /** 누를 수 있는 곳은 칸뿐이라, 제작 칸 네 개가 모인 정사각형에 맞춰 그린다. 글자는 아래쪽 절반에 얹는다. */
    private void menuButton(Map<String, byte[]> files, BufferedImage inventory) {
        int size = 38;
        BufferedImage button = Images.scale(picture("menu_button"), size * WINDOW_SCALE, size * WINDOW_SCALE);
        BufferedImage label = Images.read(bundled.get(LABEL));
        BufferedImage large = Images.scale(label, label.getWidth() * WINDOW_SCALE, label.getHeight() * WINDOW_SCALE);
        Images.draw(button, large, (size - label.getWidth()) / 2 * WINDOW_SCALE, (size / 2 - 1) * WINDOW_SCALE);
        Images.draw(inventory, button, 97 * WINDOW_SCALE, 17 * WINDOW_SCALE);
        BufferedImage nothing = Images.empty(1, 1);
        put(files, GUI + "sprites/recipe_book/button.png", nothing);
        put(files, GUI + "sprites/recipe_book/button_highlighted.png", nothing);
        // 버튼 위에 나오는 "제작"이라는 제목을 지운다. 작업대의 제목도 함께 사라진다
        for (String language : List.of("ko_kr", "en_us")) put(files, "assets/minecraft/lang/" + language + ".json", "{\"container.crafting\": \"\"}\n");
        put(files, "assets/rpghud/items/empty.json", "{\"model\": {\"type\": \"minecraft:empty\"}}\n");
    }

    // ==========================================
    // 아이템 설명창
    // ==========================================

    /** 등급마다 {@code rpghud:등급} 모양을 만들고, 일반 등급은 모든 아이템의 기본 모양으로도 쓴다. */
    private void tooltips(Map<String, byte[]> files) {
        for (String grade : GRADES) {
            BufferedImage source = picture("tooltip_" + grade);
            boolean strip = source.getWidth() > source.getHeight() * 4;
            BufferedImage frame = strip ? stripFrame(source) : squareFrame(source);
            BufferedImage image = Images.empty(TOOLTIP_SIZE * WINDOW_SCALE, TOOLTIP_SIZE * WINDOW_SCALE);
            Images.copy(image, frame, TOOLTIP_INSET * WINDOW_SCALE, TOOLTIP_INSET * WINDOW_SCALE);
            int borderX = TOOLTIP_INSET + (strip ? STRIP_CORNER_WIDTH : SQUARE_CORNER_SIZE);
            int borderY = TOOLTIP_INSET + (strip ? STRIP_CORNER_HEIGHT : SQUARE_CORNER_SIZE);
            tooltip(files, "assets/rpghud/textures/gui/sprites/tooltip/" + grade + "_", image, borderX, borderY);
            if (grade.equals("common")) tooltip(files, GUI + "sprites/tooltip/", image, borderX, borderY);
        }
    }

    private static int tooltipPixels() {
        return (TOOLTIP_SIZE - 2 * TOOLTIP_INSET) * WINDOW_SCALE;
    }

    private static BufferedImage squareFrame(BufferedImage source) {
        int corner = (int) (Math.min(source.getWidth(), source.getHeight()) * SQUARE_CORNER);
        return Images.stretch(source, corner, tooltipPixels(), tooltipPixels(), SQUARE_CORNER_SIZE * WINDOW_SCALE);
    }

    /** 가로로 긴 그림. 짧은 옆변을 늘이면 무늬가 뭉개지므로, 옆변은 윗변을 돌려서 만든다. */
    private static BufferedImage stripFrame(BufferedImage source) {
        int cornerX = (int) (source.getHeight() * STRIP_CORNER_X), cornerY = (int) (source.getHeight() * STRIP_CORNER_Y);
        int size = tooltipPixels(), width = STRIP_CORNER_WIDTH * WINDOW_SCALE, height = STRIP_CORNER_HEIGHT * WINDOW_SCALE;
        BufferedImage frame = Images.stretch(source, cornerX, cornerY, size, size, width, height);
        // 옆변과 모서리 장식 사이에 남는 자리는 가운데의 바탕으로 채운다
        BufferedImage inside = source.getSubimage(source.getWidth() / 2 - 4, source.getHeight() / 2 - 4, 8, 8);
        Images.copy(frame, Images.scale(inside, size - 2 * height, size - 2 * height), height, height);
        BufferedImage top = source.getSubimage(cornerX, 0, source.getWidth() - 2 * cornerX, cornerY);
        BufferedImage left = Images.leftSide(Images.scale(top, size - 2 * height, height));
        Images.copy(frame, left, 0, height);
        Images.copy(frame, Images.mirror(left), size - height, height);
        return frame;
    }

    /** 테두리까지 바탕 그림에 들어 있으므로, 그 위에 그려지는 테두리 그림은 비운다. */
    private static void tooltip(Map<String, byte[]> files, String path, BufferedImage image, int borderX, int borderY) {
        put(files, path + "background.png", image);
        put(files, path + "background.png.mcmeta", "{\"gui\": {\"scaling\": {\"type\": \"nine_slice\", \"width\": " + TOOLTIP_SIZE
                + ", \"height\": " + TOOLTIP_SIZE + ", \"border\": {\"left\": " + borderX + ", \"top\": " + borderY + ", \"right\": " + borderX
                + ", \"bottom\": " + borderY + "}, \"stretch_inner\": true}}}\n");
        put(files, path + "frame.png", Images.empty(1, 1));
    }

    // ==========================================
    // 편의 메뉴
    // ==========================================

    private void menuIcons(Map<String, byte[]> files) {
        BufferedImage sheet = source("menu_icons");
        int width = sheet.getWidth() / MENU_COLUMNS, height = sheet.getHeight() / MENU_ROWS;
        for (int i = 0; i < MENU_ICONS.size(); i++) {
            String name = "menu/" + MENU_ICONS.get(i);
            BufferedImage icon = Images.trim(sheet.getSubimage(i % MENU_COLUMNS * width, i / MENU_COLUMNS * height, width, height));
            if (icon == null) {
                problems.accept("images/menu_icons.png: " + (i + 1) + "번째 아이콘이 비어 있습니다.");
                icon = Images.empty(1, 1);
            }
            put(files, "assets/rpghud/textures/item/" + name + ".png", Images.fit(icon, 64, 64));
            put(files, "assets/rpghud/models/item/" + name + ".json", "{\"parent\": \"minecraft:item/generated\", \"textures\": {\"layer0\": \"rpghud:item/" + name + "\"}}\n");
            put(files, "assets/rpghud/items/" + name + ".json", "{\"model\": {\"type\": \"minecraft:model\", \"model\": \"rpghud:item/" + name + "\"}}\n");
        }
    }
}
