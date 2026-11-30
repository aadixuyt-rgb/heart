package me.spunkyinsaan.heartindicator;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;

import java.awt.AWTException;
import java.awt.Rectangle;
import java.awt.GraphicsEnvironment;
import java.awt.Robot;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads a number from the user-selected desktop rectangle.
 *
 * This deliberately uses a small built-in bitmap recognizer instead of
 * requiring a separate native OCR installation. It is intended for bright,
 * high-contrast Minecraft HUD digits (white or yellow text).
 */
public final class ScreenHealthReader {
    private static final String[][] DIGITS = {
            {"01110", "10001", "10011", "10101", "11001", "10001", "01110"}, // 0
            {"00100", "01100", "00100", "00100", "00100", "00100", "01110"}, // 1
            {"01110", "10001", "00001", "00010", "00100", "01000", "11111"}, // 2
            {"11110", "00001", "00001", "01110", "00001", "00001", "11110"}, // 3
            {"00010", "00110", "01010", "10010", "11111", "00010", "00010"}, // 4
            {"11111", "10000", "10000", "11110", "00001", "00001", "11110"}, // 5
            {"01110", "10000", "10000", "11110", "10001", "10001", "01110"}, // 6
            {"11111", "00001", "00010", "00100", "01000", "01000", "01000"}, // 7
            {"01110", "10001", "10001", "01110", "10001", "10001", "01110"}, // 8
            {"01110", "10001", "10001", "01111", "00001", "00001", "01110"}  // 9
    };

    private static Robot robot;
    private static long lastScanMs;
    private static long lastValidMs;
    private static Float lastHealthPoints;
    private static String lastText = "";

    private ScreenHealthReader() {}

    public static void tick(MinecraftClient client) {
        Config config = Config.INSTANCE;
        if (!config.ocrEnabled || !config.ocrRegionSet
                || client.player == null || client.world == null
                || client.currentScreen != null || client.getWindow() == null) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastScanMs < 140L) return;
        lastScanMs = now;

        try {
            if (robot == null) robot = new Robot();
            BufferedImage image = capture(client.getWindow(), config);
            if (image == null || image.getWidth() < 3 || image.getHeight() < 3) return;

            Double detected = readNumber(image);
            if (detected != null && detected >= 0.0 && detected <= 10000.0) {
                float value = detected.floatValue();
                // Convert the selected source unit to Minecraft health points.
                lastHealthPoints = config.ocrInputPoints ? value : value * 2.0f;
                lastText = format(detected);
                lastValidMs = now;
            }
        } catch (AWTException | SecurityException ex) {
            // Keep the last valid value; some launchers restrict desktop capture.
        } catch (RuntimeException ex) {
            // A minimized or temporarily unavailable window should not break the client.
        }
    }

    private static BufferedImage capture(Window window, Config c) {
        int guiW = window.getScaledWidth();
        int guiH = window.getScaledHeight();
        double scale = window.getScaleFactor();
        int x = window.getX() + (int) Math.round(c.ocrRegionX * guiW * scale);
        int y = window.getY() + (int) Math.round(c.ocrRegionY * guiH * scale);
        int w = Math.max(1, (int) Math.round(c.ocrRegionW * guiW * scale));
        int h = Math.max(1, (int) Math.round(c.ocrRegionH * guiH * scale));

        Rectangle bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        x = Math.max(bounds.x, Math.min(x, bounds.x + bounds.width - 1));
        y = Math.max(bounds.y, Math.min(y, bounds.y + bounds.height - 1));
        w = Math.max(1, Math.min(w, bounds.x + bounds.width - x));
        h = Math.max(1, Math.min(h, bounds.y + bounds.height - y));
        return robot.createScreenCapture(new Rectangle(x, y, w, h));
    }

    private static Double readNumber(BufferedImage image) {
        Double best = null;
        double bestScore = Double.MAX_VALUE;
        for (int threshold : new int[]{90, 115, 140, 165, 190}) {
            Candidate candidate = recognize(image, threshold);
            if (candidate != null && candidate.score < bestScore) {
                best = candidate.value;
                bestScore = candidate.score;
            }
        }
        return bestScore <= 0.38 ? best : null;
    }

    private static Candidate recognize(BufferedImage image, int threshold) {
        int width = image.getWidth();
        int height = image.getHeight();
        boolean[][] pixels = new boolean[height][width];
        boolean any = false;

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int rgb = image.getRGB(x, y);
                int red = (rgb >> 16) & 255;
                int green = (rgb >> 8) & 255;
                int blue = rgb & 255;
                int luminance = (red * 3 + green * 6 + blue) / 10;
                pixels[y][x] = luminance >= threshold;
                any |= pixels[y][x];
            }
        }
        if (!any) return null;

        List<int[]> groups = new ArrayList<>();
        int start = -1;
        int lastActive = -1;
        for (int x = 0; x < width; x++) {
            boolean active = false;
            for (int y = 0; y < height; y++) {
                if (pixels[y][x]) {
                    active = true;
                    break;
                }
            }
            if (active) {
                if (start < 0) start = x;
                if (lastActive >= 0 && x - lastActive > 2) {
                    groups.add(new int[]{start, lastActive + 1});
                    start = x;
                }
                lastActive = x;
            }
        }
        if (start >= 0 && lastActive >= start) groups.add(new int[]{start, lastActive + 1});
        if (groups.isEmpty() || groups.size() > 12) return null;

        StringBuilder text = new StringBuilder();
        double totalScore = 0.0;
        int recognized = 0;
        for (int[] group : groups) {
            int minY = height, maxY = -1;
            for (int x = group[0]; x < group[1]; x++) {
                for (int y = 0; y < height; y++) {
                    if (pixels[y][x]) {
                        minY = Math.min(minY, y);
                        maxY = Math.max(maxY, y);
                    }
                }
            }
            int gw = group[1] - group[0];
            int gh = maxY - minY + 1;
            if (gh <= 0) continue;

            // A tiny component at the bottom of the text is treated as a decimal point.
            if (gw <= 2 && gh <= 2 && minY > height * 0.52 && recognized > 0) {
                text.append('.');
                continue;
            }

            Match match = matchDigit(pixels, group[0], minY, gw, gh);
            if (match == null || match.score > 0.38) {
                // A slash or other suffix often separates current health from maximum health.
                if (recognized > 0) break;
                continue;
            }
            text.append((char) ('0' + match.digit));
            totalScore += match.score;
            recognized++;
        }

        if (recognized == 0) return null;
        String valueText = text.toString();
        int dot = valueText.indexOf('.');
        if (dot >= 0 && dot != valueText.lastIndexOf('.')) {
            valueText = valueText.substring(0, valueText.lastIndexOf('.'));
        }
        if (valueText.endsWith(".")) valueText = valueText.substring(0, valueText.length() - 1);
        try {
            double value = Double.parseDouble(valueText);
            if (!Double.isFinite(value)) return null;
            return new Candidate(value, totalScore / recognized);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static Match matchDigit(boolean[][] pixels, int x0, int y0, int width, int height) {
        int bestDigit = -1;
        double bestScore = Double.MAX_VALUE;

        // Keep narrow glyphs such as "1" narrow. The blank side columns are
        // part of the font template even though they are absent from its bounds.
        int templateWidth = Math.max(width, (int) Math.round(height * 5.0 / 7.0));
        int leftPadding = (templateWidth - width) / 2;

        for (int digit = 0; digit < DIGITS.length; digit++) {
            int errors = 0;
            for (int ty = 0; ty < 7; ty++) {
                int sy = y0 + Math.min(height - 1, (int) ((ty + 0.5) * height / 7.0));
                for (int tx = 0; tx < 5; tx++) {
                    int sampleX = (int) ((tx + 0.5) * templateWidth / 5.0);
                    int sx = x0 + sampleX - leftPadding;
                    boolean actual = sx >= x0 && sx < x0 + width && pixels[sy][sx];
                    boolean expected = DIGITS[digit][ty].charAt(tx) == '1';
                    if (actual != expected) errors++;
                }
            }
            double score = errors / 35.0;
            if (score < bestScore) {
                bestScore = score;
                bestDigit = digit;
            }
        }
        return bestDigit < 0 ? null : new Match(bestDigit, bestScore);
    }

    private static String format(double value) {
        // Keep values on whole or half-heart boundaries; avoid noisy OCR decimals.
        double rounded = Math.round(value * 2.0) / 2.0;
        if (rounded == Math.rint(rounded)) return Long.toString(Math.round(rounded));
        return String.format(java.util.Locale.ROOT, "%.1f", rounded);
    }

    public static void reset() {
        lastHealthPoints = null;
        lastText = "";
        lastValidMs = 0L;
        lastScanMs = 0L;
    }

    public static boolean hasValue() {
        return lastHealthPoints != null;
    }

    public static float getHealthPoints() {
        return lastHealthPoints == null ? 0f : lastHealthPoints;
    }

    public static String getLastText() {
        return lastText;
    }

    public static long getLastValidMs() {
        return lastValidMs;
    }

    private record Candidate(double value, double score) {}
    private record Match(int digit, double score) {}
}
