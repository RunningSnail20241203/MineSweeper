package com.local.minesweeper;

final class GamePaletteTest {
    public static void main(String[] args) {
        GamePalette[] palettes = GamePalette.values();
        int[] swatches = { 0xff31574a, 0xff73b5de, 0xffd3a86d, 0xffe59eae, 0xffb5c2cd };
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
            if (palette == GamePalette.PINE) continue;
            requireContrast(palette, "body text", palette.text, palette.surface, 4.5);
            requireContrast(palette, "secondary text", palette.muted, palette.panel, 4.5);
            requireContrast(palette, "primary button", palette.onAccent, palette.accent, 4.5);
            requireContrast(palette, "selected swatch outline", palette.accent, palette.surface, 3);
            requireContrast(palette, "flag", palette.accent, palette.swatch, 3);
            requireContrast(palette, "wrong flag", palette.danger, palette.swatch, 3);
            requireContrast(palette, "exploded mine", palette.shadow, palette.hitMine, 3);
            for (int digit = 1; digit <= 8; digit++) {
                requireContrast(palette, "number " + digit, palette.numbers[digit], palette.revealed, 4.5);
            }
        }
        System.out.println("All five palette IDs, swatches and light-theme contrast checks passed.");
    }

    private static void requireContrast(GamePalette palette, String role, int foreground, int background,
                                        double minimum) {
        double a = luminance(foreground), b = luminance(background);
        double ratio = (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
        if (ratio < minimum) throw new AssertionError(palette + " " + role + " contrast: " + ratio);
    }

    private static double luminance(int rgb) {
        return .2126 * channel(rgb >> 16) + .7152 * channel(rgb >> 8) + .0722 * channel(rgb);
    }

    private static double channel(int bits) {
        double srgb = (bits & 255) / 255.0;
        return srgb <= .04045 ? srgb / 12.92 : Math.pow((srgb + .055) / 1.055, 2.4);
    }
}
