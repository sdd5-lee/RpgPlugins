package org.rpg.rpgHud.draw;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/** 한 줄의 글 안에서 정한 자리에 그림을 놓는다. 0은 {@code start}를 정할 때의 기준이고, 오른쪽이 큰 수다. */
public final class Canvas {

    private static final Color NO_SHADOW = new Color(0, 0, 0, 0);

    private final Glyphs glyphs;
    private final List<BaseComponent> parts = new ArrayList<>();
    private final StringBuilder run = new StringBuilder();
    private boolean shadow;
    private int cursor;

    /** @param start 글이 시작하는 자리 */
    public Canvas(Glyphs glyphs, int start) {
        this.glyphs = glyphs;
        this.cursor = start;
    }

    /** 앞으로 놓는 그림에 바닐라 글자처럼 그림자를 넣을지. */
    public Canvas shadow(boolean on) {
        if (shadow != on) flush();
        shadow = on;
        return this;
    }

    public Canvas put(int x, char glyph) {
        run.append(Glyphs.space(x - cursor)).append(glyph);
        cursor = x + glyphs.advance(glyph);
        return this;
    }

    /** 이어지는 글자들. */
    public Canvas put(int x, String text) {
        run.append(Glyphs.space(x - cursor)).append(text);
        cursor = x;
        for (int i = 0; i < text.length(); i++) cursor += glyphs.advance(text.charAt(i));
        return this;
    }

    /** 정한 자리로 옮기기만 한다. */
    public Canvas move(int x) {
        run.append(Glyphs.space(x - cursor));
        cursor = x;
        return this;
    }

    private void flush() {
        if (run.isEmpty()) return;
        TextComponent part = new TextComponent(run.toString());
        if (!shadow) part.setShadowColor(NO_SHADOW);
        parts.add(part);
        run.setLength(0);
    }

    /** 지금까지 놓은 것 뒤에 글을 붙인다. */
    public BaseComponent finish(BaseComponent text) {
        flush();
        if (text != null) parts.add(text);
        return new TextComponent(parts.toArray(BaseComponent[]::new));
    }

    /** 그림자를 정할 수 없는 곳에 쓰는 글. */
    public String text() {
        return run.toString();
    }
}
