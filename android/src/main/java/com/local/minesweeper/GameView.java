package com.local.minesweeper;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Base64;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.widget.Button;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.local.minesweeper.GamePalette.mix;

final class GameView extends View {
    private enum Scene { SPLASH, HOME, BOARD, RESULT }

    private static final float WIDTH = 400;
    private static final GamePalette[] PALETTES = GamePalette.values();
    private static final String PALETTE_KEY = "palette";
    private static final int PALETTE_WAVE_MILLIS = 420;
    private static final int SWATCH_PRESS_MILLIS = 85, SWATCH_RELEASE_MILLIS = 120;
    private static final float SWATCH_ROW_LEFT = 40, SWATCH_WIDTH = 64;
    private static final float SWATCH_TOP = 24, SWATCH_BOTTOM = 42;
    private static final String[] NUMBER_TEXT = { "", "1", "2", "3", "4", "5", "6", "7", "8" };
    private static final String[] LEVELS = { "初级", "中级", "高级", "自定义" };
    private static final int[][] PRESETS = { {9, 9, 10}, {16, 16, 40}, {16, 30, 99} };
    private static final int SAVE_VERSION = 1;
    private static final long FLAG_HOLD_MILLIS = 320;
    private static final int REVEAL_ANIMATION_MILLIS = 110;
    private static final int DETAIL_CELL_SIZE = 20;
    private static final int OVERVIEW_CELL_SIZE = 4;

    private final Activity activity;
    private final GameAudio audio;
    private GameDialog gameDialog;
    private final String appName;
    private final SharedPreferences preferences;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF gameArea = new RectF();
    private final RectF overviewBounds = new RectF();
    private final ArrayList<Hit> hits = new ArrayList<>();
    private final ArrayList<Integer> changed = new ArrayList<>();
    private final Random random = new Random();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ScaleGestureDetector pinch;
    private final Runnable hold = this::longPress;
    private final Runnable clockTick = this::invalidate;

    private Scene scene = Scene.SPLASH, previous;
    private long sceneAt = SystemClock.uptimeMillis();
    private int selection, customWidth = 12, customHeight = 16, customMineRate = 17;
    private int customMines = Minefield.minesForRate(customWidth, customHeight, customMineRate);
    private boolean noGuess, flagTool, running, mixingInput, boardFadeIn;
    private Minefield field;
    private long accumulated, started, entranceAt, resultAt, explosionAt, activeUntil, generationVersion;
    private long[] reveals = new long[0], flags = new long[0];
    private byte[] entryRings = new byte[0];
    private Bitmap overview;
    private int[] overviewRow;
    private float entryDelay;
    private Future<?> generation;
    private String generationNote;
    private float density = 1, viewportLeft, height = 720, unit = 1, zoom = 1, left, top, pinchX, pinchY;
    private long fitAt;
    private float fitFromZoom, fitFromX, fitFromY;
    private GamePalette palette, paletteBase;
    private final LinearGradient[] backdrops = new LinearGradient[PALETTES.length];
    private final ArrayList<PaletteWave> paletteWaves = new ArrayList<>();
    private final PaletteAccessibility paletteAccessibility = new PaletteAccessibility();
    private final long[] swatchReleasedAt = new long[PALETTES.length];
    private final float[] swatchReleaseScale = new float[PALETTES.length];
    private int pressedSwatch = -1;
    private long swatchPressedAt;
    private float swatchPressScale;
    private boolean swatchCanceled;
    private Hit armedHit;
    private int pressed = -1, rebounding = -1;
    private long pressedAt, releasedAt;
    private boolean dragging, boardGesture, moveArmed;
    private float downX, downY, dragLeft, dragTop;

    GameView(Activity activity, GameAudio audio) {
        super(activity);
        this.activity = activity;
        this.audio = audio;
        appName = activity.getString(activity.getApplicationInfo().labelRes);
        preferences = activity.getSharedPreferences("minesweeper", Activity.MODE_PRIVATE);
        palette = GamePalette.fromId(preferences.getString(PALETTE_KEY, null));
        audio.setPalette(palette);
        setFocusable(true);
        setClickable(true);
        setSoundEffectsEnabled(false);
        restore();
        if (field != null) {
            selection = field.preset;
            noGuess = field.noGuess;
            if (selection == 3) {
                customWidth = field.columns;
                customHeight = field.rows;
                customMines = field.mines;
                customMineRate = field.mineRate;
            }
        }
        pinch = new ScaleGestureDetector(activity, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector event) {
                if (!boardGesture || scene != Scene.BOARD) return false;
                stopPress();
                dragging = true;
                fitAt = 0;
                pinchX = toBoardX(event.getFocusX());
                pinchY = event.getFocusY() / density;
                return true;
            }

            @Override public boolean onScale(ScaleGestureDetector event) {
                float pointX = toBoardX(event.getFocusX()), pointY = event.getFocusY() / density;
                float next = clamp(zoom * event.getScaleFactor(), .72f, Math.max(1, 110 / unit));
                float ratio = next / zoom;
                left = pointX - (pinchX - left) * ratio;
                top = pointY - (pinchY - top) * ratio;
                zoom = next;
                pinchX = pointX;
                pinchY = pointY;
                constrainPan();
                invalidate();
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
        setContentDescription(appName);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w == 0 || h == 0) return;
        density = Math.min(w / WIDTH, h / 552f);
        viewportLeft = (w - WIDTH * density) / 2;
        height = h / density;
        gameArea.set(20, 149, WIDTH - 20, Math.max(210, height - 114));
        for (GamePalette theme : PALETTES) {
            backdrops[theme.ordinal()] = new LinearGradient(0, 0, WIDTH, height,
                    theme.backdropStart, theme.background, Shader.TileMode.CLAMP);
        }
        fitImmediately();
    }

    @Override protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        removeCallbacks(clockTick);
        if (scene == Scene.SPLASH && now - sceneAt >= 940) transition(Scene.HOME);
        if (scene == Scene.BOARD && resultAt > 0 && now >= resultAt) {
            resultAt = 0;
            transition(Scene.RESULT);
        }
        if (fitAt > 0) advanceFit(now);
        while (!paletteWaves.isEmpty() && now - paletteWaves.get(0).startedAt >= PALETTE_WAVE_MILLIS) {
            paletteBase = paletteWaves.remove(0).theme;
        }
        hits.clear();
        canvas.save();
        canvas.translate(viewportLeft, 0);
        canvas.scale(density, density);
        float phase = progress(now - sceneAt, 285);
        mixingInput = (previous != null || boardFadeIn) && phase < 1;
        if (!paletteWaves.isEmpty()) {
            drawPaletteWaves(canvas, now);
        } else if (mixingInput) {
            drawBackdrop(canvas, palette);
            float easing = ease(phase);
            int layer = canvas.saveLayerAlpha(0, 0, WIDTH, height, (int)(255 * (1 - easing)));
            canvas.translate(0, -12 * easing);
            if (previous != null) drawScene(canvas, previous, now, false);
            canvas.restoreToCount(layer);
            layer = canvas.saveLayerAlpha(0, 0, WIDTH, height, (int)(255 * easing));
            canvas.translate(0, 22 * (1 - easing));
            drawScene(canvas, scene, now, true);
            canvas.restoreToCount(layer);
        } else {
            previous = null;
            boardFadeIn = false;
            drawBackdrop(canvas, palette);
            drawScene(canvas, scene, now, true);
        }
        canvas.restore();
        if (!running) return;
        if (scene == Scene.SPLASH || mixingInput || !paletteWaves.isEmpty() || now < activeUntil || fitAt > 0 ||
                (scene == Scene.RESULT && now - sceneAt < 1040))
            postInvalidateOnAnimation();
        else if (scene == Scene.BOARD && started != 0)
            postDelayed(clockTick, 1000 - elapsed(now) % 1000);
    }

    private void drawBackdrop(Canvas canvas, GamePalette theme) {
        canvas.drawColor(theme.background);
        paint.setColor(Color.WHITE);
        paint.setShader(backdrops[theme.ordinal()]);
        canvas.drawRect(0, 0, WIDTH, height, paint);
        paint.setShader(null);
    }

    private void drawPaletteWaves(Canvas canvas, long now) {
        drawBackdrop(canvas, paletteBase);
        drawHome(canvas, paletteBase, now, true);
        float margin = viewportLeft / density;
        for (PaletteWave wave : paletteWaves) {
            float phase = progress(now - wave.startedAt, PALETTE_WAVE_MILLIS);
            if (phase == 0) continue;
            float maxX = margin + Math.max(wave.x, WIDTH - wave.x);
            float maxY = Math.max(wave.y, height - wave.y);
            float radius = (float)Math.hypot(maxX, maxY) * phase * (2 - phase);
            canvas.save();
            path.reset();
            path.addCircle(wave.x, wave.y, radius, Path.Direction.CW);
            canvas.clipPath(path);
            drawBackdrop(canvas, wave.theme);
            drawHome(canvas, wave.theme, now, false);
            canvas.restore();
        }
    }

    private void drawScene(Canvas canvas, Scene page, long now, boolean interactive) {
        switch (page) {
            case SPLASH: drawSplash(canvas, now); break;
            case HOME: drawHome(canvas, palette, now, interactive); break;
            case BOARD: drawBoardScene(canvas, now, interactive); break;
            case RESULT:
                drawBoardScene(canvas, now, false);
                drawResult(canvas, now, interactive);
                break;
        }
    }

    private void drawSplash(Canvas canvas, long now) {
        float mid = height * .43f;
        float amount = scene == Scene.SPLASH ? ease(progress(now - sceneAt, 530)) : 1;
        halo(canvas, WIDTH / 2, mid, 138, color(palette.decor, .16f * amount));
        badge(canvas, WIDTH / 2, mid - 12 * (1 - amount), 43 + 12 * amount, palette.decor, false);
        text(canvas, appName, WIDTH / 2, mid + 108, 48, color(palette.text, amount), true, true);
    }

    private float homeCardTop() { return 105 + clamp((height - 500) * .32f, 24, 72); }

    private void drawHome(Canvas canvas, GamePalette theme, long now, boolean interactive) {
        float card = homeCardTop(), top = card - 105;
        halo(canvas, 305, top + 68, 154, color(theme.decor, .13f));
        drawPattern(canvas, theme, 217, top + 8);
        text(canvas, appName, 28, top + 72, 44, theme.text, true, false);

        round(canvas, 22, card, 378, card + 284, 24, theme.surface);
        outline(canvas, 22, card, 378, card + 284, 24, theme.border, 1);
        text(canvas, "模式", 41, card + 29, 15, theme.muted, true, false);
        button(canvas, theme, 40, card + 40, 194, card + 82, "经典", !noGuess, interactive, () -> chooseMode(false));
        button(canvas, theme, 206, card + 40, 360, card + 82, "无猜", noGuess, interactive, () -> chooseMode(true));
        text(canvas, "难度", 41, card + 106, 15, theme.muted, true, false);
        for (int i = 0; i < LEVELS.length; i++) {
            final int index = i;
            float x = 40 + i * 81;
            button(canvas, theme, x, card + 116, x + 76, card + 158, LEVELS[i], selection == i, interactive,
                    () -> selectLevel(index));
        }
        text(canvas, "配色", 41, card + 181, 15, theme.muted, true, false);
        for (int i = 0; i < PALETTES.length; i++) drawSwatch(canvas, theme, now, i);
        int[] config = configuration();
        text(canvas, config[0] + " × " + config[1] + "   ·   " + config[2] + " 雷",
                WIDTH / 2, card + 270, 17, theme.text, false, true);
        button(canvas, theme, 22, card + 296, 378, card + 348, "开始新游戏", true, interactive, this::newFromMenu);
        if (field != null) {
            button(canvas, theme, 22, card + 358, 378, card + 407,
                    field.isOver() ? "查看上局" : "继续上局",
                    false, interactive, this::showBoard);
        }
    }

    private void drawSwatch(Canvas canvas, GamePalette theme, long now, int index) {
        GamePalette choice = PALETTES[index];
        float x = swatchX(index), y = swatchY(), half = 19 * swatchScale(index, now);
        boolean selected = choice == palette;
        round(canvas, x - half, y - half, x + half, y + half, 8, choice.swatch);
        if (selected || index == paletteAccessibility.focused) {
            float edge = half + 4;
            outline(canvas, x - edge, y - edge, x + edge, y + edge, 11,
                    selected ? theme.accent : theme.text, selected ? 2 : 1);
        }
        text(canvas, choice.label, x, y + 35, 14, selected ? theme.text : theme.muted, selected, true);
    }

    private static float swatchX(int index) { return SWATCH_ROW_LEFT + SWATCH_WIDTH * (index + .5f); }

    private float swatchY() { return homeCardTop() + 210; }

    private int swatchAt(float x, float y) {
        float row = swatchY();
        float column = (x - SWATCH_ROW_LEFT) / SWATCH_WIDTH;
        if (column < 0 || column >= PALETTES.length || y < row - SWATCH_TOP || y >= row + SWATCH_BOTTOM) return -1;
        return (int)column;
    }

    private float swatchScale(int index, long now) {
        if (index == pressedSwatch) {
            float phase = ease(progress(now - swatchPressedAt, SWATCH_PRESS_MILLIS));
            return swatchPressScale + (.9f - swatchPressScale) * phase;
        }
        if (swatchReleasedAt[index] == 0) return 1;
        float phase = ease(progress(now - swatchReleasedAt[index], SWATCH_RELEASE_MILLIS));
        return 1 - (1 - swatchReleaseScale[index]) * (1 - phase);
    }

    private void drawPattern(Canvas canvas, GamePalette theme, float x, float y) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 4; col++) {
                float l = x + col * 38, t = y + row * 38;
                round(canvas, l, t, l + 33, t + 33, 8, color((row + col) % 3 == 1 ? theme.decor : theme.border, .22f));
            }
        }
        flag(canvas, x + 93, y + 53, 41, theme.accent);
    }

    private void drawBoardScene(Canvas canvas, long now, boolean interactive) {
        if (field == null) return;
        text(canvas, appName, 24, 52, 34, palette.text, true, false);
        text(canvas, (field.noGuess ? "无猜" : "经典") + " · " + LEVELS[field.preset], 25, 74, 14,
                palette.muted, false, false);
        button(canvas, palette, 303, 24, 378, 64, "菜单", false, interactive, this::showHome);
        metric(canvas, 20, 91, 193, 136, "用时", timeText(elapsed(now)));
        metric(canvas, 207, 91, 380, 136, "剩余雷数", Integer.toString(field.mines - field.flags));
        drawGrid(canvas, now);
        if (field.isOver()) {
            if (resultAt == 0) {
                button(canvas, palette, 20, height - 94, 380, height - 43, "查看结算", true, interactive,
                        () -> transition(Scene.RESULT));
            }
        } else {
            button(canvas, palette, 20, height - 95, 146, height - 43, "翻格", !flagTool, interactive,
                    () -> chooseTool(false));
            button(canvas, palette, 155, height - 95, 281, height - 43, "插旗", flagTool, interactive,
                    () -> chooseTool(true));
            button(canvas, palette, 291, height - 95, 380, height - 43, "全盘", false, interactive, this::startFit);
            text(canvas, flagTool ? "点按插旗 · 点数字批量标雷" : "点按翻格 · 长按插旗 · 双指缩放",
                    WIDTH / 2, height - 20, 13, palette.muted, false, true);
        }
        if (generation != null || generationNote != null) {
            float by = gameArea.bottom - 47;
            round(canvas, 49, by, 351, by + 34, 14, palette.notice);
            text(canvas, generation != null ? "正在生成无猜棋盘…" : generationNote,
                    WIDTH / 2, by + 23, 14, palette.text, false, true);
        }
    }

    private void metric(Canvas canvas, float l, float t, float r, float b, String label, String value) {
        round(canvas, l, t, r, b, 13, palette.panel);
        text(canvas, label, l + 12, t + 28, 13, palette.muted, false, false);
        text(canvas, value, r - 46, t + 30, 22, palette.text, true, true);
    }

    private void button(Canvas canvas, GamePalette theme, float l, float t, float r, float b, String label, boolean primary,
                        boolean interactive, Runnable action) {
        boolean down = armedHit != null && armedHit.label.equals(label);
        int fill = primary ? theme.accent : theme.panel;
        if (down) fill = primary ? theme.pressedAccent : theme.pressedPanel;
        float displacement = down ? 2 : 0;
        round(canvas, l, t + displacement, r, b - displacement, 14, fill);
        if (!primary) outline(canvas, l, t + displacement, r, b - displacement, 14, theme.border, 1);
        text(canvas, label, (l + r) / 2, (t + b) / 2 + 6, 16, primary ? theme.onAccent : theme.text, true, true);
        if (interactive) hits.add(new Hit(new RectF(l, t, r, b), label, action));
    }

    private void drawGrid(Canvas canvas, long now) {
        round(canvas, gameArea.left, gameArea.top, gameArea.right, gameArea.bottom, 16, palette.grid);
        canvas.save();
        path.reset();
        path.addRoundRect(gameArea, 16, 16, Path.Direction.CW);
        canvas.clipPath(path);
        float cellSize = unit * zoom;
        if (largeBoard() && (cellSize < OVERVIEW_CELL_SIZE || zoom <= 1)) drawOverview(canvas, cellSize);
        else drawTiles(canvas, now, cellSize);
        canvas.restore();
        outline(canvas, gameArea.left, gameArea.top, gameArea.right, gameArea.bottom, 16, palette.gridBorder, 1);
    }

    private void drawOverview(Canvas canvas, float cellSize) {
        if (overview == null) {
            overview = Bitmap.createBitmap(field.columns, field.rows, Bitmap.Config.ARGB_8888);
            overviewRow = new int[field.columns];
            if (field.state == Minefield.READY && field.flags == 0) overview.eraseColor(palette.swatch);
            else refreshOverview();
        }
        overviewBounds.set(left, top, left + field.columns * cellSize, top + field.rows * cellSize);
        canvas.drawBitmap(overview, null, overviewBounds, null);
    }

    private int overviewColor(int cell) {
        if (cell == field.exploded) return palette.danger;
        if (field.cells[cell] == Minefield.FLAGGED)
            return field.state == Minefield.LOST && field.numbers[cell] != Minefield.MINE ? palette.danger : palette.accent;
        if (field.state == Minefield.LOST && field.numbers[cell] == Minefield.MINE) return palette.muted;
        return field.cells[cell] == Minefield.OPEN ? palette.revealed : palette.swatch;
    }

    private void refreshOverview() {
        for (int row = 0; row < field.rows; row++) {
            int first = row * field.columns;
            for (int col = 0; col < field.columns; col++) overviewRow[col] = overviewColor(first + col);
            overview.setPixels(overviewRow, 0, field.columns, 0, row, field.columns, 1);
        }
    }

    private void updateOverview() {
        if (overview == null) return;
        if (field.isOver() || changed.size() > 4096) {
            refreshOverview();
        } else {
            for (int cell : changed)
                overview.setPixel(cell % field.columns, cell / field.columns, overviewColor(cell));
        }
    }

    private void drawTiles(Canvas canvas, long now, float cellSize) {
        float gap = Math.min(cellSize * .24f, Math.max(.44f, cellSize * .083f));
        int firstX = Math.max(0, (int)Math.floor((gameArea.left - left) / cellSize));
        int firstY = Math.max(0, (int)Math.floor((gameArea.top - top) / cellSize));
        int endX = Math.min(field.columns, (int)Math.ceil((gameArea.right - left) / cellSize));
        int endY = Math.min(field.rows, (int)Math.ceil((gameArea.bottom - top) / cellSize));
        boolean entering = entranceAt > 0 && now - entranceAt < 535;
        float mineAmount = field.state == Minefield.LOST ?
                (explosionAt > 0 ? progress(now - explosionAt - 445, 115) : 1) : 0;
        int[] pressGroup = moveArmed && field.cells[pressed] == Minefield.OPEN && canUseTool(pressed)
                ? field.neighborOffsets(pressed) : null;
        float pressedAmount = .30f + .70f * ease(progress(now - pressedAt, 75));
        float reboundAmount = .65f * (1 - ease(progress(now - releasedAt, 120)));
        for (int y = firstY; y < endY; y++) {
            for (int x = firstX; x < endX; x++) {
                int cell = y * field.columns + x;
                float entrance = 1;
                if (entering) {
                    float anim = now - entranceAt - entryRings[cell] * entryDelay;
                    if (anim < 0) continue;
                    entrance = progress(anim, 158);
                }
                long revealedAt = reveals.length == 0 ? 0 : reveals[cell];
                float open = field.cells[cell] == Minefield.OPEN ?
                        (revealedAt == 0 ? 1 : ease(progress(now - revealedAt, 91))) : 0;
                float flash = revealedAt == 0 || now < revealedAt ? 0 :
                        (1 - progress(now - revealedAt, REVEAL_ANIMATION_MILLIS)) * progress(now - revealedAt, 25);
                boolean hit = field.exploded == cell && field.state == Minefield.LOST;
                boolean mine = hit || (mineAmount > 0 && field.numbers[cell] == Minefield.MINE);
                int fill = mix(palette.swatch, palette.revealed, open);
                if (mine) fill = hit ? palette.hitMine : mix(palette.swatch, palette.revealed, mineAmount);
                if (flash > 0) fill = mix(fill, palette.accent, flash * .47f);
                float sink = cell == pressed ? pressedAmount : cell == rebounding ? reboundAmount : 0;
                if (pressGroup != null && field.cells[cell] == Minefield.COVERED &&
                        Minefield.contains(pressGroup, cell - pressed))
                    sink = pressedAmount * .65f;
                if (sink > 0) fill = mix(fill, palette.accent, .19f * sink);
                if (entrance < 1) fill = mix(fill, palette.decor, .25f * (1 - entrance));
                float l = left + x * cellSize + gap / 2, t = top + y * cellSize + gap / 2;
                float tile = cellSize - gap, cx = l + tile / 2, cy = t + tile / 2;
                float remaining = 1 - entrance;
                float scale = 1 - .63f * remaining * remaining * (2.6f * remaining - 1.6f);
                float half = tile * scale * (.5f - .07f * sink);
                cy += cellSize * .053f * sink;
                float radius = Math.min(9, cellSize / 6);
                if (cellSize < 7) {
                    paint.setColor(fill);
                    canvas.drawRect(cx - half, cy - half, cx + half, cy + half, paint);
                } else round(canvas, cx - half, cy - half, cx + half, cy + half, radius, fill);
                if (cellSize >= 12 && (open < .99f || sink > 0)) {
                    int edge = sink > 0 ? color(palette.accent, .58f * sink) : color(palette.border, .9f * (1 - open));
                    outline(canvas, cx - half, cy - half, cx + half, cy + half, radius, edge, .9f);
                }
                drawCellMark(canvas, cell, cx, cy, cellSize, now, open, mine, hit, mineAmount);
            }
        }
        if (explosionAt > 0 && now - explosionAt < 560) {
            int hit = field.exploded;
            float cx = left + (hit % field.columns + .5f) * cellSize;
            float cy = top + (hit / field.columns + .5f) * cellSize;
            sparks(canvas, cx, cy, Math.max(12, Math.min(49, cellSize)), now - explosionAt);
        }
    }

    private void drawCellMark(Canvas canvas, int cell, float x, float y, float size, long now,
                              float open, boolean mine, boolean hit, float mineAmount) {
        long flaggedAt = flags.length == 0 ? 0 : flags[cell];
        long age = flaggedAt == 0 ? Long.MAX_VALUE : now - flaggedAt;
        boolean planted = field.cells[cell] == Minefield.FLAGGED;
        if (planted || age < 170) {
            float opacity = planted ? 1 : 1 - ease(progress(age, 170));
            float shift = 0, scale = planted ? 1 : .18f + .82f * opacity;
            if (planted && age < 235) {
                float drop = progress(age, 108);
                float rebound = progress(age - 108, 127);
                shift = (-.34f * (1 - drop * drop) - .105f * (float)Math.sin(rebound * Math.PI)) * size;
                scale = .82f + .18f * drop + .085f * (float)Math.sin(rebound * Math.PI);
            }
            int tint = field.state == Minefield.LOST && field.numbers[cell] != Minefield.MINE ?
                    mix(palette.accent, palette.danger, mineAmount) : palette.accent;
            if (size >= 12) flag(canvas, x, y + shift, size * .65f * scale, color(tint, opacity));
            else circle(canvas, x, y + shift, Math.max(.6f, size * .30f * scale), color(tint, opacity));
        } else if (mine) {
            float opacity = hit && explosionAt > 0 && now - explosionAt < 48 ? 1 : mineAmount;
            if (opacity > 0) mine(canvas, x, y, size * .50f, color(palette.shadow, opacity));
        } else if (size >= 9 && open > 0 && field.numbers[cell] > 0) {
            text(canvas, NUMBER_TEXT[field.numbers[cell]], x, y + size * .155f, size * .46f,
                    color(palette.numbers[field.numbers[cell]], open), true, true);
        }
    }

    private void drawResult(Canvas canvas, long now, boolean interactive) {
        boolean won = field.state == Minefield.WON;
        long age = now - sceneAt;
        int accent = won ? palette.accent : palette.danger;
        float phase = progress(age, 305);
        float enter = ease(phase);
        canvas.drawColor(color(palette.resultShade, .86f * enter));
        float y = Math.max(26, (height - 464) / 2) + 44 * (1 - enter);
        int layer = canvas.saveLayerAlpha(0, 0, WIDTH, height, (int)(enter * 255));
        round(canvas, 18, y, 382, y + 464, 28, palette.resultPanel);
        outline(canvas, 18, y, 382, y + 464, 28, color(accent, .34f), 1);
        halo(canvas, WIDTH / 2, y + 103, 137, color(accent, .25f));
        if (won) confetti(canvas, WIDTH / 2, y + 100, age);
        float medal = ease(progress(age - 40, 340));
        badge(canvas, WIDTH / 2, y + 100 + 12 * (1 - medal), 35 + 27 * medal, accent, !won);
        float title = ease(progress(age - 110, 230));
        text(canvas, won ? "排雷成功" : "踩到地雷", WIDTH / 2, y + 210 + 9 * (1 - title),
                35, color(palette.text, title), true, true);
        resultStat(canvas, 34, y + 240, "用时", timeText(elapsed(now)), accent, age - 240);
        resultStat(canvas, 146, y + 240, "已翻开", field.opened + "/" + (field.cells.length - field.mines), accent, age - 330);
        resultStat(canvas, 258, y + 240, LEVELS[field.preset], field.columns + "×" + field.rows, accent, age - 420);
        boolean actionsEnabled = interactive && phase == 1;
        button(canvas, palette, 35, y + 337, 365, y + 388, "再来一局", true, actionsEnabled,
                this::retryBoard);
        button(canvas, palette, 35, y + 400, 365, y + 443, "查看棋盘", false, actionsEnabled, this::showBoard);
        canvas.restoreToCount(layer);
    }

    private void resultStat(Canvas canvas, float x, float y, String label, String value, int accent, long age) {
        float amount = ease(progress(age, 190));
        y += (1 - amount) * 11;
        round(canvas, x, y, x + 108, y + 72, 12, color(palette.resultStat, amount));
        text(canvas, label, x + 54, y + 25, 13, color(palette.muted, amount), false, true);
        text(canvas, value, x + 54, y + 53, value.length() > 9 ? 15 : 20, color(accent, amount), true, true);
    }

    private void badge(Canvas canvas, float x, float y, float size, int accent, boolean loss) {
        circle(canvas, x, y, size, color(accent, .14f));
        ring(canvas, x, y, size - 5, color(accent, .56f), 1.15f);
        circle(canvas, x, y, size - 13, color(accent, .18f));
        ring(canvas, x, y, size - 13, color(accent, .32f), .85f);
        if (loss) mine(canvas, x, y, size * .78f, accent);
        else flag(canvas, x, y, size * 1.05f, accent);
    }

    private void confetti(Canvas canvas, float x, float y, long age) {
        float t = progress(age - 130, 875);
        if (t <= 0 || t >= 1) return;
        int[] colors = palette.confetti;
        for (int i = 0; i < 38; i++) {
            double angle = i * 2 * Math.PI / 38;
            float reach = (75 + i * 31 % 125) * ease(t);
            float px = x + (float)Math.cos(angle) * reach, py = y + (float)Math.sin(angle) * reach + t * t * 61;
            if (px < 24 || px > 376 || py < y - 80 || py > y + 85) continue;
            canvas.save();
            canvas.rotate(i * 29 + t * 250, px, py);
            round(canvas, px - 2, py - 3, px + 2, py + 3, 1, color(colors[i % colors.length], 1 - t));
            canvas.restore();
        }
    }

    private void sparks(Canvas canvas, float x, float y, float size, long age) {
        float t = progress(age - 40, 520);
        if (t <= 0) return;
        float radius = size * (.25f + 1.72f * ease(t));
        halo(canvas, x, y, size * (.62f + .56f * t), color(palette.accent, .72f * Math.max(0, 1 - t * 3)));
        ring(canvas, x, y, radius, color(palette.danger, .85f * (1 - t) * (1 - t)), 1.8f);
        for (int i = 0; i < 17; i++) {
            double angle = i * 2 * Math.PI / 17;
            float dx = (float)Math.cos(angle), dy = (float)Math.sin(angle);
            float travel = radius * (.59f + (i * 5 % 17) * .033f);
            float px = x + dx * travel, py = y + dy * travel + size * t * t * .34f;
            int tint = color(i % 3 == 0 ? palette.danger : palette.accent, 1 - t);
            line(canvas, px - dx * size * .2f * (1 - t), py - dy * size * .2f * (1 - t), px, py, tint, 2);
            circle(canvas, px, py, Math.max(1, size * .042f), tint);
        }
    }

    private void flag(Canvas canvas, float x, float y, float size, int shade) {
        line(canvas, x - .22f * size, y - .34f * size, x - .22f * size, y + .33f * size, shade, .07f * size);
        line(canvas, x - .38f * size, y + .33f * size, x + .12f * size, y + .33f * size, shade, .07f * size);
        path.reset();
        path.moveTo(x - .20f * size, y - .34f * size);
        path.lineTo(x + .37f * size, y - .15f * size);
        path.lineTo(x - .20f * size, y + .035f * size);
        path.close();
        paint.setColor(shade);
        canvas.drawPath(path, paint);
    }

    private void mine(Canvas canvas, float x, float y, float size, int shade) {
        circle(canvas, x, y, size * .32f, shade);
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            line(canvas, x, y, x + (float)Math.cos(angle) * size * .49f,
                    y + (float)Math.sin(angle) * size * .49f, shade, size * .09f);
        }
        circle(canvas, x - .10f * size, y - .10f * size, size * .06f,
                color(palette.highlight, Color.alpha(shade) / 255f));
    }

    private void halo(Canvas canvas, float x, float y, float radius, int tint) {
        paint.setShader(new RadialGradient(x, y, radius, tint, color(tint, 0), Shader.TileMode.CLAMP));
        paint.setColor(Color.WHITE);
        canvas.drawCircle(x, y, radius, paint);
        paint.setShader(null);
    }

    private void round(Canvas canvas, float l, float t, float r, float b, float radius, int shade) {
        paint.setColor(shade);
        canvas.drawRoundRect(l, t, r, b, radius, radius, paint);
    }

    private void outline(Canvas canvas, float l, float t, float r, float b, float radius, int shade, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        round(canvas, l, t, r, b, radius, shade);
        paint.setStyle(Paint.Style.FILL);
    }

    private void circle(Canvas canvas, float x, float y, float radius, int shade) {
        paint.setColor(shade);
        canvas.drawCircle(x, y, radius, paint);
    }

    private void ring(Canvas canvas, float x, float y, float radius, int shade, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        circle(canvas, x, y, radius, shade);
        paint.setStyle(Paint.Style.FILL);
    }

    private void line(Canvas canvas, float x, float y, float ex, float ey, int shade, float width) {
        paint.setColor(shade);
        paint.setStrokeWidth(width);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(x, y, ex, ey, paint);
    }

    private void text(Canvas canvas, String label, float x, float baseline, float size, int shade,
                      boolean bold, boolean center) {
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextAlign(center ? Paint.Align.CENTER : Paint.Align.LEFT);
        paint.setTextSize(size);
        paint.setColor(shade);
        canvas.drawText(label, x, baseline, paint);
    }

    private static int color(int shade, float alpha) {
        return (shade & 0x00ffffff) | (Math.round(255 * clamp(alpha, 0, 1)) << 24);
    }

    private static float clamp(float value, float low, float high) { return Math.max(low, Math.min(high, value)); }
    private static float progress(float time, float duration) { return clamp(time / duration, 0, 1); }
    private static float ease(float phase) { float remain = 1 - phase; return 1 - remain * remain * remain; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float x = toBoardX(event.getX()), y = event.getY() / density;
        if (action == MotionEvent.ACTION_DOWN) {
            if (mixingInput) return true;
            downX = x;
            downY = y;
            int index = scene == Scene.HOME ? swatchAt(x, y) : -1;
            if (index >= 0) {
                long now = SystemClock.uptimeMillis();
                armedHit = null;
                boardGesture = false;
                swatchPressScale = swatchScale(index, now);
                pressedSwatch = index;
                swatchPressedAt = now;
                swatchCanceled = false;
                activeUntil = Math.max(activeUntil, now + SWATCH_PRESS_MILLIS);
                invalidate();
                return true;
            }
            armedHit = hitAt(x, y);
            boardGesture = scene == Scene.BOARD && armedHit == null && gameArea.contains(x, y);
            dragging = false;
            if (boardGesture) {
                fitAt = 0;
                dragLeft = left;
                dragTop = top;
                pressed = cellAt(x, y);
                if (pressed >= 0) {
                    pressedAt = SystemClock.uptimeMillis();
                    moveArmed = generation == null && !field.isOver();
                    if (moveArmed && field.canFlag(pressed)) {
                        long elapsed = pressedAt - event.getDownTime();
                        postDelayed(hold, Math.max(0, FLAG_HOLD_MILLIS - elapsed));
                    }
                    activeUntil = Math.max(activeUntil, pressedAt + 80);
                }
                pinch.onTouchEvent(event);
            }
            invalidate();
            return true;
        }
        if (pressedSwatch >= 0) {
            if (action == MotionEvent.ACTION_POINTER_DOWN) swatchCanceled = true;
            if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
                swatchCanceled |= outsideTapSlop(x, y);
                for (int i = 0; !swatchCanceled && i < event.getHistorySize(); i++) {
                    swatchCanceled = outsideTapSlop(toBoardX(event.getHistoricalX(i)),
                            event.getHistoricalY(i) / density);
                }
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                int index = pressedSwatch;
                boolean activate = action == MotionEvent.ACTION_UP && !swatchCanceled;
                releaseSwatch();
                if (activate) {
                    performClick();
                    choosePalette(index);
                }
            }
            return true;
        }
        if (boardGesture) pinch.onTouchEvent(event);
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            armedHit = null;
            stopPress();
            dragging = true;
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_UP && boardGesture) {
            int remaining = event.getActionIndex() == 0 ? 1 : 0;
            downX = toBoardX(event.getX(remaining));
            downY = event.getY(remaining) / density;
            dragLeft = left;
            dragTop = top;
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (pinch.isInProgress() || event.getPointerCount() != 1) return true;
            float dx = x - downX, dy = y - downY;
            if (outsideTapSlop(x, y)) {
                armedHit = null;
                dragging = true;
                stopPress();
            } else if (pressed >= 0 && cellAt(x, y) != pressed) stopPress();
            if (boardGesture && dragging) {
                left = dragLeft + dx;
                top = dragTop + dy;
                constrainPan();
            }
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            Hit widget = armedHit;
            int cell = pressed;
            boolean flag = flagTool;
            boolean move = moveArmed;
            armedHit = null;
            boolean stationary = !dragging && !outsideTapSlop(x, y);
            stopPress();
            boardGesture = false;
            if (stationary && widget != null && widget.bounds.contains(x, y)) {
                performClick();
                audio.play(GameAudio.Effect.BUTTON);
                widget.action.run();
            } else if (stationary && cell >= 0 && scene == Scene.BOARD && cellAt(x, y) == cell) {
                performClick();
                if (!move || !applyMove(cell, flag, null)) audio.play(GameAudio.Effect.CELL_TAP);
            } else if (stationary && scene == Scene.SPLASH) transition(Scene.HOME);
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            boardGesture = false;
            armedHit = null;
            stopPress();
            invalidate();
        }
        return true;
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() {
        return scene == Scene.HOME ? paletteAccessibility : super.getAccessibilityNodeProvider();
    }

    @Override public boolean dispatchHoverEvent(MotionEvent event) {
        AccessibilityManager manager = getContext().getSystemService(AccessibilityManager.class);
        if (scene == Scene.HOME && manager != null && manager.isTouchExplorationEnabled()) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_HOVER_ENTER || action == MotionEvent.ACTION_HOVER_MOVE) {
                int index = swatchAt(toBoardX(event.getX()), event.getY() / density);
                paletteAccessibility.hover(index);
                if (index >= 0) return true;
            } else if (action == MotionEvent.ACTION_HOVER_EXIT && paletteAccessibility.hovered >= 0) {
                paletteAccessibility.hover(-1);
                return true;
            }
        }
        return super.dispatchHoverEvent(event);
    }

    private float toBoardX(float screenX) { return (screenX - viewportLeft) / density; }

    private boolean outsideTapSlop(float x, float y) {
        float dx = x - downX, dy = y - downY;
        return dx * dx + dy * dy > 49;
    }

    private void releaseSwatch() {
        int index = pressedSwatch;
        long now = SystemClock.uptimeMillis();
        swatchReleaseScale[index] = swatchScale(index, now);
        swatchReleasedAt[index] = now;
        pressedSwatch = -1;
        activeUntil = Math.max(activeUntil, now + SWATCH_RELEASE_MILLIS);
        invalidate();
    }

    private void choosePalette(int index) {
        GamePalette choice = PALETTES[index];
        if (choice == palette) return;
        audio.setPalette(choice);
        if (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()) {
            if (paletteWaves.isEmpty()) paletteBase = palette;
            paletteWaves.add(new PaletteWave(choice, swatchX(index), swatchY(), SystemClock.uptimeMillis()));
        } else paletteWaves.clear();
        palette = choice;
        overview = null;
        preferences.edit().putString(PALETTE_KEY, choice.name()).apply();
        paletteAccessibility.sendEvent(index, AccessibilityEvent.TYPE_VIEW_SELECTED);
        sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
        invalidate();
    }

    private Hit hitAt(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--)
            if (hits.get(i).bounds.contains(x, y)) return hits.get(i);
        return null;
    }

    private int cellAt(float x, float y) {
        if (field == null || !gameArea.contains(x, y)) return -1;
        float size = unit * zoom;
        int col = (int)Math.floor((x - left) / size);
        int row = (int)Math.floor((y - top) / size);
        return col >= 0 && col < field.columns && row >= 0 && row < field.rows ? row * field.columns + col : -1;
    }

    private boolean canUseTool(int cell) {
        return flagTool ? field.canFlag(cell) : field.canReveal(cell);
    }

    private void longPress() {
        if (!moveArmed || dragging || scene != Scene.BOARD || generation != null || !field.canFlag(pressed)) return;
        int cell = pressed;
        stopPress();
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        applyMove(cell, true, null);
    }

    private void stopPress() {
        removeCallbacks(hold);
        if (pressed >= 0) {
            rebounding = pressed;
            releasedAt = SystemClock.uptimeMillis();
            activeUntil = Math.max(activeUntil, releasedAt + 120);
        }
        pressed = -1;
        moveArmed = false;
    }

    private void chooseTool(boolean flag) {
        flagTool = flag;
        invalidate();
    }

    private void fitImmediately() {
        if (field == null || gameArea.width() <= 0) return;
        unit = Math.min((gameArea.width() - 14) / field.columns, (gameArea.height() - 14) / field.rows);
        zoom = largeBoard() ? Math.max(1, DETAIL_CELL_SIZE / unit) : 1;
        left = gameArea.centerX() - unit * zoom * field.columns / 2;
        top = gameArea.centerY() - unit * zoom * field.rows / 2;
        fitAt = 0;
    }

    private boolean largeBoard() { return field.columns > 100 || field.rows > 100; }

    private float fitLeft() { return gameArea.centerX() - unit * field.columns / 2; }
    private float fitTop() { return gameArea.centerY() - unit * field.rows / 2; }

    private void startFit() {
        fitAt = SystemClock.uptimeMillis();
        fitFromZoom = zoom;
        fitFromX = left;
        fitFromY = top;
        invalidate();
    }

    private void advanceFit(long now) {
        float t = ease(progress(now - fitAt, 230));
        zoom = fitFromZoom + (1 - fitFromZoom) * t;
        left = fitFromX + (fitLeft() - fitFromX) * t;
        top = fitFromY + (fitTop() - fitFromY) * t;
        if (t >= 1) fitAt = 0;
    }

    private void constrainPan() {
        left = clamp(left, gameArea.left + 18 - unit * zoom * field.columns, gameArea.right - 18);
        top = clamp(top, gameArea.top + 18 - unit * zoom * field.rows, gameArea.bottom - 18);
    }

    private void selectLevel(int level) {
        if (level == 3) editDifficulty();
        else {
            selection = level;
            invalidate();
        }
    }

    private void chooseMode(boolean value) {
        noGuess = value;
        invalidate();
    }

    private int[] configuration() {
        return selection == 3 ? new int[] { customWidth, customHeight, customMines } : PRESETS[selection];
    }

    static String estimatedDifficulty(int cells, int mines) {
        int scaledMines = mines * 100;
        if (scaledMines < cells * 14) return LEVELS[0];
        if (scaledMines < cells * 18) return LEVELS[1];
        return LEVELS[2];
    }

    private void editDifficulty() {
        int rate = customMineRate != 0 ? customMineRate
                : Minefield.rateForMines(customWidth, customHeight, customMines);
        dismissGameDialog();
        gameDialog = CustomBoardDialog.show(activity, audio, palette, customWidth, customHeight, rate, noGuess,
                (columns, rows, percent) -> {
                    customWidth = columns;
                    customHeight = rows;
                    customMineRate = percent;
                    customMines = Minefield.minesForRate(columns, rows, percent);
                    selection = 3;
                    invalidate();
                });
    }

    private void newFromMenu() {
        if (field != null && !field.isOver() && (field.state == Minefield.PLAYING || field.flags > 0)) {
            dismissGameDialog();
            gameDialog = new GameDialog(activity, audio, palette, "开始新游戏");
            gameDialog.addContent(GameDialog.text(activity, "开始新游戏会替换上局进度。", 15, palette.text, false), 12);
            gameDialog.show("开始", this::startSelectedBoard);
        } else startSelectedBoard();
    }

    private void startSelectedBoard() {
        int[] config = configuration();
        startBoard(config[0], config[1], config[2], selection, noGuess, selection == 3 ? customMineRate : 0);
    }

    private void retryBoard() {
        startBoard(field.columns, field.rows, field.mines, field.preset, field.noGuess, field.mineRate);
    }

    private void dismissGameDialog() {
        if (gameDialog == null) return;
        gameDialog.dismiss();
        gameDialog = null;
    }

    private void startBoard(int columns, int rows, int mines, int preset, boolean verified, int mineRate) {
        cancelGeneration();
        stopPress();
        field = new Minefield(columns, rows, mines, preset, verified, mineRate);
        prepareBoard();
        accumulated = started = 0;
        flagTool = false;
        entranceAt = largeBoard() ? 0 : SystemClock.uptimeMillis();
        activeUntil = entranceAt == 0 ? 0 : entranceAt + 535;
        boolean retry = scene == Scene.RESULT;
        transition(Scene.BOARD);
        if (retry) {
            boardFadeIn = true;
            mixingInput = true;
        }
        save();
    }

    private void prepareBoard() {
        int animatedCells = largeBoard() ? 0 : field.cells.length;
        reveals = new long[animatedCells];
        flags = new long[animatedCells];
        rebounding = -1;
        resultAt = explosionAt = entranceAt = 0;
        generationNote = null;
        overview = null;
        overviewRow = null;
        entryRings = new byte[animatedCells];
        if (animatedCells != 0) {
            float centerX = (field.columns - 1) / 2f, centerY = (field.rows - 1) / 2f;
            entryDelay = Math.min(52, 365f / Math.max(1, (float)Math.hypot(centerX, centerY)));
            for (int y = 0; y < field.rows; y++)
                for (int x = 0; x < field.columns; x++)
                    entryRings[y * field.columns + x] = (byte)Math.hypot(x - centerX, y - centerY);
        }
        fitImmediately();
    }

    private void showBoard() {
        if (field == null) return;
        if (started == 0 && running && field.state == Minefield.PLAYING) started = SystemClock.uptimeMillis();
        transition(Scene.BOARD);
    }

    private void showHome() {
        cancelGeneration();
        pauseClock();
        resultAt = 0;
        transition(Scene.HOME);
        save();
    }

    private void transition(Scene next) {
        if (scene == next) return;
        if (next != Scene.RESULT) audio.stopReveal();
        boolean togglesResult = (scene == Scene.BOARD && next == Scene.RESULT) ||
                (scene == Scene.RESULT && next == Scene.BOARD);
        if (scene == Scene.HOME) {
            paletteWaves.clear();
            if (pressedSwatch >= 0) releaseSwatch();
            paletteAccessibility.clear();
        }
        stopPress();
        armedHit = null;
        hits.clear();
        boardGesture = false;
        previous = togglesResult ? null : scene;
        boardFadeIn = false;
        scene = next;
        sceneAt = SystemClock.uptimeMillis();
        mixingInput = !togglesResult;
        setContentDescription(appName + (next == Scene.HOME ? "，选择模式、难度和配色" :
                next == Scene.RESULT ? "结算" : "棋盘"));
        invalidate();
    }

    private boolean applyMove(int cell, boolean flag, byte[] verifiedLayout) {
        if (scene != Scene.BOARD || field.isOver() || generation != null) return false;
        if (!flag && field.noGuess && field.state == Minefield.READY && verifiedLayout == null) {
            if (field.canReveal(cell)) generate(cell);
            return false;
        }
        changed.clear();
        boolean ready = field.state == Minefield.READY;
        if (!(flag ? field.flag(cell, changed) : field.reveal(cell, random, verifiedLayout, changed))) return false;
        long now = SystemClock.uptimeMillis();
        if (ready && field.state == Minefield.PLAYING) started = now;
        if (flag) {
            audio.play(GameAudio.Effect.FLAG);
            if (flags.length != 0) {
                for (int changedCell : changed) flags[changedCell] = now;
                activeUntil = Math.max(activeUntil, now + 240);
            }
        } else {
            long end = reveals.length == 0 ? now : animateReveal(cell, now);
            if (field.state == Minefield.LOST) {
                audio.stopReveal();
                audio.play(GameAudio.Effect.MINE);
                explosionAt = now;
                end = Math.max(end, now + 560);
            } else {
                audio.playReveal(changed.size(), Math.max(0, end - now - REVEAL_ANIMATION_MILLIS));
            }
            activeUntil = Math.max(activeUntil, end);
            if (field.isOver()) {
                pauseClock();
                resultAt = Math.max(end, now + 145);
                activeUntil = Math.max(activeUntil, resultAt);
            }
        }
        updateOverview();
        changed.clear();
        save();
        invalidate();
        return true;
    }

    private long animateReveal(int cell, long now) {
        float maxDistance = 0;
        boolean wave = changed.size() >= 8;
        if (wave)
            for (int index : changed) maxDistance = Math.max(maxDistance, distance(cell, index));
        float rate = wave ? Math.min(32, 335 / Math.max(1, maxDistance)) : 0;
        long end = now;
        for (int index : changed) {
            reveals[index] = now + (long)(rate == 0 ? 0 : distance(cell, index) * rate);
            flags[index] = 0;
            end = Math.max(end, reveals[index] + REVEAL_ANIMATION_MILLIS);
        }
        return end;
    }

    private float distance(int from, int to) {
        return (float)Math.hypot(from % field.columns - to % field.columns, from / field.columns - to / field.columns);
    }

    private void generate(int cell) {
        Minefield request = field.copyOpening(false);
        long version = ++generationVersion;
        long seed = random.nextLong();
        generationNote = null;
        generation = worker.submit(() -> {
            byte[] result = NoGuess.generate(request, cell, seed);
            post(() -> {
                if (version != generationVersion) return;
                generation = null;
                if (result == null) generationNote = "未生成无猜棋盘，点格重试";
                else applyMove(cell, false, result);
                invalidate();
            });
        });
        invalidate();
    }

    private void cancelGeneration() {
        generationVersion++;
        if (generation != null) generation.cancel(true);
        generation = null;
        generationNote = null;
    }

    boolean back() {
        if (scene == Scene.HOME) {
            dismissGameDialog();
            gameDialog = new GameDialog(activity, audio, palette, "退出游戏");
            gameDialog.addContent(GameDialog.text(activity, "确定退出游戏吗？", 15, palette.text, false), 12);
            gameDialog.show("退出", activity::finish);
        } else if (scene == Scene.SPLASH) transition(Scene.HOME);
        else if (scene == Scene.RESULT) showBoard();
        else showHome();
        return true;
    }

    void resume() {
        running = true;
        if (scene == Scene.BOARD && field != null && field.state == Minefield.PLAYING && started == 0)
            started = SystemClock.uptimeMillis();
        invalidate();
    }

    void pause() {
        running = false;
        removeCallbacks(clockTick);
        paletteWaves.clear();
        if (pressedSwatch >= 0) releaseSwatch();
        stopPress();
        cancelGeneration();
        pauseClock();
        save();
    }

    void shutdown() {
        dismissGameDialog();
        cancelGeneration();
        worker.shutdownNow();
    }

    private long elapsed(long now) { return accumulated + (started == 0 ? 0 : now - started); }

    private void pauseClock() {
        if (started == 0) return;
        accumulated = elapsed(SystemClock.uptimeMillis());
        started = 0;
    }

    private static String timeText(long milliseconds) {
        long seconds = milliseconds / 1000;
        long minutes = seconds / 60;
        seconds %= 60;
        return (minutes < 10 ? "0" : "") + minutes + ":" + (seconds < 10 ? "0" : "") + seconds;
    }

    private void save() {
        if (field == null) return;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(64 + field.cells.length * 2);
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                output.writeInt(SAVE_VERSION);
                output.writeLong(elapsed(SystemClock.uptimeMillis()));
                field.write(output);
            }
            preferences.edit()
                    .putString("board", Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP))
                    .apply();
        } catch (IOException error) {
            android.util.Log.w("MineSweeper", "Failed to save board", error);
        }
    }

    private void restore() {
        String stored = preferences.getString("board", null);
        if (stored == null) return;
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(Base64.decode(stored, Base64.DEFAULT)))) {
            if (input.readInt() != SAVE_VERSION) return;
            long savedTime = input.readLong();
            field = Minefield.read(input);
            accumulated = Math.max(0, savedTime);
            prepareBoard();
        } catch (IOException | IllegalArgumentException error) {
            android.util.Log.w("MineSweeper", "Failed to load board", error);
        }
    }

    private final class PaletteAccessibility extends AccessibilityNodeProvider {
        private int focused = -1, hovered = -1;

        @Override public AccessibilityNodeInfo createAccessibilityNodeInfo(int index) {
            if (scene != Scene.HOME) return null;
            if (index == HOST_VIEW_ID) {
                AccessibilityNodeInfo host = AccessibilityNodeInfo.obtain(GameView.this);
                onInitializeAccessibilityNodeInfo(host);
                host.setClickable(false);
                host.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
                for (int i = 0; i < PALETTES.length; i++) host.addChild(GameView.this, i);
                return host;
            }
            if (index < 0 || index >= PALETTES.length) return null;
            AccessibilityNodeInfo node = AccessibilityNodeInfo.obtain(GameView.this, index);
            node.setParent(GameView.this);
            node.setPackageName(getContext().getPackageName());
            node.setClassName(Button.class.getName());
            node.setText(PALETTES[index].label);
            node.setSelected(PALETTES[index] == palette);
            node.setEnabled(isEnabled());
            node.setFocusable(true);
            node.setClickable(true);
            node.setAccessibilityFocused(index == focused);
            node.setVisibleToUser(isShown() && getWindowVisibility() == VISIBLE);
            node.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
            node.addAction(index == focused ? AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS
                    : AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS);
            float x = swatchX(index), y = swatchY();
            float half = SWATCH_WIDTH / 2;
            Rect bounds = new Rect((int)(viewportLeft + (x - half) * density), (int)((y - SWATCH_TOP) * density),
                    (int)Math.ceil(viewportLeft + (x + half) * density), (int)Math.ceil((y + SWATCH_BOTTOM) * density));
            node.setBoundsInParent(bounds);
            int[] location = new int[2];
            getLocationOnScreen(location);
            bounds.offset(location[0], location[1]);
            node.setBoundsInScreen(bounds);
            return node;
        }

        @Override public AccessibilityNodeInfo findFocus(int focus) {
            return focus == AccessibilityNodeInfo.FOCUS_ACCESSIBILITY && focused >= 0
                    ? createAccessibilityNodeInfo(focused) : null;
        }

        @Override public boolean performAction(int index, int action, Bundle arguments) {
            if (scene != Scene.HOME || index < 0 || index >= PALETTES.length) return false;
            if (action == AccessibilityNodeInfo.ACTION_CLICK && !mixingInput && isEnabled()) {
                choosePalette(index);
                sendEvent(index, AccessibilityEvent.TYPE_VIEW_CLICKED);
                return true;
            }
            if (action == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS && focused != index) {
                clearFocus();
                focused = index;
                sendEvent(index, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED);
                invalidate();
                return true;
            }
            if (action == AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS && focused == index) {
                clearFocus();
                invalidate();
                return true;
            }
            return false;
        }

        void hover(int index) {
            if (hovered == index) return;
            int old = hovered;
            hovered = index;
            sendEvent(index, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER);
            sendEvent(old, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT);
        }

        void clear() {
            hover(-1);
            clearFocus();
        }

        private void clearFocus() {
            int old = focused;
            focused = -1;
            sendEvent(old, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
        }

        void sendEvent(int index, int type) {
            if (index < 0 || getParent() == null) return;
            AccessibilityManager manager = getContext().getSystemService(AccessibilityManager.class);
            if (manager == null || !manager.isEnabled()) return;
            AccessibilityEvent event = AccessibilityEvent.obtain(type);
            event.setSource(GameView.this, index);
            event.setPackageName(getContext().getPackageName());
            event.setClassName(Button.class.getName());
            event.setEnabled(isEnabled());
            event.getText().add(PALETTES[index].label);
            getParent().requestSendAccessibilityEvent(GameView.this, event);
        }
    }

    private static final class PaletteWave {
        final GamePalette theme;
        final float x, y;
        final long startedAt;

        PaletteWave(GamePalette theme, float x, float y, long startedAt) {
            this.theme = theme;
            this.x = x;
            this.y = y;
            this.startedAt = startedAt;
        }
    }

    private static final class Hit {
        final RectF bounds;
        final String label;
        final Runnable action;
        Hit(RectF bounds, String label, Runnable action) { this.bounds = bounds; this.label = label; this.action = action; }
    }
}
