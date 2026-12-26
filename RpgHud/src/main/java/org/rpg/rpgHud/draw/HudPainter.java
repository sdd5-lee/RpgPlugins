package org.rpg.rpgHud.draw;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;

import java.util.List;
import java.util.StringJoiner;

/** 화면 아래 한 줄(액션바)을 그린다. 가로 0은 화면의 가운데다. */
public final class HudPainter {

    private static final String[] TIERS = {"", "", " II", " III"};

    private static final int FRAME_X = -91;
    private static final int HEART_X = -95;
    private static final int FILL_X = -80;
    private static final int EXP_X = 10;
    private static final int EXP_FILL_X = 12;
    private static final int LEVEL_X = -12;
    private static final int SLOTS = 5;
    private static final int SLOT_WIDTH = 18;
    /** 핫바의 오른쪽 옆. 체력바 위에 놓으면 채팅에 가려진다. */
    private static final int BUFF_X = 97;

    private final Sprites sprites;
    private final TextWidth widths;

    public HudPainter(Sprites sprites, TextWidth widths) {
        this.sprites = sprites;
        this.widths = widths;
    }

    /** 리소스팩을 받은 유저에게 보낼 글. */
    public BaseComponent paint(HudFrame frame) {
        String message = frame.message() == null ? "" : frame.message();
        // 클라이언트가 글 전체를 가운데에 놓는다. 그림은 놓은 뒤에 제자리로 돌아오므로 안내의 너비만 센다
        int start = -(widths.of(message, sprites.glyphs) / 2);
        Canvas canvas = new Canvas(sprites.glyphs, start);
        if (frame.health() != null) paint(canvas, frame.health());
        if (frame.exp() != null) paint(canvas, frame.exp());
        paint(canvas, frame.buffs(), sprites.buffRow);
        paint(canvas, frame.debuffs(), sprites.debuffRow);
        return canvas.move(start).finish(message.isEmpty() ? null : TextComponent.fromLegacy(message));
    }

    private void paint(Canvas canvas, HudFrame.Health health) {
        canvas.put(FRAME_X, sprites.healthFrame);
        Sprites.fill(canvas, sprites.health(health.danger() ? Sprites.Fill.DANGER : Sprites.Fill.HEALTH), FILL_X, FILL_X + health.fill());
        Sprites.fill(canvas, sprites.health(Sprites.Fill.HEAL), FILL_X + health.fill(), FILL_X + health.heal());
        Sprites.fill(canvas, sprites.health(Sprites.Fill.TRAIL), FILL_X + Math.max(health.fill(), health.heal()), FILL_X + health.trail());
        Sprites.fill(canvas, sprites.shield, FILL_X, FILL_X + health.shield());
        canvas.put(FRAME_X, sprites.healthGloss).put(HEART_X, sprites.heart);
        number(canvas, health.number(), FILL_X + HudFrame.HEALTH_WIDTH / 2);
    }

    private void paint(Canvas canvas, HudFrame.Exp exp) {
        canvas.put(EXP_X, sprites.expFrame);
        Sprites.fill(canvas, sprites.health(Sprites.Fill.EXP), EXP_FILL_X, EXP_FILL_X + exp.fill());
        canvas.put(EXP_X, sprites.expGloss);
        number(canvas, exp.number(), EXP_FILL_X + HudFrame.EXP_WIDTH / 2);
        canvas.put(LEVEL_X, sprites.level);
        number(canvas, exp.level(), 0);
    }

    private void number(Canvas canvas, String text, int center) {
        String number = sprites.number(text);
        // 글자마다 오른쪽에 한 칸의 사이가 있다
        canvas.shadow(true).put(center - (widths.of(number, sprites.glyphs) - 1) / 2, number).shadow(false);
    }

    private void paint(Canvas canvas, List<HudFrame.Buff> buffs, Sprites.Row row) {
        boolean many = buffs.size() > SLOTS;
        int shown = many ? SLOTS - 1 : buffs.size();
        for (int i = 0; i < shown; i++) paint(canvas, buffs.get(i), row, BUFF_X + i * SLOT_WIDTH);
        if (many) label(canvas, row, "+" + (buffs.size() - shown), BUFF_X + shown * SLOT_WIDTH);
    }

    private void paint(Canvas canvas, HudFrame.Buff buff, Sprites.Row row, int x) {
        Sprites.Icon icon = sprites.icon(buff.id(), buff.harmful());
        canvas.put(x, buff.harmful() ? icon.debuff() : icon.buff());
        if (buff.shade() > 0) canvas.put(x, row.shades()[buff.shade() - 1]);
        if (buff.tier() > 1) canvas.put(x, row.tiers()[Math.min(buff.tier(), row.tiers().length) - 1]);
        if (buff.blink()) canvas.put(x, row.blink());
        if (!buff.label().isEmpty()) label(canvas, row, buff.label(), x);
    }

    /** 숫자의 검은 테두리가 겹치게 한 칸씩 당겨 쓴다. */
    private static void label(Canvas canvas, Sprites.Row row, String text, int slot) {
        String glyphs = row.label(text);
        int x = slot + (Sprites.ICON_SIZE - (glyphs.length() * 4 + 1)) / 2;
        for (int i = 0; i < glyphs.length(); i++) canvas.put(x + i * 4, glyphs.charAt(i));
    }

    /** 리소스팩이 없는 유저에게 보낼 글. 안내가 있으면 안내만 보여 준다. */
    public static BaseComponent paintText(HudFrame frame) {
        if (frame.message() != null) return TextComponent.fromLegacy(frame.message());
        StringJoiner parts = new StringJoiner("  ");
        if (frame.health() != null) parts.add((frame.health().danger() ? "§4" : "§c") + "❤ §f" + frame.health().number());
        frame.buffs().forEach(buff -> parts.add("§a▲" + describe(buff)));
        frame.debuffs().forEach(buff -> parts.add("§c▼" + describe(buff)));
        return TextComponent.fromLegacy(parts.toString());
    }

    private static String describe(HudFrame.Buff buff) {
        return buff.name() + tier(buff.tier()) + (buff.label().isEmpty() ? "" : " §7" + buff.label());
    }

    /** 이름 뒤에 붙이는 단계. 1단계는 쓰지 않는다. */
    public static String tier(int tier) {
        return TIERS[Math.clamp(tier, 0, TIERS.length - 1)];
    }

    /** 이름과 함께 글 안에 넣는 작은 그림. */
    public String smallIcon(String buff, boolean harmful) {
        return "§f" + sprites.icon(buff, harmful).small();
    }

    // ==========================================
    // 몬스터 머리 위
    // ==========================================

    public static final int MONSTER_WIDTH = 60;
    private static final int MONSTER_BORDER = 2;

    /**
     * 떠 있는 글자는 그림을 겹치면 어느 것이 앞에 보일지 정해지지 않으므로 옆으로만 잇는다.
     *
     * @param fill  남은 체력. 0부터 {@value #MONSTER_WIDTH}까지
     * @param trail 방금 잃은 체력의 끝. fill 이상
     */
    public String monsterBar(boolean elite, int fill, int trail) {
        Sprites.MonsterBar bar = elite ? sprites.elite : sprites.monster;
        // 클라이언트가 떠 있는 글자를 가운데에서 오른쪽으로 한 칸 밀어 그리므로 한 칸 왼쪽에 놓는다
        int left = -1;
        int inside = left + MONSTER_BORDER;
        int right = inside + MONSTER_WIDTH;
        Canvas canvas = new Canvas(sprites.glyphs, 0).put(left, bar.left());
        Sprites.fill(canvas, bar.health(), inside, inside + fill);
        Sprites.fill(canvas, bar.trail(), inside + fill, inside + trail);
        Sprites.fill(canvas, bar.empty(), inside + trail, right);
        return canvas.put(right, bar.right()).move(MONSTER_WIDTH + 2 * MONSTER_BORDER).text();
    }
}
