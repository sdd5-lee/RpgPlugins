package org.rpg.rpgHud.draw;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * 그림마다 글자 하나를 정하고, 리소스팩에 넣을 글꼴 파일을 만든다.
 * 보스바와 떠 있는 글자는 글꼴을 고를 수 없어서, 기본 글꼴의 비어 있는 자리(U+E000부터)에 넣는다.
 */
public final class Glyphs {

    private static final char FIRST = '\uE000';
    /** 앞뒤로 옮기는 빈 글자. 이 글자가 0칸이고, 앞은 왼쪽, 뒤는 오른쪽이다. */
    private static final char SPACE_ZERO = '\uF100';
    private static final int SPACE_LIMIT = 256;
    private static final int LAST = SPACE_ZERO - SPACE_LIMIT;

    private record Provider(Art art, String chars) {
    }

    private final List<Provider> providers = new ArrayList<>();
    /** 글자마다 다음 글자까지의 칸 수. */
    private final List<Integer> advances = new ArrayList<>();

    /** @return 왼쪽 위부터 차례로 정한 글자들 */
    public char[] add(Art art, BufferedImage image) {
        if (!art.isValid()) throw new IllegalArgumentException("그림을 이만큼 위에 놓을 수 없습니다: " + art);
        int width = image.getWidth() / art.columns();
        int height = image.getHeight() / art.rows();
        double scale = (double) art.height() / height;
        List<Integer> widths = new ArrayList<>();
        for (int row = 0; row < art.rows(); row++) {
            for (int column = 0; column < art.columns(); column++) {
                int used = usedWidth(image, column * width, row * height, width, height);
                widths.add((int) (0.5 + used * scale) + 1); // 클라이언트와 같은 계산
            }
        }
        return register(art, widths);
    }

    /** 바닐라 글꼴 그림에서 필요한 글자만 다른 높이에 다시 넣는다. 그림이 플러그인에 없으므로 너비를 받는다. */
    public char[] addVanilla(Art art, String wanted, TextWidth widths) {
        List<Integer> advance = new ArrayList<>();
        StringBuilder grid = new StringBuilder();
        char[] result = new char[wanted.length()];
        for (int code = 0; code < art.columns() * art.rows(); code++) {
            int index = wanted.indexOf(code);
            if (index < 0) {
                grid.append('\0');
                continue;
            }
            result[index] = (char) (FIRST + advances.size() + advance.size());
            grid.append(result[index]);
            advance.add(widths.of((char) code));
        }
        advances.addAll(advance);
        providers.add(new Provider(art, grid.toString()));
        return result;
    }

    private char[] register(Art art, List<Integer> widths) {
        char[] result = new char[widths.size()];
        for (int i = 0; i < result.length; i++) result[i] = (char) (FIRST + advances.size() + i);
        if (FIRST + advances.size() + result.length > LAST) throw new IllegalStateException("그림이 너무 많습니다.");
        advances.addAll(widths);
        providers.add(new Provider(art, new String(result)));
        return result;
    }

    private static int usedWidth(BufferedImage image, int left, int top, int width, int height) {
        for (int x = width - 1; x >= 0; x--) {
            for (int y = 0; y < height; y++) {
                if (image.getRGB(left + x, top + y) >>> 24 != 0) return x + 1;
            }
        }
        return 0;
    }

    int advance(char glyph) {
        if (glyph >= SPACE_ZERO - SPACE_LIMIT) return glyph - SPACE_ZERO;
        return advances.get(glyph - FIRST);
    }

    boolean contains(char glyph) {
        return glyph >= FIRST && glyph < FIRST + advances.size() || glyph >= SPACE_ZERO - SPACE_LIMIT && glyph < SPACE_ZERO + SPACE_LIMIT;
    }

    /** 오른쪽(음수면 왼쪽)으로 옮기는 글자들. */
    public static String space(int distance) {
        StringBuilder result = new StringBuilder();
        int left = distance;
        while (left != 0) {
            int step = Math.clamp(left, -SPACE_LIMIT, SPACE_LIMIT - 1);
            result.append((char) (SPACE_ZERO + step));
            left -= step;
        }
        return result.toString();
    }

    /** assets/minecraft/font/default.json. 다른 팩의 같은 파일과 합쳐지므로 우리 글자만 적는다. */
    public String fontJson() {
        StringJoiner result = new StringJoiner(",\n", "{\"providers\": [\n", "\n]}\n");
        StringJoiner spaces = new StringJoiner(", ", "{\"type\": \"space\", \"advances\": {", "}}");
        for (int distance = -SPACE_LIMIT; distance < SPACE_LIMIT; distance++) {
            spaces.add("\"" + escape((char) (SPACE_ZERO + distance)) + "\": " + distance);
        }
        result.add(spaces.toString());
        for (Provider provider : providers) {
            Art art = provider.art();
            StringJoiner rows = new StringJoiner("\", \"", "[\"", "\"]");
            for (int row = 0; row < art.rows(); row++) {
                StringBuilder line = new StringBuilder();
                for (int column = 0; column < art.columns(); column++) line.append(escape(provider.chars().charAt(row * art.columns() + column)));
                rows.add(line);
            }
            result.add("{\"type\": \"bitmap\", \"file\": \"" + art.texture() + ".png\", \"height\": " + art.height()
                    + ", \"ascent\": " + art.ascent() + ", \"chars\": " + rows + "}");
        }
        return result.toString();
    }

    private static String escape(char c) {
        return String.format("\\u%04x", (int) c);
    }
}
