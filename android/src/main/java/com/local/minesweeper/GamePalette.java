package com.local.minesweeper;

enum GamePalette {
    PINE("松林", 0xff31574a, 0xff102720, 0xff203f34, 0xff17362d, 0xff204238,
            0xff467163, 0xfff3f3df, 0xff9fbab0, 0xffefd184, 0xffdfead2),
    SKY("晴空", 0xff73b5de, 0xffeaf6ff, 0xffd0e9f9, 0xfff4fbff, 0xffd8edf8,
            0xff5f839b, 0xff182f45, 0xff385970, 0xff1a5275, 0xfff4faff),
    SAND("暖砂", 0xffd3a86d, 0xfffff3e1, 0xfff6dfbe, 0xfffff9ef, 0xfff5e6cc,
            0xff997348, 0xff3a281a, 0xff654f37, 0xff704616, 0xfffff7e9),
    BLOSSOM("浅樱", 0xffe59eae, 0xfffff0f3, 0xfff8dce6, 0xfffff7fa, 0xfff5e3eb,
            0xff9c687c, 0xff432736, 0xff71495d, 0xff803551, 0xfffff6f9),
    SNOW("雪原", 0xffb5c2cd, 0xfff2f5f8, 0xffe0e7ee, 0xfffafcfe, 0xffe6ecf2,
            0xff718194, 0xff253342, 0xff495969, 0xff394e64, 0xfff7f9fc);

    final String label;
    final int swatch, background, backdropStart, surface, panel, border, text, muted, accent, revealed;
    final int onAccent, pressedAccent, decor, secondary, danger, hitMine, shadow, highlight, grid, gridBorder;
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
        onAccent = pine ? background : 0xffffffff;
        pressedAccent = pine ? 0xffddbb70 : mix(accent, text, .22f);
        decor = pine ? 0xffaee3c1 : swatch;
        secondary = pine ? 0xff86d7f5 : border;
        danger = pine ? 0xffff977d : 0xff9c293b;
        hitMine = pine ? mix(danger, 0xffae5046, .35f) : 0xffeea2aa;
        shadow = pine ? background : text;
        highlight = pine ? text : onAccent;
        grid = pine ? 0xff102d25 : panel;
        gridBorder = pine ? 0xff396151 : border;
        notice = pine ? 0xf2213e35 : surface;
        resultShade = pine ? 0xff071915 : text;
        resultPanel = pine ? 0xff1b3530 : surface;
        resultStat = pine ? 0xff2b4a40 : panel;
        numbers = pine ? new int[] { revealed, 0xff3176a6, 0xff307657, 0xffb65745,
                0xff7754a9, 0xff976530, 0xff266e70, 0xff483c39, 0xff4f665a }
                : new int[] { revealed, 0xff155785, 0xff215c40, 0xffa12f3d,
                0xff60438a, 0xff794714, 0xff1d5d61, 0xff483c39, 0xff495c54 };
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
