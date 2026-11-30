package com.local.minesweeper;

enum GamePalette {
    PINE("松林", 0xff315447, 0xff11251e, 0xff1d382f, 0xff193229, 0xff1f3c31,
            0xff45675a, 0xff9dad9e, 0xff95a59a, 0xffb7a16d, 0xffafbea7),
    SKY("晴空", 0xff759bb6, 0xffccdce5, 0xffc2d3df, 0xffd4e1e8, 0xffc8d8e1,
            0xff708797, 0xff435863, 0xff465b68, 0xff304b5e, 0xffd5e1e9),
    SAND("暖砂", 0xffb79670, 0xffe0d1b9, 0xffdacbb2, 0xffe8dac5, 0xffddcfb8,
            0xff93816a, 0xff5d503f, 0xff605442, 0xff584024, 0xffe8dbc7),
    BLOSSOM("浅樱", 0xffc0909f, 0xffe3cdd4, 0xffdac2cb, 0xffe8d5dc, 0xffdec8d0,
            0xff967583, 0xff604a55, 0xff634d58, 0xff593849, 0xffe9d6dd),
    SNOW("雪原", 0xff98a7b4, 0xffd4dce3, 0xffc7d1db, 0xffdce2e8, 0xffcfd8e0,
            0xff7d8c9a, 0xff465460, 0xff495865, 0xff384b5c, 0xffdce3e8);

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

        boolean pine = ordinal() == 0;
        shadow = pine ? background : text;
        onAccent = pine ? 0xff222e25 : mix(panel, accent, .08f);
        pressedAccent = mix(accent, shadow, .13f);
        pressedPanel = mix(panel, swatch, .16f);
        decor = pine ? 0xff86a594 : swatch;
        secondary = pine ? 0xff78979f : border;
        danger = pine ? 0xffcc9689 : 0xff74343f;
        hitMine = pine ? 0xffb77d71 : 0xffc9a3aa;
        highlight = pine ? text : onAccent;
        grid = pine ? 0xff142e26 : panel;
        gridBorder = pine ? 0xff365449 : border;
        notice = pine ? panel : surface;
        resultShade = pine ? 0xff0e211b : text;
        resultPanel = pine ? 0xff19342b : surface;
        resultStat = pine ? 0xff1e3a30 : panel;
        numbers = pine ? new int[] { revealed, 0xff2a4758, 0xff2d4c3b, 0xff67363b,
                0xff543e61, 0xff60422e, 0xff254e51, 0xff4d4139, 0xff414b48 }
                : new int[] { revealed, 0xff31566e, 0xff355b48, 0xff773e46,
                0xff654c73, 0xff754f33, 0xff2d6063, 0xff584a44, 0xff4e5962 };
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
