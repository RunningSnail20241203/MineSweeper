package com.local.minesweeper;

enum GamePalette {
    CLASSIC("经典", 0xff31574a, 0xff102720, 0xff203f34, 0xff17362d, 0xff204238,
            0xff467163, 0xfff3f3df, 0xff9fbab0, 0xffefd184, 0xffdfead2,
            0xffddbb70, 0xffaee3c1, 0xff86d7f5, 0xffff977d,
            0xff102d25, 0xff396151, 0xf2213e35, 0xff071915, 0xff1b3530, 0xff2b4a40),
    PINE("树林", 0xff496b35, 0xff263d21, 0xff52613a, 0xff344a2b, 0xff3d572f,
            0xff708853, 0xfffff4d3, 0xffdce9b8, 0xffffd78b, 0xffe6eac2,
            0xffecc278, 0xffcce09a, 0xffdfeab1, 0xffffa58c,
            0xff263f23, 0xff587446, 0xf2364d2e, 0xff14230f, 0xff30442a, 0xff394f2d);

    final String label;
    final int swatch, background, backdropStart, surface, panel, border, text, muted, accent, revealed;
    final int onAccent, pressedAccent, pressedPanel, decor, secondary, danger, hitMine, shadow, highlight, grid, gridBorder;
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

        shadow = background;
        onAccent = background;
        this.pressedAccent = pressedAccent;
        pressedPanel = swatch;
        this.decor = decor;
        this.secondary = secondary;
        this.danger = danger;
        hitMine = mix(danger, 0xffae5046, .35f);
        highlight = text;
        this.grid = grid;
        this.gridBorder = gridBorder;
        this.notice = notice;
        this.resultShade = resultShade;
        this.resultPanel = resultPanel;
        this.resultStat = resultStat;
        numbers = new int[] { revealed, 0xff3176a6, 0xff307657, 0xffb65745,
                0xff7754a9, 0xff976530, 0xff266e70, 0xff483c39, 0xff4f665a };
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
}
