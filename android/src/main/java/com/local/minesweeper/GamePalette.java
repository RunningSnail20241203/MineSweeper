package com.local.minesweeper;

enum GamePalette {
    CLASSIC("经典", 0xff31574a, 0xff102720, 0xff203f34, 0xff17362d, 0xff204238,
            0xff467163, 0xfff3f3df, 0xff9fbab0, 0xffefd184, 0xffdfead2,
            0xffddbb70, 0xffaee3c1, 0xff86d7f5, 0xffff977d,
            0xff102d25, 0xff396151, 0xf2213e35, 0xff071915, 0xff1b3530, 0xff2b4a40),
    PINE("树林", 0xff496b35, 0xff263d21, 0xff52613a, 0xff344a2b, 0xff3d572f,
            0xff708853, 0xfffff4d3, 0xffdce9b8, 0xffffd78b, 0xffe6eac2,
            0xffecc278, 0xffcce09a, 0xffdfeab1, 0xffffa58c,
            0xff263f23, 0xff587446, 0xf2364d2e, 0xff14230f, 0xff30442a, 0xff394f2d),
    CANDY("糖果", 0xff83cff4, 0xff8ad0f2, 0xff67bde9, 0xffbce1f4, 0xffa9d7f2,
            0xff5898c3, 0xff153856, 0xff204567, 0xff734411, 0xffc5e4f3,
            0xff704317, 0xffa5d461, 0xffffca72, 0xff903a3d,
            0xff8dcef0, 0xff5998c1, 0xf2c7e5f4, 0xff71aed4, 0xffbde1f5, 0xffc4e3f3);

    final String label;
    final int swatch, background, backdropStart, surface, panel, border, text, muted, accent, revealed;
    final int onAccent, primaryFill, primaryPressed, primaryText, pressedPanel;
    final int decor, secondary, danger, hitMine, shadow, highlight, grid, gridBorder;
    final int notice, resultShade, resultPanel, resultStat;
    final int[] numbers, confetti;

    GamePalette(String label, int swatch, int background, int backdropStart, int surface, int panel,
                int border, int text, int muted, int accent, int revealed,
                int pressedAccent, int decor, int secondary, int danger,
                int grid, int gridBorder, int notice, int resultShade, int resultPanel, int resultStat) {
        this.label = label;
        this.swatch = swatch;
        this.background = background;
        this.backdropStart = backdropStart;
        this.surface = surface;
        this.panel = panel;
        this.border = border;
        this.text = text;
        this.muted = muted;
        this.accent = accent;
        this.revealed = revealed;

        boolean lightBackground = luminance(background) > .5;
        shadow = lightBackground ? text : background;
        onAccent = contrast(background, accent) >= 4.5 ? background : 0xffffffff;
        primaryFill = lightBackground ? secondary : accent;
        primaryPressed = lightBackground ? mix(secondary, text, .18f) : pressedAccent;
        primaryText = lightBackground ? text : onAccent;
        pressedPanel = swatch;
        this.decor = decor;
        this.secondary = secondary;
        this.danger = danger;
        hitMine = lightBackground ? mix(danger, resultPanel, .77f) : mix(danger, 0xffae5046, .35f);
        highlight = text;
        this.grid = grid;
        this.gridBorder = gridBorder;
        this.notice = notice;
        this.resultShade = resultShade;
        this.resultPanel = resultPanel;
        this.resultStat = resultStat;
        numbers = digits(revealed);
        confetti = new int[] { accent, decor, secondary, danger, text };
    }

    static GamePalette fromId(String id) {
        for (GamePalette palette : values()) {
            if (palette.name().equals(id)) return palette;
        }
        return CLASSIC;
    }

    static int mix(int a, int b, float ratio) {
        int red = mixChannel(a >> 16, b >> 16, ratio);
        int green = mixChannel(a >> 8, b >> 8, ratio);
        int blue = mixChannel(a, b, ratio);
        return 0xff000000 | red << 16 | green << 8 | blue;
    }

    private static int mixChannel(int a, int b, float ratio) {
        int start = a & 255;
        return Math.round(start + ((b & 255) - start) * ratio);
    }

    private static int[] digits(int background) {
        int[] anchors = { 0xff3176a6, 0xff307657, 0xffb65745, 0xff7754a9,
                0xff976530, 0xff266e70, 0xff483c39, 0xff4f665a };
        int[] colors = new int[anchors.length + 1];
        colors[0] = background;
        for (int index = 0; index < anchors.length; index++) colors[index + 1] = legible(anchors[index], background);
        return colors;
    }

    private static int legible(int color, int background) {
        int target = luminance(background) > .5 ? 0xff000000 : 0xffffffff;
        int result = color;
        for (int step = 1; step <= 20; step++) {
            result = mix(color, target, step / 20f);
            if (contrast(result, background) >= 4.5) break;
        }
        return result;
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
