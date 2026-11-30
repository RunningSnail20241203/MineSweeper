package com.local.minesweeper;

final class GamePaletteTest {
    public static void main(String[] args) {
        GamePalette[] palettes = GamePalette.values();
        int[] swatches = { 0xff315447, 0xff759bb6, 0xffb79670, 0xffc0909f, 0xff98a7b4 };
        String[] ids = { "PINE", "SKY", "SAND", "BLOSSOM", "SNOW" };
        String[] labels = { "松林", "晴空", "暖砂", "浅樱", "雪原" };
        if (palettes.length != swatches.length
                || GamePalette.fromId(null) != GamePalette.PINE
                || GamePalette.fromId("unrecognized") != GamePalette.PINE) {
            throw new AssertionError("Expected five palettes and the Pine fallback");
        }
        for (GamePalette palette : palettes) {
            int index = palette.ordinal();
            if (GamePalette.fromId(ids[index]) != palette || !palette.name().equals(ids[index])
                    || palette.swatch != swatches[index] || !palette.label.equals(labels[index])) {
                throw new AssertionError("Palette order, appearance or stored ID changed: " + palette);
            }
            for (int fill : new int[] { palette.background, palette.surface, palette.panel, palette.revealed }) {
                if (luminance(fill) > .8) throw new AssertionError(palette + " fill is too bright");
            }
            requireContrast(palette, "body text", palette.text, palette.surface, 4.5);
            if (contrast(palette.text, palette.surface) > 6.5) {
                throw new AssertionError(palette + " body text contrast is too strong");
            }
            requireContrast(palette, "title", palette.text, palette.backdropStart, 4.5);
            requireContrast(palette, "board subtitle", palette.muted, palette.backdropStart, 4.5);
            requireContrast(palette, "secondary text", palette.muted, palette.panel, 4.5);
            requireContrast(palette, "primary button", palette.onAccent, palette.accent, 4.5);
            requireContrast(palette, "pressed primary button", palette.onAccent, palette.pressedAccent, 4.5);
            requireContrast(palette, "pressed secondary button", palette.text, palette.pressedPanel, 4.5);
            requireContrast(palette, "result stat label", palette.muted, palette.resultStat, 4.5);
            requireContrast(palette, "win stat", palette.accent, palette.resultStat, 4.5);
            requireContrast(palette, "loss stat", palette.danger, palette.resultStat, 4.5);
            requireContrast(palette, "selected swatch outline", palette.accent, palette.surface, 3);
            requireContrast(palette, "flag", palette.accent, palette.swatch, 3);
            requireContrast(palette, "wrong flag", palette.danger, palette.swatch, 3);
            requireContrast(palette, "exploded mine", palette.shadow, palette.hitMine, 3);
            for (int digit = 1; digit <= 8; digit++) {
                requireContrast(palette, "number " + digit, palette.numbers[digit], palette.revealed, 4.5);
            }
        }
        System.out.println("All five palettes passed ID, swatch, brightness and contrast checks.");
    }

    private static void requireContrast(GamePalette palette, String role, int foreground, int background,
                                        double minimum) {
        double ratio = contrast(foreground, background);
        if (ratio < minimum) throw new AssertionError(palette + " " + role + " contrast: " + ratio);
    }

    private static double contrast(int foreground, int background) {
        double a = luminance(foreground), b = luminance(background);
        return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
    }

    private static double luminance(int rgb) {
        return .2126 * channel(rgb >> 16) + .7152 * channel(rgb >> 8) + .0722 * channel(rgb);
    }

    private static double channel(int bits) {
        double srgb = (bits & 255) / 255.0;
        return srgb <= .04045 ? srgb / 12.92 : Math.pow((srgb + .055) / 1.055, 2.4);
    }
}
