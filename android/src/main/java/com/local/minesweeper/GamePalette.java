package com.local.minesweeper;

enum GamePalette {
    PINE("树林", 0xff496b35, 0xff263d21, 0xff52613a, 0xff344a2b, 0xff3d572f,
            0xff708853, 0xfffff4d3, 0xffdce9b8, 0xffffd78b, 0xffe6eac2);

    final String label;
    final int swatch, background, backdropStart, surface, panel, border, text, muted, accent, revealed;
    final int onAccent, pressedAccent, pressedPanel, decor, secondary, danger, hitMine, shadow, highlight, grid, gridBorder;
    final int notice, resultShade, resultPanel, resultStat;
    final int[] numbers, confetti;

    GamePalette(String label, int swatch, int background, int backdropStart, int surface, int panel,
                int border, int text, int muted, int accent, int revealed) {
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
        pressedAccent = 0xffecc278;
        pressedPanel = swatch;
        decor = 0xffcce09a;
        secondary = 0xffdfeab1;
        danger = 0xffffa58c;
        hitMine = mix(danger, 0xffae5046, .35f);
        highlight = text;
        grid = 0xff263f23;
        gridBorder = 0xff587446;
        notice = 0xf2364d2e;
        resultShade = 0xff14230f;
        resultPanel = 0xff30442a;
        resultStat = 0xff394f2d;
        numbers = new int[] { revealed, 0xff3176a6, 0xff307657, 0xffb65745,
                0xff7754a9, 0xff976530, 0xff266e70, 0xff483c39, 0xff4f665a };
        confetti = new int[] { accent, decor, secondary, danger, text };
    }

    static GamePalette fromId(String id) {
        for (GamePalette palette : values()) {
            if (palette.name().equals(id)) return palette;
        }
        return PINE;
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
