package org.rpg.rpgHud.pack;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/** 그림을 자르고 크기를 맞추는 일. */
final class Images {

    /** 이보다 옅은 픽셀은 비어 있는 것으로 본다. */
    private static final int FAINT = 24;
    /** 이보다 짙은 픽셀은 불투명한 것으로 본다. 그림을 만드는 도구가 불투명해야 할 곳을 조금 비치게 남긴다. */
    private static final int SOLID = 240;

    private Images() {
    }

    /** 그림 파일이 아니면 null. */
    static BufferedImage read(byte[] data) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
            if (image == null) return null;
            BufferedImage result = empty(image.getWidth(), image.getHeight());
            draw(result, image, 0, 0);
            for (int y = 0; y < result.getHeight(); y++) {
                for (int x = 0; x < result.getWidth(); x++) {
                    int color = result.getRGB(x, y);
                    if (color >>> 24 >= SOLID) result.setRGB(x, y, color | 0xFF000000);
                }
            }
            return result;
        } catch (IOException e) {
            return null;
        }
    }

    static byte[] png(BufferedImage image) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e); // 메모리에 쓰므로 일어나지 않는다
        }
        return bytes.toByteArray();
    }

    static BufferedImage empty(int width, int height) {
        return new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    }

    static void draw(BufferedImage target, BufferedImage image, int x, int y) {
        Graphics2D graphics = target.createGraphics();
        graphics.drawImage(image, x, y, null);
        graphics.dispose();
    }

    /** 덮어쓰지 않고 그대로 옮긴다. 투명한 곳도 투명하게 옮겨진다. */
    static void copy(BufferedImage target, BufferedImage image, int x, int y) {
        Graphics2D graphics = target.createGraphics();
        graphics.setComposite(AlphaComposite.Src);
        graphics.drawImage(image, x, y, null);
        graphics.dispose();
    }

    /** 둘레의 투명한 곳을 잘라 낸다. 모두 투명하면 null. */
    static BufferedImage trim(BufferedImage image) {
        int left = image.getWidth(), top = image.getHeight(), right = -1, bottom = -1;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) >>> 24 < FAINT) continue;
                left = Math.min(left, x);
                right = Math.max(right, x);
                top = Math.min(top, y);
                bottom = y;
            }
        }
        return right < 0 ? null : image.getSubimage(left, top, right - left + 1, bottom - top + 1);
    }

    /** 비율을 지켜 칸에 맞추고 가운데에 놓는다. */
    static BufferedImage fit(BufferedImage image, int width, int height) {
        double scale = Math.min((double) width / image.getWidth(), (double) height / image.getHeight());
        int w = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(image.getHeight() * scale));
        BufferedImage result = empty(width, height);
        copy(result, scale(image, w, h), (width - w) / 2, (height - h) / 2);
        return result;
    }

    /** 크게 줄여도 뭉개지지 않게, 새 픽셀이 덮는 넓이의 색을 평균 낸다. */
    static BufferedImage scale(BufferedImage image, int width, int height) {
        BufferedImage result = empty(width, height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                result.setRGB(x, y, average(image, (double) x * image.getWidth() / width, (double) y * image.getHeight() / height,
                        (double) (x + 1) * image.getWidth() / width, (double) (y + 1) * image.getHeight() / height));
            }
        }
        return result;
    }

    private static int average(BufferedImage image, double left, double top, double right, double bottom) {
        double red = 0, green = 0, blue = 0, alpha = 0;
        for (int y = (int) top; y < Math.min(image.getHeight(), Math.ceil(bottom)); y++) {
            double tall = Math.min(bottom, y + 1) - Math.max(top, y);
            for (int x = (int) left; x < Math.min(image.getWidth(), Math.ceil(right)); x++) {
                int color = image.getRGB(x, y);
                double part = (color >>> 24) * tall * (Math.min(right, x + 1) - Math.max(left, x));
                alpha += part;
                red += part * (color >> 16 & 255);
                green += part * (color >> 8 & 255);
                blue += part * (color & 255);
            }
        }
        int opacity = (int) Math.round(alpha / ((right - left) * (bottom - top)));
        if (opacity == 0) return 0;
        return Math.min(255, opacity) << 24 | (int) Math.round(red / alpha) << 16 | (int) Math.round(green / alpha) << 8 | (int) Math.round(blue / alpha);
    }

    /** 모서리의 모양을 지키고 가운데만 늘인다. corner는 원본에서 모서리로 볼 너비, size는 그것을 그릴 너비. */
    static BufferedImage stretch(BufferedImage image, int corner, int width, int height, int size) {
        return stretch(image, corner, corner, width, height, size, size);
    }

    static BufferedImage stretch(BufferedImage image, int cornerX, int cornerY, int width, int height, int sizeX, int sizeY) {
        BufferedImage result = empty(width, height);
        int[] fromX = {0, cornerX, image.getWidth() - cornerX, image.getWidth()};
        int[] fromY = {0, cornerY, image.getHeight() - cornerY, image.getHeight()};
        int[] toX = {0, sizeX, width - sizeX, width};
        int[] toY = {0, sizeY, height - sizeY, height};
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                BufferedImage part = image.getSubimage(fromX[column], fromY[row], fromX[column + 1] - fromX[column], fromY[row + 1] - fromY[row]);
                copy(result, scale(part, toX[column + 1] - toX[column], toY[row + 1] - toY[row]), toX[column], toY[row]);
            }
        }
        return result;
    }

    /** 윗변을 왼쪽 변이 되도록 돌린다. 바깥쪽이 왼쪽으로 간다. */
    static BufferedImage leftSide(BufferedImage top) {
        BufferedImage result = empty(top.getHeight(), top.getWidth());
        for (int y = 0; y < top.getHeight(); y++) {
            for (int x = 0; x < top.getWidth(); x++) result.setRGB(y, x, top.getRGB(x, y));
        }
        return result;
    }

    /** 좌우로 뒤집는다. */
    static BufferedImage mirror(BufferedImage image) {
        BufferedImage result = empty(image.getWidth(), image.getHeight());
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) result.setRGB(image.getWidth() - 1 - x, y, image.getRGB(x, y));
        }
        return result;
    }
}
