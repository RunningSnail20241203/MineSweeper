package com.local.minesweeper;

final class GamePaletteTest {
    public static void main(String[] args) {
        GamePalette classic = GamePalette.CLASSIC;
        GamePalette woodland = GamePalette.PINE;
        GamePalette candy = GamePalette.CANDY;
        if (GamePalette.values().length != 3 || GamePalette.fromId("CLASSIC") != classic
                || GamePalette.fromId("PINE") != woodland
                || GamePalette.fromId("CANDY") != candy
                || classic.swatch != 0xff31574a || !classic.label.equals("经典")
                || woodland.swatch != 0xff496b35 || !woodland.label.equals("树林")
                || !candy.label.equals("糖果")) {
            throw new AssertionError("Expected Classic, Woodland and Candy as the selectable themes");
        }
        for (String previousId : new String[] { null, "unrecognized", "SKY", "SAND", "BLOSSOM", "SNOW" }) {
            if (GamePalette.fromId(previousId) != classic)
                throw new AssertionError("Palette ID did not fall back to Classic: " + previousId);
        }
        for (GamePalette palette : GamePalette.values()) checkColors(palette);
        for (int fill : new int[] { candy.background, candy.swatch, candy.grid, candy.revealed, candy.surface }) {
            if (luminance(fill) < .55) throw new AssertionError("Candy play surfaces should stay light");
        }
        System.out.println("Classic, Woodland and Candy passed ID, fallback, swatch, brightness and contrast checks.");
    }

    private static void checkColors(GamePalette palette) {
        for (int fill : new int[] { palette.background, palette.surface, palette.panel, palette.revealed }) {
            if (luminance(fill) > .8) throw new AssertionError(palette + " fill is too bright");
        }
        requireContrast(palette, "body text", palette.text, palette.surface, 4.5);
        requireContrast(palette, "title", palette.text, palette.backdropStart, 4.5);
        requireContrast(palette, "board subtitle", palette.muted, palette.backdropStart, 4.5);
        requireContrast(palette, "secondary text", palette.muted, palette.panel, 4.5);
        requireContrast(palette, "primary button", palette.primaryText, palette.primaryFill, 4.5);
        requireContrast(palette, "pressed primary button", palette.primaryText, palette.primaryPressed, 4.5);
        requireContrast(palette, "pressed secondary button", palette.text, palette.pressedPanel, 4.5);
        requireContrast(palette, "result stat label", palette.muted, palette.resultStat, 4.5);
        requireContrast(palette, "win stat", palette.accent, palette.resultStat, 4.5);
        requireContrast(palette, "loss stat", palette.danger, palette.resultStat, 4.5);
        requireContrast(palette, "flag", palette.accent, palette.swatch, 3);
        requireContrast(palette, "wrong flag", palette.danger, palette.swatch, 3);
        requireContrast(palette, "exploded mine", palette.shadow, palette.hitMine, 3);
        for (int digit = 1; digit <= 8; digit++) {
            requireContrast(palette, "number " + digit, palette.numbers[digit], palette.revealed, 4.5);
        }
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
