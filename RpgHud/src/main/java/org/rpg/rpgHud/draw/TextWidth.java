package org.rpg.rpgHud.draw;

import java.io.IOException;
import java.io.InputStream;

/** 글이 화면에서 차지하는 너비. 표는 art/widths.py가 만든다. */
public final class TextWidth {

    private static final int UNIFONT = 128;

    private final byte[] table;

    /** @param table 글자마다 칸 수. 128을 더한 글자는 유니폰트 */
    public TextWidth(byte[] table) {
        if (table.length != 0x10000) throw new IllegalArgumentException("글자 너비 표의 크기가 다릅니다: " + table.length);
        this.table = table;
    }

    public static TextWidth load(InputStream stream) throws IOException {
        return new TextWidth(stream.readAllBytes());
    }

    int of(char c) {
        return table[c] & UNIFONT - 1;
    }

    /** §로 색을 넣은 글의 너비. 클라이언트처럼 마지막에 올림한다. */
    public int of(String text, Glyphs glyphs) {
        double width = 0;
        boolean bold = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(++i));
                if (code == 'l') bold = true;
                else if ("0123456789abcdefrx".indexOf(code) >= 0) bold = false;
                continue;
            }
            if (glyphs.contains(c)) {
                width += glyphs.advance(c);
                continue;
            }
            width += of(c);
            if (bold) width += (table[c] & UNIFONT) != 0 ? 0.5 : 1;
        }
        return (int) Math.ceil(width);
    }
}
