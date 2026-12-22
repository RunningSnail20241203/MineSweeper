package com.local.minesweeper;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LightingColorFilter;
import android.graphics.LinearGradient;
import android.graphics.NinePatch;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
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
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.local.minesweeper.GamePalette.mix;

final class GameView extends View {
    private enum Scene { SPLASH, HOME, BOARD, RESULT }

    private static final float WIDTH = 400;
    private static final int SETTINGS_ID = 0;
    private static final int HELP_ID = 1;
    private static final String SETTINGS_LABEL = "设置";
    private static final String HELP_LABEL = "?";
    private static final String HELP_DESCRIPTION = "玩法说明";
    private static final String PALETTE_KEY = "palette";
    private static final String UNDO_STOCK_KEY = "undoStock";
    private static final String UNDO_DAY_KEY = "undoDay";
    private static final String TUTORIAL_ASKED_KEY = "tutorialAsked";
    private static final int TUTORIAL_COLUMNS = 9, TUTORIAL_ROWS = 9;
    private static final int TUTORIAL_START = 40, TUTORIAL_TWO = 13, TUTORIAL_ONE_B = 66,
            TUTORIAL_ONE_C = 60, TUTORIAL_ONE_D = 68, TUTORIAL_MINE_A = 65, TUTORIAL_MINE_B = 69,
            TUTORIAL_SAFE_A = 74, TUTORIAL_SAFE_B = 78, TUTORIAL_TWO_A = 4, TUTORIAL_TWO_B = 5;
    // 左侧多放一颗雷，使边缘留出一格未翻安全格，避免教程最后一步直接通关。
    private static final int[] TUTORIAL_MINES = { TUTORIAL_TWO_A, TUTORIAL_TWO_B, TUTORIAL_MINE_A,
            TUTORIAL_MINE_B, 28 };
    private static final int GUIDE_NEXT = 0, GUIDE_FLIP = 1, GUIDE_FLAG = 2, GUIDE_TAP = 3,
            GUIDE_HOLD = 4, GUIDE_DOUBLE = 5, GUIDE_FINISH = 6;
    private static final int[] TUTORIAL_KIND = {
            GUIDE_NEXT, GUIDE_FLIP, GUIDE_TAP, GUIDE_HOLD, GUIDE_TAP, GUIDE_HOLD,
            GUIDE_FLAG, GUIDE_TAP, GUIDE_TAP, GUIDE_TAP, GUIDE_DOUBLE, GUIDE_FINISH
    };
    private static final int[] TUTORIAL_TARGET = {
            -1, -1, TUTORIAL_START, TUTORIAL_MINE_A, TUTORIAL_ONE_B, TUTORIAL_TWO,
            -1, TUTORIAL_MINE_B, TUTORIAL_MINE_B, TUTORIAL_ONE_C, TUTORIAL_ONE_D, -1
    };
    private static final String[] TUTORIAL_PROMPTS = {
            "扫雷的目标是翻开场上所有不是雷的格子，全部翻开就算通关。",
            "扫雷有翻格模式和插旗模式两种操作方式。默认使用翻格模式，点一下高亮的「翻格」。",
            "翻格模式下，点按格子就能翻开它。空白格会一次展开一片区域，点一下高亮的格子试试。",
            "数字表示它周围 8 格中的雷数。数字 1 周围只剩这一个未翻开的格子，所以它一定是雷。长按高亮的格子给它插旗。",
            "点击数字格时，如果周围插旗的数量等于数字，就会翻开剩余的格子。点一下高亮的数字 1。",
            "长按数字格时，如果周围未翻开的格子数量等于数字，就会给这些格子都插上旗。长按高亮的数字 2。",
            "还可以切换到插旗模式游玩。点一下高亮的「插旗」。",
            "数字 1 周围只有一个未翻开的格子，这格必然是雷。插旗模式下，点一下高亮的格子插旗。",
            "插旗模式下，再点一下已经插旗的格子，可以取消插旗。点击高亮的格子。",
            "插旗模式下，单击数字格：如果周围未翻开的格子数量等于数字，就会给这些格子插旗。点一下高亮的数字 1。",
            "插旗模式下，双击数字格：如果周围插旗的数量等于数字，就会翻开剩下所有的格子。双击高亮的数字 1。",
            "现在你已经学会了所有操作，去享受游戏的乐趣吧！"
    };
    private static final int TOUCH_NONE = 0, TOUCH_EXIT = 1, TOUCH_NEXT = 2, TOUCH_CELL = 3, TOUCH_BUTTON = 4;
    private static final String[] NUMBER_TEXT = { "", "1", "2", "3", "4", "5", "6", "7", "8" };
    static final String[] LEVELS = { "初级", "中级", "高级", "自定义" };
    private static final int[][] PRESETS = { {9, 11, 10}, {14, 17, 40}, {20, 24, 99} };
    private static final int SAVE_VERSION = 1;
    private static final long FLAG_HOLD_MILLIS = 320;
    private static final int REVEAL_ANIMATION_MILLIS = 110;
    private static final int PLAYBACK_TAP_MILLIS = 420;
    // Gaps longer than this mean the recorded camera was idle, so playback holds instead of drifting.
    private static final long CAMERA_EASE_MAX_MILLIS = 300;
    private static final float PLAYBACK_TRACK_LEFT = 24, PLAYBACK_TRACK_RIGHT = 376;
    private static final float PLAYBACK_TRACK_BOTTOM_OFFSET = 114, PLAYBACK_TRACK_TAP = 15;
    private static final float PLAYBACK_TRACK_RESERVE = 18;
    private static final float[] FLAG_GLOW_WIDTHS = { 28, 16, 8, 2.5f };
    private static final float[] FLAG_GLOW_ALPHAS = { .05f, .10f, .20f, .55f };
    private static final int FLAG_GLOW_PERIOD_MILLIS = 2400;
    private static final int FLAG_GLOW_FRAME_MILLIS = 33;
    private static final int DETAIL_CELL_SIZE = 20;
    private static final int OVERVIEW_CELL_SIZE = 4;
    private static final int GRASS_ATLAS_COLUMNS = 4;
    private static final int CANDY_BUTTON_TEXTURE_SCALE = 2;
    private static final int CANDY_BUTTON_REBOUND_MILLIS = 180;
    private static final long FAST_FORWARD_TICK_MILLIS = 22;
    private static final int FAST_FORWARD_STEPS = 60;
    private static final LightingColorFilter CANDY_BUTTON_PRESSED = new LightingColorFilter(0xffe9e9e9, 0);

    private final Activity activity;
    private final GameAudio audio;
    private GameDialog gameDialog;
    private HistoryDialog historyDialog;
    private HelpDialog helpDialog;
    private final String appName;
    private final String versionName;
    private final SharedPreferences preferences;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint texturePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF candyBounds = new RectF();
    private final Rect candyButtonBounds = new Rect();
    private final WoodlandBackdrop woodlandBackdrop;
    private final CandyBackdrop candyBackdrop;
    private final Path path = new Path();
    private final RectF gameArea = new RectF();
    private final RectF overviewBounds = new RectF();
    private final RectF settingsBounds = new RectF();
    private final RectF helpBounds = new RectF();
    private final PorterDuffXfermode tutorialClear = new PorterDuffXfermode(PorterDuff.Mode.CLEAR);
    private final RectF tutorialFocus = new RectF(), tutorialFocusFrom = new RectF(),
            tutorialFocusGoal = new RectF(), tutorialHole = new RectF(), tutorialPanel = new RectF(),
            tutorialExitBounds = new RectF(), tutorialNextBounds = new RectF(),
            tutorialFeedbackBounds = new RectF();
    private int tutorialStep = -1, tutorialDown = TOUCH_NONE;
    private long tutorialStepAt, tutorialFocusAt, tutorialFeedbackAt;
    private boolean tutorialFocusActive, tutorialTip, tutorialTipAbove;
    private float tutorialRadius = 12, tutorialPointerX;
    private String[] tutorialLines = new String[0];
    private final RectF playbackTrack = new RectF();
    private final ArrayList<Hit> hits = new ArrayList<>();
    private final ArrayList<Integer> changed = new ArrayList<>();
    private final RecordStore store;
    private Random random = new Random();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ScaleGestureDetector pinch;
    private final Runnable hold = this::longPress;
    private final Runnable clockTick = this::invalidate;
    private final Runnable playbackStep = this::stepPlayback;

    private Scene scene = Scene.SPLASH, previous;
    private long sceneAt = SystemClock.uptimeMillis();
    private int selection, customWidth = 12, customHeight = 16, customMineRate = 17;
    private int customMines = Minefield.minesForRate(customWidth, customHeight, customMineRate);
    private boolean noGuess, flagTool, running, mixingInput, boardFadeIn;
    private Minefield field;
    private GameRecord currentRecord;
    private int undoStock, undoReward, undoOpened;
    private int[] undoCells;
    private boolean undoReady, dailyUndoDue, bestSaved;
    private long challengeSourceElapsed = -1;
    private boolean replaying, fastForwarding, restoring;
    private ArrayList<GameRecord.Move> playbackMoves;
    private ArrayList<GameRecord.Camera> playbackCameras;
    private int playbackIndex, playbackCameraIndex;
    private long playbackBase, playbackPausedAt, playbackSuspendAt, playbackTapAt, playbackLocateAt;
    private boolean playbackPaused, playbackCameraMoving, playbackCameraMarked, playbackTapFlag;
    private int playbackTapCell = -1;
    private GameRecord playbackRecord;
    private byte[] playbackLayout;
    private GameRecord continueTarget;
    private Minefield continueField;
    private Random continueRandom;
    private int continueIndex;
    private int playbackLayoutMove = -1, pendingSeek = -1, seekIndex = -1;
    private boolean seeking, locating;
    // Playback timestamps use a clock that starts when the board appears, not the first move.
    private long recordAccumulated, recordStarted, playbackReturnRecordTime;
    private boolean cameraSegmentOpen;
    private GameRecord.Camera cameraSegmentStart;
    private Minefield playbackReturnField;
    private Random playbackReturnRandom;
    private GameRecord playbackReturnCurrent;
    private long playbackReturnElapsed;
    private int playbackReturnSelection;
    private boolean playbackReturnNoGuess, playbackReturnFlagTool;
    private long accumulated, started, entranceAt, resultAt, explosionAt, activeUntil, generationVersion, toolAt;
    // 插旗模式下第二次落在同一数字格才翻开，条件与批量标雷互斥，因此首击无需延迟。
    private int doubleTapCell = -1;
    private long doubleTapAt;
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
    private GamePalette palette;
    private LinearGradient backdrop;
    private BitmapShader grassShader;
    private int grassSampleSize;
    private Bitmap candyTile, candyFlag, candyMine;
    private NinePatch candyPrimary, candySecondary;
    private final HomeAccessibility homeAccessibility = new HomeAccessibility();
    private Hit armedHit;
    private Hit candyRebound;
    private long candyReleasedAt;
    private int pressed = -1, rebounding = -1;
    private long pressedAt, releasedAt;
    private boolean dragging, boardGesture, moveArmed;
    private float downX, downY, dragLeft, dragTop;

    GameView(Activity activity, GameAudio audio, WoodlandBackdrop woodlandBackdrop, CandyBackdrop candyBackdrop) {
        super(activity);
        this.activity = activity;
        this.audio = audio;
        this.woodlandBackdrop = woodlandBackdrop;
        this.candyBackdrop = candyBackdrop;
        appName = activity.getString(activity.getApplicationInfo().labelRes);
        versionName = loadVersionName();
        preferences = activity.getSharedPreferences("minesweeper", Activity.MODE_PRIVATE);
        palette = GamePalette.fromId(preferences.getString(PALETTE_KEY, null));
        audio.setPalette(palette);
        undoStock = preferences.getInt(UNDO_STOCK_KEY, 0);
        refreshDailyUndo();
        store = new RecordStore(preferences);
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
            restoreCurrentRecord();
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
        updateGameArea();
        settingsBounds.set(303, 16, 378, 64);
        helpBounds.set(235, 16, 295, 64);
        updateBackdrop();
        fitImmediately();
    }

    private void updateGameArea() {
        gameArea.set(20, 149, WIDTH - 20, Math.max(210, height -
                (replaying ? PLAYBACK_TRACK_BOTTOM_OFFSET + PLAYBACK_TRACK_RESERVE : PLAYBACK_TRACK_BOTTOM_OFFSET)));
    }

    private void updateBackdrop() {
        boolean candy = palette == GamePalette.CANDY;
        candyBackdrop.showCandy(candy);
        if (candy) {
            if (candyTile == null) {
                candyTile = BitmapFactory.decodeResource(getResources(), R.drawable.candy_tile);
                candyFlag = BitmapFactory.decodeResource(getResources(), R.drawable.candy_flag);
                candyMine = BitmapFactory.decodeResource(getResources(), R.drawable.candy_mine);
                candyPrimary = candyButton(R.drawable.candy_button_gold);
                candySecondary = candyButton(R.drawable.candy_button_blue);
            }
        } else {
            backdrop = new LinearGradient(0, 0, WIDTH, height, palette.backdropStart, palette.background,
                    Shader.TileMode.CLAMP);
        }
        boolean woodland = palette == GamePalette.PINE;
        woodlandBackdrop.showWoodland(woodland);
        int barColor = candy ? palette.background : GamePalette.CLASSIC.background;
        activity.getWindow().setStatusBarColor(barColor);
        activity.getWindow().setNavigationBarColor(barColor);
        View decorView = activity.getWindow().getDecorView();
        int lightBars = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        int barAppearance = decorView.getSystemUiVisibility() & ~lightBars;
        decorView.setSystemUiVisibility(candy ? barAppearance | lightBars : barAppearance);
        if (woodland && grassShader == null) {
            Bitmap grass = BitmapFactory.decodeResource(getResources(), R.drawable.woodland_grass);
            if (grass != null) {
                grassSampleSize = grass.getWidth() / 2;
                grassShader = new BitmapShader(grassWithFlowers(grass), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            }
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        if (candyRebound != null && now - candyReleasedAt >= CANDY_BUTTON_REBOUND_MILLIS) candyRebound = null;
        removeCallbacks(clockTick);
        if (scene == Scene.SPLASH && now - sceneAt >= 940) transition(Scene.HOME);
        if (scene == Scene.BOARD && resultAt > 0 && now >= resultAt) {
            resultAt = 0;
            transition(Scene.RESULT);
        }
        if (fitAt > 0) advanceFit(now);
        if (replaying) advancePlaybackCamera(now);
        hits.clear();
        canvas.save();
        canvas.translate(viewportLeft, 0);
        canvas.scale(density, density);
        float phase = progress(now - sceneAt, 285);
        mixingInput = (previous != null || boardFadeIn) && phase < 1;
        drawBackdrop(canvas);
        if (mixingInput) {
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
            drawScene(canvas, scene, now, true);
        }
        if (scene == Scene.BOARD && tutorialStep >= 0) drawTutorialOverlay(canvas, now);
        canvas.restore();
        if (!running) return;
        if (scene == Scene.SPLASH || mixingInput || now < activeUntil || fitAt > 0 ||
                (scene == Scene.BOARD && tutorialStep >= 0) ||
                (replaying && (playbackCameraMoving ||
                        (playbackTapAt > 0 && now - playbackTapAt < PLAYBACK_TAP_MILLIS))) ||
                (scene == Scene.RESULT && now - sceneAt < 1040))
            postInvalidateOnAnimation();
        else if (nextPlaybackCameraDelay(now) >= 0) {
            postInvalidateDelayed(nextPlaybackCameraDelay(now));
            if (scene == Scene.BOARD && started != 0)
                postDelayed(clockTick, 1000 - elapsed(now) % 1000);
        } else if (scene == Scene.BOARD && flagTool && field != null && !field.isOver())
            postInvalidateDelayed(FLAG_GLOW_FRAME_MILLIS);
        else if (scene == Scene.BOARD && started != 0)
            postDelayed(clockTick, 1000 - elapsed(now) % 1000);
    }

    private void drawBackdrop(Canvas canvas) {
        if (palette == GamePalette.CANDY || (palette == GamePalette.PINE && woodlandBackdrop.hasArtwork())) return;
        canvas.drawColor(palette.background);
        paint.setColor(Color.WHITE);
        paint.setShader(backdrop);
        canvas.drawRect(0, 0, WIDTH, height, paint);
        paint.setShader(null);
    }

    private void drawScene(Canvas canvas, Scene page, long now, boolean interactive) {
        switch (page) {
            case SPLASH: drawSplash(canvas, now); break;
            case HOME: drawHome(canvas, interactive); break;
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

    private void drawHome(Canvas canvas, boolean interactive) {
        boolean woodland = palette == GamePalette.PINE;
        float top = clamp((height - 500) * .32f, 24, 72);
        float card = top + (woodland ? 105 : 117);
        if (woodland) {
            text(canvas, appName, 28, 50, 36, palette.text, true, false);
        } else {
            if (palette == GamePalette.CLASSIC) {
                halo(canvas, 305, top + 68, 154, color(palette.decor, .13f));
                drawClassicPattern(canvas, 217, top + 8);
            }
            text(canvas, appName, 28, top + 72, 44, palette.text, true, false);
        }
        button(canvas, palette, helpBounds.left, helpBounds.top, helpBounds.right, helpBounds.bottom,
                HELP_LABEL, false, interactive, 18, this::showHelp);
        if (homeAccessibility.focused == HELP_ID)
            outline(canvas, helpBounds.left, helpBounds.top, helpBounds.right, helpBounds.bottom,
                    14, palette.text, 2);
        if (tutorialTip) drawHelpTip(canvas);
        button(canvas, palette, settingsBounds.left, settingsBounds.top, settingsBounds.right, settingsBounds.bottom,
                SETTINGS_LABEL, false, interactive, this::showSettings);
        if (homeAccessibility.focused == SETTINGS_ID)
            outline(canvas, settingsBounds.left, settingsBounds.top, settingsBounds.right, settingsBounds.bottom,
                    14, palette.text, 2);

        float cardBottom = card + (woodland ? 165 : 226);
        round(canvas, 22, card, 378, cardBottom, 24, woodland ? color(palette.surface, .92f) : palette.surface);
        outline(canvas, 22, card, 378, cardBottom, 24, palette.border, 1);
        float modeY = card + (woodland ? 40 : 42);
        float levelY = card + (woodland ? 116 : 121);
        float optionHeight = woodland ? 42 : 44;
        text(canvas, "模式", 41, card + (woodland ? 29 : 30), 15, palette.muted, true, false);
        button(canvas, palette, 40, modeY, 194, modeY + optionHeight, "经典", !noGuess, interactive, () -> chooseMode(false));
        button(canvas, palette, 206, modeY, 360, modeY + optionHeight, "无猜", noGuess, interactive, () -> chooseMode(true));
        text(canvas, "难度", 41, card + (woodland ? 106 : 108), 15, palette.muted, true, false);
        for (int i = 0; i < LEVELS.length; i++) {
            final int index = i;
            float x = 40 + i * 81;
            button(canvas, palette, x, levelY, x + 76, levelY + optionHeight, LEVELS[i], selection == i, interactive,
                    () -> selectLevel(index));
        }
        int[] config = configuration();
        text(canvas, config[0] + " × " + config[1] + "   ·   " + config[2] + " 雷",
                WIDTH / 2, card + 192, 17, palette.text, false, true);
        String bestLine = bestLineText();
        text(canvas, bestLine, WIDTH / 2, card + (woodland ? 216 : 214), 14,
                bestLine.equals("无记录") ? palette.muted : palette.accent, true, true);
        float nextButton = card + 232;
        button(canvas, palette, 22, nextButton, 378, nextButton + 52,
                "开始新游戏", true, interactive, this::newFromMenu);
        nextButton += 62;
        if (field != null) {
            button(canvas, palette, 22, nextButton, 378, nextButton + 48,
                    field.isOver() ? "查看上局" : "继续上局",
                    false, interactive, this::showBoard);
            nextButton += 58;
        }
        button(canvas, palette, 22, nextButton, 378, nextButton + 48,
                "历史记录", false, interactive, this::showHistory);
        if (!versionName.isEmpty()) {
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setTextSize(12);
            paint.setColor(palette.muted);
            canvas.drawText("v" + versionName, 378, height - 12, paint);
            paint.setTextAlign(Paint.Align.LEFT);
        }
    }

    private String loadVersionName() {
        try {
            String name = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
            return name == null ? "" : name;
        } catch (PackageManager.NameNotFoundException error) {
            return "";
        }
    }

    private void drawClassicPattern(Canvas canvas, float x, float y) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 4; col++) {
                float l = x + col * 38, t = y + row * 38;
                int tint = (row + col) % 3 == 1 ? palette.decor : palette.border;
                round(canvas, l, t, l + 33, t + 33, 8, color(tint, .22f));
            }
        }
        flag(canvas, x + 93, y + 53, 41, palette.accent);
    }

    private void drawBoardScene(Canvas canvas, long now, boolean interactive) {
        if (field == null) return;
        text(canvas, appName, 24, 52, 34, palette.text, true, false);
        String subtitle = tutorialStep >= 0 ? "新手教程"
                : (replaying ? (fastForwarding ? "快进 · " : "回放 · ") : "")
                + (field.noGuess ? "无猜" : "经典") + " · " + LEVELS[field.preset];
        text(canvas, subtitle, 25, 74, 14, palette.muted, false, false);
        button(canvas, palette, 303, 24, 378, 64, "菜单", false,
                interactive && !fastForwarding && !restoring, this::showHome);
        if (palette == GamePalette.PINE) {
            round(canvas, 20, 91, 380, 136, 15, palette.panel);
            line(canvas, WIDTH / 2, 101, WIDTH / 2, 126, palette.border, 1);
        } else {
            round(canvas, 20, 91, 193, 136, 13, palette.panel);
            round(canvas, 207, 91, 380, 136, 13, palette.panel);
        }
        metric(canvas, 20, 91, 193, "用时", timeText(elapsed(now)));
        metric(canvas, 207, 91, 380, "剩余雷数", Integer.toString(field.mines - field.flags));
        drawGrid(canvas, now);
        if (replaying) {
            if (fastForwarding) {
                round(canvas, 105, height - 92, 295, height - 48, 18, palette.notice);
                text(canvas, "快进中…", WIDTH / 2, height - 63, 16, palette.text, true, true);
                int total = playbackMoves == null ? 0 : playbackMoves.size();
                text(canvas, "第 " + Math.min(playbackIndex, total) + "/" + total + " 步",
                        WIDTH / 2, height - 22, 13, palette.muted, false, true);
            } else {
                button(canvas, palette, 20, height - 95, 128, height - 43,
                        playbackPaused ? "继续播放" : "暂停", false, interactive, 14, this::togglePlaybackPause);
                button(canvas, palette, 136, height - 95, 244, height - 43, "我也行", true, interactive,
                        15, this::playSameSeed);
                button(canvas, palette, 252, height - 95, 380, height - 43, "停止播放", false, interactive,
                        14, this::finishPlayback);
                drawPlaybackProgress(canvas);
                int total = playbackMoves == null ? 0 : playbackMoves.size();
                int shown = locating && pendingSeek >= 0 ? pendingSeek
                        : seeking && seekIndex >= 0 ? seekIndex : playbackIndex;
                String status = shown >= total ? "回放结束"
                        : (locating ? "正在定位 · " : seeking ? "跳转到 · "
                        : playbackPaused ? "已暂停 · " : "回放中 · ") + shown + "/" + total;
                text(canvas, status + " · " + timeText(playbackMoveTime(shown)) + "/" + timeText(playbackTotalTime()),
                        WIDTH / 2, height - 20, 13, palette.muted, false, true);
            }
        } else if (restoring) {
            round(canvas, 105, height - 88, 295, height - 44, 18, palette.notice);
            text(canvas, "正在恢复…", WIDTH / 2, height - 59, 16, palette.text, true, true);
        } else if (field.isOver()) {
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
            text(canvas, flagTool ? "插旗模式 · 点数字批量标雷 · 双击翻开" : "翻格模式 · 长按插旗 · 双指缩放",
                    WIDTH / 2, height - 20, 13, flagTool ? palette.accent : palette.muted, flagTool, true);
        }
        if (generation != null || generationNote != null) {
            float by = gameArea.bottom - 47;
            round(canvas, 49, by, 351, by + 34, 14, palette.notice);
            text(canvas, generation == null ? generationNote
                            : locating ? "正在定位…" : "正在生成无猜棋盘…",
                    WIDTH / 2, by + 23, 14, palette.text, false, true);
        }
    }

    private void drawPlaybackProgress(Canvas canvas) {
        int total = playbackMoves == null ? 0 : playbackMoves.size();
        if (total == 0) {
            playbackTrack.setEmpty();
            return;
        }
        int shown = Math.max(0, Math.min(total, locating && pendingSeek >= 0 ? pendingSeek
                : seeking && seekIndex >= 0 ? seekIndex : playbackIndex));
        float centerY = height - PLAYBACK_TRACK_BOTTOM_OFFSET;
        playbackTrack.set(PLAYBACK_TRACK_LEFT, centerY - PLAYBACK_TRACK_TAP,
                PLAYBACK_TRACK_RIGHT, centerY + PLAYBACK_TRACK_TAP);
        round(canvas, PLAYBACK_TRACK_LEFT, centerY - 3, PLAYBACK_TRACK_RIGHT, centerY + 3, 3,
                color(palette.border, .85f));
        float knob = PLAYBACK_TRACK_LEFT + (PLAYBACK_TRACK_RIGHT - PLAYBACK_TRACK_LEFT) * shown / total;
        if (shown > 0)
            round(canvas, PLAYBACK_TRACK_LEFT, centerY - 3, Math.max(PLAYBACK_TRACK_LEFT + 3, knob), centerY + 3, 3,
                    palette.accent);
        circle(canvas, knob, centerY, seeking ? 9 : 7.5f, palette.accent);
        circle(canvas, knob, centerY, (seeking ? 9 : 7.5f) * .38f, color(palette.onAccent, .85f));
    }

    private long playbackMoveTime(int index) {
        if (playbackMoves == null || index <= 0) return 0;
        return playbackMoves.get(Math.min(index, playbackMoves.size()) - 1).time;
    }

    private long playbackTotalTime() {
        long time = playbackMoveTime(playbackMoves == null ? 0 : playbackMoves.size());
        if (playbackCameras != null && !playbackCameras.isEmpty())
            time = Math.max(time, playbackCameras.get(playbackCameras.size() - 1).time);
        return time;
    }

    private void metric(Canvas canvas, float l, float t, float r, String label, String value) {
        text(canvas, label, l + 12, t + 28, 13, palette.muted, false, false);
        text(canvas, value, r - 46, t + 30, value.length() > 5 ? 16 : 22, palette.text, true, true);
    }

    private void button(Canvas canvas, GamePalette theme, float l, float t, float r, float b, String label, boolean primary,
                        boolean interactive, Runnable action) {
        button(canvas, theme, l, t, r, b, label, primary, interactive, 16, action);
    }

    private void button(Canvas canvas, GamePalette theme, float l, float t, float r, float b, String label, boolean primary,
                        boolean interactive, float labelSize, Runnable action) {
        boolean down = armedHit != null && armedHit.label.equals(label);
        float displacement = down ? 2 : 0;
        NinePatch art = theme == GamePalette.CANDY ? (primary ? candyPrimary : candySecondary) : null;
        float labelShift = 0;
        if (art != null) {
            float squash = down && candyButtonMotionEnabled() ? 1 : 0;
            if (!down && candyRebound != null && candyRebound.label.equals(label)
                    && candyRebound.bounds.left == l && candyRebound.bounds.top == t) {
                float phase = progress(SystemClock.uptimeMillis() - candyReleasedAt, CANDY_BUTTON_REBOUND_MILLIS);
                float remaining = 1 - phase;
                squash = remaining * remaining * (float) Math.cos(7.8f * phase);
            }
            float spread = (r - l) * .012f * squash;
            float inset = (b - t) * .038f * squash;
            labelShift = 1.4f * squash;
            int scale = CANDY_BUTTON_TEXTURE_SCALE;
            candyButtonBounds.set(Math.round((l - spread) * scale), Math.round((t + inset + labelShift) * scale),
                    Math.round((r + spread) * scale), Math.round((b - inset + labelShift) * scale));
            texturePaint.setAlpha(255);
            if (down) texturePaint.setColorFilter(CANDY_BUTTON_PRESSED);
            canvas.save();
            canvas.scale(1f / scale, 1f / scale);
            art.draw(canvas, candyButtonBounds, texturePaint);
            canvas.restore();
            if (down) texturePaint.setColorFilter(null);
        } else {
            int fill = primary ? theme.primaryFill : theme.panel;
            if (down) fill = mix(fill, theme.shadow, .13f);
            round(canvas, l, t + displacement, r, b - displacement, 14, fill);
            if (!primary) outline(canvas, l, t + displacement, r, b - displacement, 14, theme.border, 1);
        }
        text(canvas, label, (l + r) / 2, (t + b) / 2 + 6 + labelShift, labelSize,
                primary ? theme.primaryText : theme.text, true, true);
        if (interactive) hits.add(new Hit(new RectF(l, t, r, b), label, action));
    }

    private NinePatch candyButton(int resource) {
        Bitmap bitmap = BitmapFactory.decodeResource(getResources(), resource);
        byte[] chunk = bitmap == null ? null : bitmap.getNinePatchChunk();
        if (chunk == null) return null;
        bitmap.setDensity(Bitmap.DENSITY_NONE);
        return new NinePatch(bitmap, chunk);
    }

    private static boolean candyButtonMotionEnabled() {
        return Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
    }

    private void drawGrid(Canvas canvas, long now) {
        round(canvas, gameArea.left, gameArea.top, gameArea.right, gameArea.bottom, 16, palette.grid);
        canvas.save();
        path.reset();
        path.addRoundRect(gameArea, 16, 16, Path.Direction.CW);
        canvas.clipPath(path);
        float cellSize = unit * zoom;
        if (largeBoard() && (cellSize < OVERVIEW_CELL_SIZE || zoom <= 1)) drawOverview(canvas, now, cellSize);
        else drawTiles(canvas, now, cellSize);
        canvas.restore();
        boolean flagMode = flagTool && field != null && !field.isOver() && scene == Scene.BOARD;
        if (flagMode) drawFlagGlow(canvas, now);
        outline(canvas, gameArea.left, gameArea.top, gameArea.right, gameArea.bottom, 16,
                flagMode ? color(palette.accent, .55f + .35f * flagGlowAmount(now)) : palette.gridBorder,
                flagMode ? 1.5f : 1);
        if (replaying && playbackTapCell >= 0 && playbackTapAt > 0) {
            float x = left + (playbackTapCell % field.columns + .5f) * cellSize;
            float y = top + (playbackTapCell / field.columns + .5f) * cellSize;
            drawPlaybackTap(canvas, x, y, Math.max(6, cellSize), now);
        }
    }

    private void drawFlagGlow(Canvas canvas, long now) {
        float amount = flagGlowAmount(now);
        canvas.save();
        path.reset();
        path.addRoundRect(gameArea, 16, 16, Path.Direction.CW);
        canvas.clipPath(path);
        for (int i = 0; i < FLAG_GLOW_WIDTHS.length; i++)
            outline(canvas, gameArea.left, gameArea.top, gameArea.right, gameArea.bottom, 16,
                    color(palette.accent, FLAG_GLOW_ALPHAS[i] * amount), FLAG_GLOW_WIDTHS[i]);
        canvas.restore();
    }

    private float flagGlowAmount(long now) {
        long age = now - toolAt;
        float fade = ease(progress(age, 180));
        float breath = .55f + .45f * (float)(0.5 + 0.5 * Math.sin(age * 2 * Math.PI / FLAG_GLOW_PERIOD_MILLIS));
        return fade * breath;
    }

    private void drawOverview(Canvas canvas, long now, float cellSize) {
        if (overview == null) {
            overview = Bitmap.createBitmap(field.columns, field.rows, Bitmap.Config.ARGB_8888);
            overviewRow = new int[field.columns];
            if (field.state == Minefield.READY && field.flags == 0) overview.eraseColor(palette.swatch);
            else refreshOverview();
        }
        overviewBounds.set(left, top, left + field.columns * cellSize, top + field.rows * cellSize);
        canvas.drawBitmap(overview, null, overviewBounds, null);
    }

    // 踩雷后错标的旗子按翻开处理，露出下面的数字或空白；标对的旗子保持覆盖，不露出雷。
    private boolean wrongFlag(int cell) {
        return field.state == Minefield.LOST && field.cells[cell] == Minefield.FLAGGED
                && field.numbers[cell] != Minefield.MINE;
    }

    private int overviewColor(int cell) {
        if (cell == field.exploded) return palette.danger;
        if (wrongFlag(cell)) return palette.revealed;
        if (field.cells[cell] == Minefield.FLAGGED) return palette.accent;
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
        boolean textured = palette == GamePalette.PINE && grassShader != null && cellSize >= 12;
        boolean gummy = palette == GamePalette.CANDY && candyTile != null && cellSize >= 9;
        if (textured) texturePaint.setShader(grassShader);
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
                float open = field.cells[cell] == Minefield.OPEN || wrongFlag(cell) ?
                        (revealedAt == 0 ? 1 : ease(progress(now - revealedAt, 91))) : 0;
                float flash = revealedAt == 0 || now < revealedAt ? 0 :
                        (1 - progress(now - revealedAt, REVEAL_ANIMATION_MILLIS)) * progress(now - revealedAt, 25);
                boolean hit = field.exploded == cell && field.state == Minefield.LOST;
                boolean mine = hit || (mineAmount > 0 && field.numbers[cell] == Minefield.MINE
                        && field.cells[cell] != Minefield.FLAGGED);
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
                if (textured && !hit) {
                    float covered = 1 - (mine ? mineAmount : open);
                    if (covered > 0) drawGrass(canvas, x, y, cx, cy, half, radius, covered * (1 - .5f * sink));
                }
                if (gummy && !hit) {
                    float covered = 1 - (mine ? mineAmount : open);
                    if (covered > 0) drawCandy(canvas, candyTile, cx, cy, 2 * half, covered * (1 - .38f * sink));
                }
                if (cellSize >= 12 && ((!gummy && open < .99f) || sink > 0)) {
                    int edge = sink > 0 ? color(palette.accent, .58f * sink) : color(palette.border, .9f * (1 - open));
                    outline(canvas, cx - half, cy - half, cx + half, cy + half, radius, edge, .9f);
                }
                drawCellMark(canvas, cell, cx, cy, cellSize, now, open, mine, hit, mineAmount);
            }
        }
        if (textured) texturePaint.setShader(null);
        if (explosionAt > 0 && now - explosionAt < 560) {
            int hit = field.exploded;
            float cx = left + (hit % field.columns + .5f) * cellSize;
            float cy = top + (hit / field.columns + .5f) * cellSize;
            sparks(canvas, cx, cy, Math.max(12, Math.min(49, cellSize)), now - explosionAt);
        }
    }

    private void drawGrass(Canvas canvas, int column, int row, float x, float y, float half, float radius,
                           float opacity) {
        float scale = 2 * half / grassSampleSize;
        int variant = (column * 37 ^ row * 23 ^ column * row * 13) & 15;
        int sampleX = (variant % GRASS_ATLAS_COLUMNS) * grassSampleSize;
        int sampleY = (variant / GRASS_ATLAS_COLUMNS) * grassSampleSize;
        texturePaint.setAlpha(Math.round(224 * opacity));
        canvas.save();
        canvas.translate(x - half - sampleX * scale, y - half - sampleY * scale);
        canvas.scale(scale, scale);
        float corner = radius / scale;
        canvas.drawRoundRect(sampleX, sampleY, sampleX + grassSampleSize, sampleY + grassSampleSize,
                corner, corner, texturePaint);
        canvas.restore();
    }

    private void drawCandy(Canvas canvas, Bitmap bitmap, float x, float y, float size, float opacity) {
        float half = size / 2;
        candyBounds.set(x - half, y - half, x + half, y + half);
        texturePaint.setAlpha(Math.round(255 * opacity));
        canvas.drawBitmap(bitmap, null, candyBounds, texturePaint);
    }

    private Bitmap grassWithFlowers(Bitmap grass) {
        int atlasSize = GRASS_ATLAS_COLUMNS * grassSampleSize;
        Bitmap atlas = Bitmap.createBitmap(atlasSize, atlasSize, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(atlas);
        Paint detail = new Paint(Paint.ANTI_ALIAS_FLAG);
        detail.setShader(new BitmapShader(grass, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        canvas.drawRect(0, 0, atlasSize, atlasSize, detail);
        detail.setShader(null);

        int[] samples = { 1, 4, 7, 10, 12, 15 };
        int[] colors = { 0xfff3a2ad, 0xfff9d773, 0xffc9b7f5, 0xfff8eed2, 0xff9dcced, 0xfff1ae89 };
        for (int i = 0; i < samples.length; i++) {
            float left = (samples[i] % GRASS_ATLAS_COLUMNS) * grassSampleSize;
            float top = (samples[i] / GRASS_ATLAS_COLUMNS) * grassSampleSize;
            float x = left + (i % 2 == 0 ? .26f : .73f) * grassSampleSize;
            float y = top + (.25f + .21f * (i % 3)) * grassSampleSize;
            float radius = grassSampleSize * (.046f + .006f * (i % 3));
            blossom(canvas, detail, x, y, radius, colors[i]);
            if (i % 3 == 0) blossom(canvas, detail, x + 3 * radius, y + 2.4f * radius, .65f * radius, colors[i]);
        }
        return atlas;
    }

    private static void blossom(Canvas canvas, Paint paint, float x, float y, float radius, int petals) {
        paint.setColor(0xff31592c);
        paint.setStrokeWidth(.32f * radius);
        canvas.drawLine(x, y, x + .4f * radius, y + 2.5f * radius, paint);
        paint.setColor(petals);
        canvas.drawCircle(x - .75f * radius, y, .63f * radius, paint);
        canvas.drawCircle(x + .75f * radius, y, .63f * radius, paint);
        canvas.drawCircle(x, y - .75f * radius, .63f * radius, paint);
        canvas.drawCircle(x, y + .75f * radius, .63f * radius, paint);
        paint.setColor(0xffffdf83);
        canvas.drawCircle(x, y, .47f * radius, paint);
    }

    private void drawCellMark(Canvas canvas, int cell, float x, float y, float size, long now,
                              float open, boolean mine, boolean hit, float mineAmount) {
        long flaggedAt = flags.length == 0 ? 0 : flags[cell];
        long age = flaggedAt == 0 ? Long.MAX_VALUE : now - flaggedAt;
        boolean planted = field.cells[cell] == Minefield.FLAGGED;
        if (wrongFlag(cell)) {
            int number = field.numbers[cell];
            if (size >= 9 && open > 0 && number > 0)
                text(canvas, NUMBER_TEXT[number], x - .06f * size, y + .18f * size, size * .42f,
                        color(palette.numbers[number], open), true, true);
            if (size >= 12 || (palette == GamePalette.CANDY && size >= 9)) {
                flag(canvas, x + .26f * size, y - .26f * size, .40f * size, palette.shadow);
                flag(canvas, x + .26f * size, y - .26f * size, .34f * size, palette.danger);
            } else {
                circle(canvas, x + .26f * size, y - .26f * size, Math.max(.8f, .14f * size), palette.shadow);
                circle(canvas, x + .26f * size, y - .26f * size, Math.max(.6f, .10f * size), palette.danger);
            }
        } else if (planted || age < 170) {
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
            if (size >= 12 || (palette == GamePalette.CANDY && size >= 9))
                flag(canvas, x, y + shift, size * .65f * scale, color(tint, opacity));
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
        boolean challengeActive = !replaying && challengeSourceElapsed >= 0;
        boolean challengeWon = won && !replaying && challengeSucceeded(now);
        boolean challengeTimeout = challengeActive && won && !challengeWon;
        boolean challengeLost = challengeActive && !won;
        boolean lost = !won && !replaying;
        long age = now - sceneAt;
        int accent = won ? palette.accent : palette.danger;
        float phase = progress(age, 305);
        float enter = ease(phase);
        canvas.drawColor(color(palette.resultShade, .86f * enter));
        boolean rewardVisible = won && !replaying && undoReward > 0;
        float panelHeight = lost || rewardVisible ? 512 : 464;
        float y = Math.max(26, (height - panelHeight) / 2) + 44 * (1 - enter);
        int layer = canvas.saveLayerAlpha(0, 0, WIDTH, height, (int)(enter * 255));
        round(canvas, 18, y, 382, y + panelHeight, 28, palette.resultPanel);
        outline(canvas, 18, y, 382, y + panelHeight, 28, color(accent, .34f), 1);
        halo(canvas, WIDTH / 2, y + 103, 137, color(accent, .25f));
        if (won) confetti(canvas, WIDTH / 2, y + 100, age);
        float medal = ease(progress(age - 40, 340));
        badge(canvas, WIDTH / 2, y + 100 + 12 * (1 - medal), 35 + 27 * medal, accent, !won);
        boolean hasSubtitle = challengeWon || challengeTimeout || challengeLost;
        float title = ease(progress(age - 110, 230));
        text(canvas, challengeWon ? "挑战成功" : won ? "排雷成功" : "踩到地雷", WIDTH / 2,
                y + (hasSubtitle ? 198 : 210) + 9 * (1 - title), 35, color(palette.text, title), true, true);
        if (hasSubtitle) {
            float sub = ease(progress(age - 170, 230));
            String subtitle;
            int subtitleColor;
            if (challengeWon) {
                long faster = Math.max(0, challengeSourceElapsed - elapsed(now));
                subtitle = "比原回放快 " + timeText(faster) + " · 快分享扫雷码吧";
                subtitleColor = palette.accent;
            } else if (challengeTimeout) {
                subtitle = "你也行，但是好像只有一点点";
                subtitleColor = palette.accent;
            } else {
                subtitle = "你好像不太行";
                subtitleColor = palette.danger;
            }
            text(canvas, subtitle, WIDTH / 2, y + 226 + 6 * (1 - sub), 13,
                    color(subtitleColor, sub), true, true);
        }
        resultStat(canvas, 34, y + 240, "用时", timeText(elapsed(now)), accent, age - 240);
        resultStat(canvas, 146, y + 240, "雷数", Integer.toString(field.mines), accent, age - 330);
        resultStat(canvas, 258, y + 240, LEVELS[field.preset], field.columns + "×" + field.rows, accent, age - 420);
        boolean actionsEnabled = interactive && phase == 1;
        Runnable primaryAction = replaying ? this::finishPlayback : this::retryBoard;
        String primaryLabel = replaying ? "结束回放" : "再来一局";
        GameRecord codeRecord = !replaying && currentRecord != null && currentRecord.matches(field)
                ? currentRecord : null;
        Runnable copyAction = codeRecord == null ? null : () -> HistoryDialog.copyCode(activity, codeRecord);
        button(canvas, palette, 35, y + 337, 365, y + 388, primaryLabel, true, actionsEnabled, primaryAction);
        if (copyAction == null) {
            button(canvas, palette, 35, y + 400, 365, y + 443, "查看棋盘", false, actionsEnabled,
                    this::showBoard);
        } else {
            button(canvas, palette, 35, y + 400, 191, y + 443,
                    challengeWon ? "分享扫雷码" : "复制扫雷码", false, actionsEnabled, 14, copyAction);
            button(canvas, palette, 199, y + 400, 365, y + 443, "查看棋盘", false, actionsEnabled, 14,
                    this::showBoard);
        }
        if (lost) {
            boolean undoEnabled = actionsEnabled && undoStock > 0 && undoCells != null;
            String undoLabel = undoCells == null ? "悔棋 · 本局不可用"
                    : undoStock <= 0 ? "悔棋 · 剩 0 次" : "悔棋 · 剩 " + undoStock + " 次";
            int undoLayer = canvas.saveLayerAlpha(0, 0, WIDTH, height, undoEnabled ? 255 : 130);
            button(canvas, palette, 35, y + 452, 365, y + 495, undoLabel, false, undoEnabled,
                    this::undoFromResult);
            canvas.restoreToCount(undoLayer);
        } else if (rewardVisible) {
            float amount = ease(progress(age - 520, 190));
            round(canvas, 105, y + 452, 295, y + 492, 18, color(palette.panel, amount));
            text(canvas, "通关奖励 · 悔棋 +" + undoReward, WIDTH / 2, y + 477, 14,
                    color(palette.accent, amount), true, true);
        }
        canvas.restoreToCount(layer);
    }

    private boolean challengeSucceeded(long now) {
        return field != null && field.state == Minefield.WON && challengeSourceElapsed >= 0
                && elapsed(now) < challengeSourceElapsed;
    }

    private void resultStat(Canvas canvas, float x, float y, String label, String value, int accent, long age) {
        float amount = ease(progress(age, 190));
        y += (1 - amount) * 11;
        round(canvas, x, y, x + 108, y + 72, 12, color(palette.resultStat, amount));
        text(canvas, label, x + 54, y + 25, 13, color(palette.muted, amount), false, true);
        text(canvas, value, x + 54, y + 53, value.length() > 7 ? 15 : 20, color(accent, amount), true, true);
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
        if (palette == GamePalette.CANDY && candyFlag != null
                && (shade & 0x00ffffff) == (palette.accent & 0x00ffffff)) {
            drawCandy(canvas, candyFlag, x, y, size, Color.alpha(shade) / 255f);
            return;
        }
        line(canvas, x - .22f * size, y - .34f * size, x - .22f * size, y + .33f * size, shade, .07f * size);
        line(canvas, x - .38f * size, y + .33f * size, x + .12f * size, y + .33f * size, shade, .07f * size);
        path.reset();
        path.moveTo(x - .20f * size, y - .34f * size);
        if (palette == GamePalette.PINE) {
            path.quadTo(x + .015f * size, y - .45f * size, x + .39f * size, y - .33f * size);
            path.quadTo(x + .22f * size, y + .10f * size, x - .20f * size, y + .03f * size);
        } else {
            path.lineTo(x + .37f * size, y - .15f * size);
            path.lineTo(x - .20f * size, y + .035f * size);
        }
        path.close();
        paint.setColor(shade);
        canvas.drawPath(path, paint);
        if (palette == GamePalette.PINE) {
            line(canvas, x - .16f * size, y - .10f * size, x + .24f * size, y - .27f * size,
                    color(palette.shadow, .62f * Color.alpha(shade) / 255f), Math.max(.5f, size * .035f));
        }
    }

    private void mine(Canvas canvas, float x, float y, float size, int shade) {
        if (palette == GamePalette.CANDY && candyMine != null) {
            drawCandy(canvas, candyMine, x, y, size, Color.alpha(shade) / 255f);
            return;
        }
        if (palette != GamePalette.PINE) {
            circle(canvas, x, y, size * .32f, shade);
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4;
                line(canvas, x, y, x + (float)Math.cos(angle) * size * .49f,
                        y + (float)Math.sin(angle) * size * .49f, shade, size * .09f);
            }
            circle(canvas, x - .10f * size, y - .10f * size, size * .06f,
                    color(palette.highlight, Color.alpha(shade) / 255f));
            return;
        }
        paint.setColor(shade);
        canvas.drawOval(x - .37f * size, y - .22f * size, x + .13f * size, y + .33f * size, paint);
        canvas.drawOval(x - .13f * size, y - .22f * size, x + .37f * size, y + .33f * size, paint);
        line(canvas, x, y - .18f * size, x + .15f * size, y - .39f * size, shade, size * .09f);
        int seam = color(palette.highlight, .60f * Color.alpha(shade) / 255f);
        line(canvas, x - .03f * size, y - .13f * size, x + .05f * size, y + .23f * size, seam, size * .07f);
        circle(canvas, x - .19f * size, y - .04f * size, size * .058f, seam);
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
        if (tutorialStep >= 0 && scene == Scene.BOARD) return tutorialTouch(event);
        if (fastForwarding || restoring) return true;
        int action = event.getActionMasked();
        float x = toBoardX(event.getX()), y = event.getY() / density;
        if (action == MotionEvent.ACTION_DOWN) {
            if (mixingInput) return true;
            downX = x;
            downY = y;
            if (canSeekPlayback() && playbackTrack.contains(x, y)) {
                seeking = true;
                seekIndex = playbackIndex;
                armedHit = null;
                dragging = false;
                boardGesture = false;
                updateSeek(x);
                invalidate();
                return true;
            }
            armedHit = hitAt(x, y);
            boardGesture = scene == Scene.BOARD && !replaying && armedHit == null && gameArea.contains(x, y);
            dragging = false;
            if (boardGesture) {
                beginCameraSegment();
                fitAt = 0;
                dragLeft = left;
                dragTop = top;
                pressed = replaying ? -1 : cellAt(x, y);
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
        if (boardGesture) pinch.onTouchEvent(event);
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            armedHit = null;
            stopPress();
            dragging = true;
            invalidate();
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
            if (seeking) {
                updateSeek(x);
                invalidate();
                return true;
            }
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
            if (seeking) {
                seeking = false;
                int target = seekIndex;
                seekIndex = -1;
                if (target >= 0) seekPlayback(target);
                invalidate();
                return true;
            }
            Hit widget = armedHit;
            int cell = pressed;
            boolean flag = flagTool;
            boolean move = moveArmed;
            armedHit = null;
            boolean stationary = !dragging && !outsideTapSlop(x, y);
            stopPress();
            if (boardGesture) endCameraSegment();
            boardGesture = false;
            if (stationary && widget != null && widget.bounds.contains(x, y)) {
                if (palette == GamePalette.CANDY && candyButtonMotionEnabled()) {
                    candyRebound = widget;
                    candyReleasedAt = SystemClock.uptimeMillis();
                    activeUntil = Math.max(activeUntil, candyReleasedAt + CANDY_BUTTON_REBOUND_MILLIS);
                }
                performClick();
                audio.play(GameAudio.Effect.BUTTON);
                widget.action.run();
            } else if (stationary && !replaying && cell >= 0 && scene == Scene.BOARD && cellAt(x, y) == cell) {
                performClick();
                long tapAt = SystemClock.uptimeMillis();
                boolean chord = move && flagTool && cell == doubleTapCell
                        && tapAt - doubleTapAt <= ViewConfiguration.getDoubleTapTimeout()
                        && field.cells[cell] == Minefield.OPEN
                        && field.canReveal(cell);
                doubleTapCell = flagTool && !chord ? cell : -1;
                doubleTapAt = tapAt;
                if (!move || !applyMove(cell, chord ? false : flag, null)) audio.play(GameAudio.Effect.CELL_TAP);
            } else if (stationary && scene == Scene.SPLASH) transition(Scene.HOME);
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            if (seeking) {
                seeking = false;
                seekIndex = -1;
                invalidate();
                return true;
            }
            if (boardGesture) endCameraSegment();
            boardGesture = false;
            armedHit = null;
            stopPress();
            invalidate();
        }
        return true;
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() {
        return scene == Scene.HOME ? homeAccessibility : super.getAccessibilityNodeProvider();
    }

    @Override public boolean dispatchHoverEvent(MotionEvent event) {
        AccessibilityManager manager = getContext().getSystemService(AccessibilityManager.class);
        if (scene == Scene.HOME && manager != null && manager.isTouchExplorationEnabled()) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_HOVER_ENTER || action == MotionEvent.ACTION_HOVER_MOVE) {
                float x = toBoardX(event.getX()), y = event.getY() / density;
                int index = settingsBounds.contains(x, y) ? SETTINGS_ID : -1;
                homeAccessibility.hover(index);
                if (index >= 0) return true;
            } else if (action == MotionEvent.ACTION_HOVER_EXIT && homeAccessibility.hovered >= 0) {
                homeAccessibility.hover(-1);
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

    private boolean canSeekPlayback() {
        return replaying && !fastForwarding && scene == Scene.BOARD && playbackMoves != null
                && !playbackMoves.isEmpty();
    }

    private void updateSeek(float x) {
        int total = playbackMoves == null ? 0 : playbackMoves.size();
        float fraction = clamp((x - PLAYBACK_TRACK_LEFT) / (PLAYBACK_TRACK_RIGHT - PLAYBACK_TRACK_LEFT), 0, 1);
        seekIndex = Math.round(fraction * total);
    }

    private boolean canUseTool(int cell) {
        return flagTool ? field.canFlag(cell) : field.canReveal(cell);
    }

    private void longPress() {
        if (!moveArmed || dragging || scene != Scene.BOARD || generation != null || !field.canFlag(pressed)) return;
        int cell = pressed;
        stopPress();
        doubleTapCell = -1;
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
        if (flagTool == flag) return;
        flagTool = flag;
        doubleTapCell = -1;
        toolAt = SystemClock.uptimeMillis();
        activeUntil = Math.max(activeUntil, toolAt + 180);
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
        beginCameraSegment();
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
        if (t >= 1) {
            fitAt = 0;
            if (!cameraSegmentOpen) beginCameraSegment();
            endCameraSegment();
        }
    }

    private void constrainPan() {
        left = clamp(left, gameArea.left + 18 - unit * zoom * field.columns, gameArea.right - 18);
        top = clamp(top, gameArea.top + 18 - unit * zoom * field.rows, gameArea.bottom - 18);
    }

    // 相机按手势分段：按下时记段首，抬起时记段尾并追加一条与段尾相同的段界采样。
    // 回放据此在段内两个端点之间补间，段与段之间直接落位；旧码没有段界采样，仍走向时间阈值。
    private void beginCameraSegment() {
        if (cameraSegmentOpen) endCameraSegment();
        if (!canRecordCamera()) return;
        int before = currentRecord.cameras.size();
        currentRecord.addCamera(recordTime(SystemClock.uptimeMillis()), zoom, left, top);
        if (currentRecord.cameras.size() == before) return;
        cameraSegmentStart = currentRecord.lastCamera();
        cameraSegmentOpen = true;
    }

    private void endCameraSegment() {
        if (!cameraSegmentOpen) return;
        cameraSegmentOpen = false;
        GameRecord.Camera start = cameraSegmentStart;
        cameraSegmentStart = null;
        if (currentRecord == null || start == null) return;
        boolean startIsLast = currentRecord.lastCamera() == start;
        boolean moved = Math.abs(start.zoom - zoom) >= .001f || Math.abs(start.left - left) >= .5f
                || Math.abs(start.top - top) >= .5f;
        if (!canRecordCamera() || !moved) {
            if (startIsLast) currentRecord.removeLastCamera();
            return;
        }
        long time = recordTime(SystemClock.uptimeMillis());
        currentRecord.addCamera(time, zoom, left, top);
        currentRecord.addCamera(time, zoom, left, top);
    }

    private boolean canRecordCamera() {
        return !replaying && !restoring && field != null && !field.isOver() && scene == Scene.BOARD
                && currentRecord != null && currentRecord.matches(field);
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
        if (selection == 3) return new int[] { customWidth, customHeight, customMines };
        int[] preset = PRESETS[selection];
        if (gameArea.width() <= 14 || gameArea.height() <= 14) return preset;
        return fitPreset(preset[0] * preset[1], preset[2], gameArea.width() - 14, gameArea.height() - 14);
    }

    private static int[] fitPreset(int cells, int mines, float width, float height) {
        int bestColumns = 0, bestRows = 0, bestGap = Integer.MAX_VALUE;
        float bestUnit = 0;
        for (int columns = 2; columns * 2 <= cells; columns++) {
            int rows = Math.max(2, Math.round((float) cells / columns));
            int gap = Math.abs(columns * rows - cells);
            float unit = Math.min(width / columns, height / rows);
            if (unit > bestUnit || (unit == bestUnit && gap < bestGap)) {
                bestUnit = unit;
                bestGap = gap;
                bestColumns = columns;
                bestRows = rows;
            }
        }
        int actual = bestColumns * bestRows;
        return new int[] { bestColumns, bestRows,
                Math.max(1, Math.min(actual - 1, Math.round(mines * (float) actual / cells))) };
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
                (columns, rows, rateNow) -> store.bestCustomTime(columns, rows, rateNow, noGuess),
                (columns, rows, percent) -> {
                    customWidth = columns;
                    customHeight = rows;
                    customMineRate = percent;
                    customMines = Minefield.minesForRate(columns, rows, percent);
                    selection = 3;
                    invalidate();
                });
    }

    private void showSettings() {
        dismissGameDialog();
        gameDialog = new GameDialog(activity, audio, palette, SETTINGS_LABEL);
        gameDialog.showSettings(this::choosePalette);
    }

    private void showHelp() {
        dismissGameDialog();
        tutorialTip = false;
        HelpDialog dialog = HelpDialog.show(activity, audio, palette, this::startTutorial);
        helpDialog = dialog;
        dialog.setOnDismissListener(() -> {
            if (helpDialog == dialog) helpDialog = null;
        });
        invalidate();
    }

    private void showHistory() {
        dismissGameDialog();
        HistoryDialog dialog = HistoryDialog.show(activity, audio, palette, worker,
                tab -> store.loadTab(tab, currentRecord), this::openRecord, this::importRecord);
        historyDialog = dialog;
        dialog.setOnDismissListener(() -> {
            if (historyDialog == dialog) historyDialog = null;
        });
    }

    private String bestLineText() {
        long best = selection < 3 ? store.bestTime(selection, noGuess)
                : store.bestCustomTime(customWidth, customHeight, customMineRate, noGuess);
        return best >= 0 ? "最快 " + timeText(best) : "无记录";
    }

    private void importRecord(GameRecord record) {
        if (record == null) return;
        if (record.state == Minefield.READY || record.state == Minefield.PLAYING) {
            long base = Math.max(System.currentTimeMillis(),
                    currentRecord != null ? currentRecord.id + 1 : 0);
            startContinueAnimated(record.copyWithId(store.nextId(base)));
        } else startPlayback(record);
    }

    private void openRecord(GameRecord record) {
        if (record == null) return;
        dismissGameDialog();
        if (record.state == Minefield.READY || record.state == Minefield.PLAYING) {
            if (currentRecord != null && field != null && record.id == currentRecord.id
                    && currentRecord.matches(field) && !field.isOver()) {
                showBoard();
                return;
            }
            startContinueSync(record);
        } else startPlayback(record);
    }

    private void choosePalette(GamePalette choice) {
        if (choice == palette) return;
        palette = choice;
        audio.setPalette(choice);
        updateBackdrop();
        overview = null;
        preferences.edit().putString(PALETTE_KEY, choice.name()).apply();
        invalidate();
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
        if (replaying) {
            cancelGeneration();
            resetPlaybackState();
            playbackReturnField = null;
            playbackReturnRandom = null;
        }
        boolean challenge = !replaying && challengeSourceElapsed >= 0 && currentRecord != null
                && currentRecord.matches(field);
        if (!challenge) {
            startBoard(field.columns, field.rows, field.mines, field.preset, field.noGuess, field.mineRate);
            return;
        }
        long challengeElapsed = challengeSourceElapsed;
        long seed = currentRecord.seed;
        GameRecord.Move firstReveal = null;
        for (GameRecord.Move move : currentRecord.moves) {
            if (!move.flag) {
                firstReveal = move;
                break;
            }
        }
        int columns = field.columns, rows = field.rows, mines = field.mines;
        int preset = field.preset, mineRate = field.mineRate;
        boolean noGuessMode = field.noGuess;
        startBoard(columns, rows, mines, preset, noGuessMode, mineRate, seed);
        challengeSourceElapsed = challengeElapsed;
        save();
        if (firstReveal == null) return;
        if (field.noGuess && firstReveal.hasNoGuessSeed) generate(firstReveal.cell, firstReveal.noGuessSeed);
        else applyMove(firstReveal.cell, false, null);
    }

    private void startPlayback(GameRecord record) {
        if (record == null) return;
        if (replaying) finishPlayback();
        dismissGameDialog();
        playbackReturnField = field;
        playbackReturnRandom = random;
        playbackReturnSelection = selection;
        playbackReturnNoGuess = noGuess;
        playbackReturnFlagTool = flagTool;
        long now = SystemClock.uptimeMillis();
        playbackReturnRecordTime = recordTime(now);
        pauseRecordClock(now);
        playbackReturnElapsed = elapsed(now);
        pauseClock();
        cancelGeneration();
        stopPress();
        replaying = true;
        random = new Random(record.seed);
        field = new Minefield(record.columns, record.rows, record.mines, record.preset, record.noGuess,
                record.mineRate);
        prepareBoard();
        accumulated = started = 0;
        flagTool = false;
        entranceAt = largeBoard() ? 0 : SystemClock.uptimeMillis();
        activeUntil = entranceAt == 0 ? 0 : entranceAt + 535;
        playbackMoves = record.moves;
        playbackCameras = record.cameras;
        playbackCameraMarked = GameRecord.hasCameraMarker(record.cameras);
        playbackIndex = 0;
        playbackCameraIndex = 0;
        playbackCameraMoving = false;
        playbackPaused = false;
        playbackPausedAt = playbackSuspendAt = 0;
        playbackLocateAt = 0;
        playbackTapCell = -1;
        playbackTapAt = 0;
        playbackRecord = record;
        playbackLayout = null;
        playbackLayoutMove = -1;
        pendingSeek = -1;
        seekIndex = -1;
        seeking = locating = false;
        playbackTrack.set(PLAYBACK_TRACK_LEFT, height - PLAYBACK_TRACK_BOTTOM_OFFSET - PLAYBACK_TRACK_TAP,
                PLAYBACK_TRACK_RIGHT, height - PLAYBACK_TRACK_BOTTOM_OFFSET + PLAYBACK_TRACK_TAP);
        long playbackStart = SystemClock.uptimeMillis();
        transition(Scene.BOARD);
        invalidate();
        playbackBase = playbackStart;
        scheduleNextPlayback();
    }

    private void finishPlayback() {
        if (!replaying || fastForwarding) return;
        cancelGeneration();
        stopPress();
        resetPlaybackState();
        restorePlaybackReturn();
        transition(Scene.HOME);
        save();
    }

    private void restorePlaybackReturn() {
        selection = playbackReturnSelection;
        noGuess = playbackReturnNoGuess;
        flagTool = playbackReturnFlagTool;
        field = playbackReturnField;
        random = playbackReturnRandom;
        playbackReturnField = null;
        playbackReturnRandom = null;
        playbackReturnCurrent = null;
        if (field != null) {
            accumulated = playbackReturnElapsed;
            started = 0;
            recordAccumulated = playbackReturnRecordTime;
            recordStarted = 0;
            prepareBoard();
        } else {
            accumulated = started = 0;
            recordAccumulated = recordStarted = 0;
        }
    }

    private void resetPlaybackState() {
        removeCallbacks(playbackStep);
        replaying = false;
        fastForwarding = false;
        playbackMoves = null;
        playbackCameras = null;
        playbackCameraMarked = false;
        playbackIndex = 0;
        playbackCameraIndex = 0;
        playbackCameraMoving = false;
        playbackPaused = false;
        playbackBase = playbackPausedAt = playbackSuspendAt = 0;
        playbackLocateAt = 0;
        playbackTapCell = -1;
        playbackTapAt = 0;
        playbackRecord = null;
        playbackLayout = null;
        playbackLayoutMove = -1;
        pendingSeek = seekIndex = -1;
        seeking = locating = false;
        playbackTrack.setEmpty();
    }

    private void startContinueSync(GameRecord record) {
        if (record == null || fastForwarding || restoring) return;
        if (replaying) finishPlayback();
        cancelGeneration();
        stopPress();
        long now = SystemClock.uptimeMillis();
        savePlaybackReturn(now);
        continueTarget = record;
        continueField = new Minefield(record.columns, record.rows, record.mines, record.preset,
                record.noGuess, record.mineRate);
        continueRandom = new Random(record.seed);
        continueIndex = 0;
        restoring = true;
        field = continueField;
        random = continueRandom;
        accumulated = started = 0;
        flagTool = false;
        doubleTapCell = -1;
        entranceAt = largeBoard() ? 0 : now;
        activeUntil = entranceAt == 0 ? 0 : entranceAt + 535;
        prepareBoard();
        transition(Scene.BOARD);
        invalidate();
        advanceContinueSync();
    }

    private void savePlaybackReturn(long now) {
        playbackReturnField = field;
        playbackReturnRandom = random;
        playbackReturnSelection = selection;
        playbackReturnNoGuess = noGuess;
        playbackReturnFlagTool = flagTool;
        playbackReturnCurrent = currentRecord;
        playbackReturnRecordTime = recordTime(now);
        pauseRecordClock(now);
        playbackReturnElapsed = elapsed(now);
        pauseClock();
    }

    private void advanceContinueSync() {
        GameRecord record = continueTarget;
        if (record == null || continueField == null) return;
        while (continueIndex < record.moves.size()) {
            GameRecord.Move move = record.moves.get(continueIndex);
            if (move.cell < 0 || move.cell >= continueField.cells.length) {
                failContinueSync();
                return;
            }
            if (!move.flag && continueField.noGuess && continueField.state == Minefield.READY) {
                if (!move.hasNoGuessSeed) {
                    failContinueSync();
                    return;
                }
                final int cell = move.cell;
                final long seed = move.noGuessSeed;
                Minefield request = continueField.copyOpening(false);
                long version = ++generationVersion;
                generation = worker.submit(() -> {
                    byte[] result = NoGuess.generate(request, cell, seed);
                    post(() -> {
                        if (version != generationVersion || !restoring) return;
                        generation = null;
                        if (result == null) {
                            failContinueSync();
                            return;
                        }
                        changed.clear();
                        if (!continueField.reveal(cell, continueRandom, result, changed)) {
                            changed.clear();
                            failContinueSync();
                            return;
                        }
                        changed.clear();
                        if (continueField.isOver()) {
                            failContinueSync();
                            return;
                        }
                        continueIndex++;
                        advanceContinueSync();
                        invalidate();
                    });
                });
                return;
            }
            changed.clear();
            boolean applied = move.flag ? continueField.flag(move.cell, changed)
                    : continueField.reveal(move.cell, continueRandom, null, changed);
            changed.clear();
            if (!applied || continueField.isOver()) {
                failContinueSync();
                return;
            }
            continueIndex++;
        }
        finishContinueSync();
    }

    private void finishContinueSync() {
        GameRecord record = continueTarget;
        continueTarget = null;
        continueField = null;
        continueRandom = null;
        continueIndex = 0;
        restoring = false;
        GameRecord oldRecord = playbackReturnCurrent;
        Minefield oldField = playbackReturnField;
        long oldElapsed = playbackReturnElapsed;
        playbackReturnField = null;
        playbackReturnRandom = null;
        playbackReturnCurrent = null;
        if (oldRecord != null && oldField != null) {
            oldRecord.elapsed = oldElapsed;
            oldRecord.state = oldField.state;
            store.archive(oldRecord);
        }
        currentRecord = null;
        store.removeFromRecent(record.id);
        adoptCurrent(record, SystemClock.uptimeMillis());
    }

    private void failContinueSync() {
        cancelGeneration();
        stopPress();
        restoring = false;
        continueTarget = null;
        continueField = null;
        continueRandom = null;
        continueIndex = 0;
        restorePlaybackReturn();
        transition(field != null ? Scene.BOARD : Scene.HOME);
        Toast.makeText(activity, "无法继续该局", Toast.LENGTH_SHORT).show();
        save();
        invalidate();
    }

    private void startContinueAnimated(GameRecord record) {
        if (record == null) return;
        if (record.state != Minefield.READY && record.state != Minefield.PLAYING) {
            startPlayback(record);
            return;
        }
        if (fastForwarding || restoring) return;
        if (replaying) finishPlayback();
        cancelGeneration();
        stopPress();
        long now = SystemClock.uptimeMillis();
        savePlaybackReturn(now);
        replaying = true;
        fastForwarding = true;
        random = new Random(record.seed);
        field = new Minefield(record.columns, record.rows, record.mines, record.preset, record.noGuess,
                record.mineRate);
        prepareBoard();
        accumulated = started = 0;
        flagTool = false;
        doubleTapCell = -1;
        entranceAt = largeBoard() ? 0 : now;
        activeUntil = entranceAt == 0 ? 0 : entranceAt + 535;
        playbackMoves = record.moves;
        playbackCameras = null;
        playbackCameraMarked = false;
        playbackIndex = 0;
        playbackCameraIndex = 0;
        playbackCameraMoving = false;
        playbackPaused = false;
        playbackPausedAt = playbackSuspendAt = playbackBase = 0;
        playbackLocateAt = 0;
        playbackTapCell = -1;
        playbackTapAt = 0;
        playbackRecord = record;
        playbackLayout = null;
        playbackLayoutMove = -1;
        pendingSeek = -1;
        seekIndex = -1;
        seeking = locating = false;
        playbackTrack.setEmpty();
        transition(Scene.BOARD);
        invalidate();
        scheduleNextPlayback();
    }

    private void advanceFastForward() {
        if (!fastForwarding || playbackPaused || scene != Scene.BOARD || field == null
                || playbackMoves == null || locating || !running) return;
        int total = playbackMoves.size();
        if (playbackIndex >= total) {
            completeContinueAnimated();
            return;
        }
        int batch = Math.max(1, Math.min(total - playbackIndex,
                (int)Math.ceil(total / (double) FAST_FORWARD_STEPS)));
        for (int i = 0; i < batch; i++) {
            if (playbackIndex >= total) break;
            GameRecord.Move move = playbackMoves.get(playbackIndex);
            if (move.cell < 0 || move.cell >= field.cells.length) {
                failContinueAnimated();
                return;
            }
            boolean async = !move.flag && field.noGuess && field.state == Minefield.READY
                    && field.canReveal(move.cell);
            if (async) {
                if (!move.hasNoGuessSeed) {
                    failContinueAnimated();
                    return;
                }
                generate(move.cell, move.noGuessSeed, playbackIndex);
                return;
            }
            if (!applyMove(move.cell, move.flag, null)) {
                failContinueAnimated();
                return;
            }
            playbackIndex++;
            if (field.isOver()) {
                failContinueAnimated();
                return;
            }
        }
        if (playbackIndex >= total) completeContinueAnimated();
        else scheduleNextPlayback();
    }

    private void completeContinueAnimated() {
        if (!fastForwarding) return;
        GameRecord record = playbackRecord;
        Minefield targetField = field;
        Random targetRandom = random;
        GameRecord oldRecord = playbackReturnCurrent;
        Minefield oldField = playbackReturnField;
        long oldElapsed = playbackReturnElapsed;
        removeCallbacks(playbackStep);
        cancelGeneration();
        stopPress();
        resetPlaybackState();
        playbackReturnField = null;
        playbackReturnRandom = null;
        playbackReturnCurrent = null;
        if (oldRecord != null && oldField != null) {
            oldRecord.elapsed = oldElapsed;
            oldRecord.state = oldField.state;
            store.archive(oldRecord);
        }
        currentRecord = null;
        field = targetField;
        random = targetRandom;
        store.removeFromRecent(record.id);
        adoptCurrent(record, SystemClock.uptimeMillis());
    }

    private void failContinueAnimated() {
        removeCallbacks(playbackStep);
        cancelGeneration();
        stopPress();
        resetPlaybackState();
        restorePlaybackReturn();
        transition(field != null ? Scene.BOARD : Scene.HOME);
        Toast.makeText(activity, "无法继续该局", Toast.LENGTH_SHORT).show();
        save();
        invalidate();
    }

    private void adoptCurrent(GameRecord record, long now) {
        currentRecord = record;
        bestSaved = false;
        if (field == null) return;
        record.state = field.state;
        accumulated = Math.max(0, record.elapsed);
        started = field.state == Minefield.PLAYING ? now : 0;
        recordAccumulated = Math.max(record.elapsed, record.lastEventTime());
        recordStarted = now;
        if (field.state == Minefield.READY) {
            random = new Random(record.seed);
            recordAccumulated = 0;
            started = 0;
        }
        undoReady = false;
        undoCells = null;
        undoReward = 0;
        doubleTapCell = -1;
        flagTool = false;
        selection = record.preset >= 0 && record.preset < 3 ? record.preset : 3;
        noGuess = record.noGuess;
        if (record.preset == 3) {
            customWidth = record.columns;
            customHeight = record.rows;
            customMines = record.mines;
            customMineRate = record.mineRate >= 1 && record.mineRate <= 99 ? record.mineRate
                    : Minefield.rateForMines(record.columns, record.rows, record.mines);
        }
        generationNote = null;
        locating = false;
        pendingSeek = -1;
        generation = null;
        challengeSourceElapsed = -1;
        prepareBoard();
        if (scene != Scene.BOARD) transition(Scene.BOARD);
        save();
        invalidate();
    }

    private void playSameSeed() {
        GameRecord source = playbackRecord;
        if (source == null) return;
        GameRecord.Move firstReveal = null;
        for (GameRecord.Move move : source.moves) {
            if (!move.flag) {
                firstReveal = move;
                break;
            }
        }
        if (replaying) finishPlayback();
        dismissGameDialog();
        selection = source.preset >= 0 && source.preset < 3 ? source.preset : 3;
        noGuess = source.noGuess;
        if (source.preset == 3) {
            customWidth = source.columns;
            customHeight = source.rows;
            customMines = source.mines;
            customMineRate = source.mineRate >= 1 && source.mineRate <= 99 ? source.mineRate
                    : Minefield.rateForMines(source.columns, source.rows, source.mines);
        }
        startBoard(source.columns, source.rows, source.mines, source.preset, source.noGuess,
                source.mineRate, source.seed);
        challengeSourceElapsed = source.elapsed;
        save();
        if (firstReveal == null) return;
        if (field.noGuess && firstReveal.hasNoGuessSeed) generate(firstReveal.cell, firstReveal.noGuessSeed);
        else applyMove(firstReveal.cell, false, null);
    }

    private void schedulePlayback(long delay) {
        removeCallbacks(playbackStep);
        postDelayed(playbackStep, delay);
    }

    private void scheduleNextPlayback() {
        if (!replaying || playbackPaused || playbackMoves == null || !running) return;
        if (fastForwarding) {
            schedulePlayback(FAST_FORWARD_TICK_MILLIS);
            return;
        }
        long target = playbackBase + (playbackIndex < playbackMoves.size()
                ? playbackMoves.get(playbackIndex).time : 0);
        schedulePlayback(Math.max(0, target - SystemClock.uptimeMillis()));
    }

    private void stepPlayback() {
        if (fastForwarding) advanceFastForward();
        else advancePlayback();
    }

    private void togglePlaybackPause() {
        if (!replaying || fastForwarding) return;
        long now = SystemClock.uptimeMillis();
        if (playbackPaused) {
            playbackPaused = false;
            playbackBase = now - (playbackPausedAt - playbackBase);
            playbackPausedAt = 0;
            if (field != null && field.state == Minefield.PLAYING && started == 0) started = now;
            scheduleNextPlayback();
        } else {
            playbackPaused = true;
            playbackPausedAt = now;
            removeCallbacks(playbackStep);
            cancelGeneration();
            pauseClock();
            audio.stopReveal();
        }
        invalidate();
    }

    private long playbackTime(long now) {
        if (playbackLocateAt > 0) return playbackLocateAt - playbackBase;
        return playbackPaused ? playbackPausedAt - playbackBase : now - playbackBase;
    }

    private void advancePlaybackCamera(long now) {
        playbackCameraMoving = false;
        if (locating || playbackCameras == null || playbackCameras.isEmpty()) return;
        long time = playbackTime(now);
        GameRecord.Camera first = playbackCameras.get(0);
        if (time < first.time) return;
        while (playbackCameraIndex + 1 < playbackCameras.size()
                && playbackCameras.get(playbackCameraIndex + 1).time <= time) playbackCameraIndex++;
        GameRecord.Camera from = playbackCameras.get(playbackCameraIndex);
        if (playbackCameraIndex + 1 >= playbackCameras.size()) {
            applyPlaybackCamera(from);
            return;
        }
        GameRecord.Camera to = playbackCameras.get(playbackCameraIndex + 1);
        boolean hold = playbackCameraMarked
                ? isCameraMarker(playbackCameraIndex) || isCameraMarker(playbackCameraIndex + 1)
                : to.time - from.time > CAMERA_EASE_MAX_MILLIS;
        if (hold) {
            applyPlaybackCamera(from);
            return;
        }
        float ratio = to.time == from.time ? 1 : clamp((time - from.time) / (float)(to.time - from.time), 0, 1);
        zoom = from.zoom + (to.zoom - from.zoom) * ratio;
        left = from.left + (to.left - from.left) * ratio;
        top = from.top + (to.top - from.top) * ratio;
        playbackCameraMoving = ratio < 1 && !playbackPaused;
    }

    private void applyPlaybackCamera(GameRecord.Camera camera) {
        zoom = camera.zoom;
        left = camera.left;
        top = camera.top;
    }

    // 段界采样与上一条完全相同，代表一次手势结束；段外的位置不做补间。
    private boolean isCameraMarker(int index) {
        if (index <= 0 || index >= playbackCameras.size()) return false;
        return playbackCameras.get(index).matches(playbackCameras.get(index - 1));
    }

    private long nextPlaybackCameraDelay(long now) {
        if (!replaying || playbackPaused || locating || playbackCameras == null) return -1;
        long time = playbackTime(now);
        for (int i = playbackCameraIndex; i < playbackCameras.size(); i++) {
            long sample = playbackCameras.get(i).time;
            if (sample > time) return Math.max(0, playbackBase + sample - now);
        }
        return -1;
    }

    private void markPlaybackTap(int cell, boolean flag) {
        playbackTapCell = cell;
        playbackTapFlag = flag;
        playbackTapAt = SystemClock.uptimeMillis();
        activeUntil = Math.max(activeUntil, playbackTapAt + PLAYBACK_TAP_MILLIS);
    }

    private void drawPlaybackTap(Canvas canvas, float x, float y, float size, long now) {
        if (playbackTapCell < 0 || playbackTapAt == 0) return;
        float age = now - playbackTapAt;
        if (age < 0 || age >= PLAYBACK_TAP_MILLIS) return;
        float phase = progress(age, PLAYBACK_TAP_MILLIS);
        float fade = 1 - phase;
        float spread = ease(phase);
        int accent = palette.accent;
        if (playbackTapFlag) {
            float radius = size * (.22f + .80f * spread);
            halo(canvas, x, y, size * (.62f + .80f * spread), color(accent, .42f * fade));
            circle(canvas, x, y, radius * .82f, color(accent, .30f * fade));
            ring(canvas, x, y, radius, color(accent, .95f * fade), Math.max(2, size * .085f));
            ring(canvas, x, y, radius * .58f, color(palette.text, .62f * fade * fade), Math.max(1, size * .04f));
        } else {
            float radius = size * (.26f + .85f * spread);
            halo(canvas, x, y, size * (.70f + .90f * spread), color(accent, .36f * fade * fade));
            ring(canvas, x, y, radius, color(accent, .95f * fade), Math.max(2, size * .09f));
            ring(canvas, x, y, radius * .72f, color(palette.text, .50f * fade * fade), Math.max(1, size * .045f));
        }
    }

    private void advancePlayback() {
        if (!replaying || playbackPaused || scene != Scene.BOARD || field == null || playbackMoves == null) return;
        if (locating) return;
        if (field.isOver() || playbackIndex >= playbackMoves.size()) {
            generationNote = "回放结束";
            invalidate();
            return;
        }
        GameRecord.Move move = playbackMoves.get(playbackIndex);
        if (move.cell < 0 || move.cell >= field.cells.length) {
            generationNote = "回放中断";
            invalidate();
            return;
        }
        boolean async = !move.flag && field.noGuess && field.state == Minefield.READY
                && field.canReveal(move.cell);
        if (async) {
            markPlaybackTap(move.cell, move.flag);
            if (move.hasNoGuessSeed && playbackLayout != null && playbackLayoutMove == playbackIndex) {
                if (applyMove(move.cell, move.flag, playbackLayout, move.noGuessSeed, true)) {
                    playbackIndex++;
                    if (field.isOver()) generationNote = null;
                    else scheduleNextPlayback();
                } else generationNote = "回放中断";
                invalidate();
            } else if (move.hasNoGuessSeed) generate(move.cell, move.noGuessSeed, playbackIndex);
            else applyMove(move.cell, move.flag, null);
            return;
        }
        if (!applyMove(move.cell, move.flag, null)) {
            generationNote = "回放中断";
            invalidate();
            return;
        }
        markPlaybackTap(move.cell, move.flag);
        playbackIndex++;
        if (field.isOver()) {
            generationNote = null;
            invalidate();
            return;
        }
        scheduleNextPlayback();
    }

    private void dismissGameDialog() {
        if (gameDialog != null) {
            gameDialog.dismiss();
            gameDialog = null;
        }
        if (historyDialog != null) {
            HistoryDialog dialog = historyDialog;
            historyDialog = null;
            dialog.dismiss();
        }
        if (helpDialog != null) {
            HelpDialog dialog = helpDialog;
            helpDialog = null;
            dialog.dismiss();
        }
    }

    private void seekPlayback(int target) {
        if (!replaying || playbackRecord == null || playbackMoves == null) return;
        rebuildPlayback(Math.max(0, Math.min(playbackMoves.size(), target)));
    }

    private void rebuildPlayback(int target) {
        GameRecord record = playbackRecord;
        long now = SystemClock.uptimeMillis();
        cancelGeneration();
        audio.stopReveal();
        Random replayRandom = new Random(record.seed);
        Minefield replayField = new Minefield(record.columns, record.rows, record.mines, record.preset,
                record.noGuess, record.mineRate);
        int applied = 0;
        boolean interrupted = false;
        for (int i = 0; i < target; i++) {
            GameRecord.Move move = playbackMoves.get(i);
            if (move.cell < 0 || move.cell >= replayField.cells.length) {
                interrupted = true;
                break;
            }
            byte[] layout = null;
            if (!move.flag && replayField.noGuess && replayField.state == Minefield.READY) {
                if (!move.hasNoGuessSeed) {
                    interrupted = true;
                    break;
                }
                if (playbackLayout == null || playbackLayoutMove != i) {
                    pendingSeek = target;
                    requestPlaybackLayout(i, replayField, move.cell, move.noGuessSeed);
                    return;
                }
                layout = playbackLayout;
            }
            changed.clear();
            if (!(move.flag ? replayField.flag(move.cell, changed)
                    : replayField.reveal(move.cell, replayRandom, layout, changed))) {
                interrupted = true;
                break;
            }
            applied++;
        }
        changed.clear();
        field = replayField;
        random = replayRandom;
        prepareBoard();
        if (scene == Scene.RESULT) {
            transition(Scene.BOARD);
            previous = null;
        }
        playbackIndex = applied;
        long time = playbackMoveTime(applied);
        playbackBase = now - time;
        if (playbackPaused) playbackPausedAt = now;
        applyPlaybackCameraAt(time);
        accumulated = time;
        started = !playbackPaused && applied > 0 && field.state == Minefield.PLAYING ? now : 0;
        playbackTapCell = -1;
        playbackTapAt = 0;
        generationNote = interrupted ? "回放中断" : null;
        invalidate();
        if (!playbackPaused && applied < playbackMoves.size() && !field.isOver()) scheduleNextPlayback();
    }

    private void applyPlaybackCameraAt(long time) {
        playbackCameraIndex = 0;
        if (playbackCameras == null) return;
        int index = -1;
        for (int i = 0; i < playbackCameras.size() && playbackCameras.get(i).time <= time; i++) index = i;
        if (index < 0) return;
        playbackCameraIndex = index;
        applyPlaybackCamera(playbackCameras.get(index));
    }

    private void requestPlaybackLayout(int moveIndex, Minefield opening, int cell, long seed) {
        removeCallbacks(playbackStep);
        Minefield request = opening.copyOpening(false);
        long version = ++generationVersion;
        locating = true;
        playbackLocateAt = SystemClock.uptimeMillis();
        generation = worker.submit(() -> {
            byte[] result = NoGuess.generate(request, cell, seed);
            post(() -> {
                if (version != generationVersion) return;
                generation = null;
                locating = false;
                if (result == null) {
                    pendingSeek = -1;
                    playbackBase += SystemClock.uptimeMillis() - playbackLocateAt;
                    playbackLocateAt = 0;
                    generationNote = "无法定位到该进度";
                    if (!playbackPaused && playbackIndex < playbackMoves.size() && !field.isOver())
                        scheduleNextPlayback();
                    invalidate();
                    return;
                }
                playbackLocateAt = 0;
                playbackLayout = result;
                playbackLayoutMove = moveIndex;
                int target = pendingSeek;
                pendingSeek = -1;
                if (target >= 0) seekPlayback(target);
                invalidate();
            });
        });
        invalidate();
    }

    private void startBoard(int columns, int rows, int mines, int preset, boolean verified, int mineRate) {
        startBoard(columns, rows, mines, preset, verified, mineRate, random.nextLong());
    }

    private void startBoard(int columns, int rows, int mines, int preset, boolean verified, int mineRate, long seed) {
        cancelGeneration();
        stopPress();
        archiveCurrent(SystemClock.uptimeMillis());
        challengeSourceElapsed = -1;
        random = new Random(seed);
        field = new Minefield(columns, rows, mines, preset, verified, mineRate);
        prepareBoard();
        accumulated = started = 0;
        startRecordClock(SystemClock.uptimeMillis());
        flagTool = false;
        doubleTapCell = -1;
        undoReady = false;
        undoCells = null;
        undoReward = 0;
        entranceAt = largeBoard() ? 0 : SystemClock.uptimeMillis();
        activeUntil = entranceAt == 0 ? 0 : entranceAt + 535;
        boolean retry = scene == Scene.RESULT;
        beginRecord(seed);
        transition(Scene.BOARD);
        if (retry) {
            boardFadeIn = true;
            mixingInput = true;
        }
        save();
    }

    private void archiveCurrent(long now) {
        if (currentRecord == null || field == null || !currentRecord.matches(field)) {
            currentRecord = null;
            return;
        }
        currentRecord.elapsed = elapsed(now);
        currentRecord.state = field.state;
        store.archive(currentRecord);
        currentRecord = null;
    }

    private void beginRecord(long seed) {
        long id = store.nextId(System.currentTimeMillis());
        GameRecord record = new GameRecord(id, seed, field.columns, field.rows, field.mines, field.preset,
                field.mineRate, field.noGuess);
        currentRecord = record;
        bestSaved = false;
        cameraSegmentOpen = false;
        cameraSegmentStart = null;
    }

    private void restoreCurrentRecord() {
        GameRecord record = store.loadCurrent();
        if (record == null || !record.matches(field)) return;
        currentRecord = record;
        bestSaved = field.state == Minefield.WON;
        recordAccumulated = record.lastEventTime();
        recordStarted = 0;
        if (field.state == Minefield.READY) random = new Random(record.seed);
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
        updateGameArea();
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
        if (fastForwarding || restoring) return;
        if (replaying) {
            finishPlayback();
            return;
        }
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
        if (scene == Scene.HOME) homeAccessibility.clear();
        stopPress();
        armedHit = null;
        hits.clear();
        endCameraSegment();
        boardGesture = false;
        previous = togglesResult ? null : scene;
        boardFadeIn = false;
        scene = next;
        woodlandBackdrop.setHomeScene(next == Scene.HOME);
        sceneAt = SystemClock.uptimeMillis();
        mixingInput = !togglesResult;
        if (next == Scene.BOARD && !replaying && field != null && !field.isOver()) resumeRecordClock(sceneAt);
        else pauseRecordClock(sceneAt);
        setContentDescription(appName + (next == Scene.HOME ? "，选择模式和难度" :
                next == Scene.RESULT ? "结算" : "棋盘"));
        if (next == Scene.HOME) {
            if (tutorialPromptNeeded()) postDelayed(this::showTutorialPrompt, 320);
            else if (dailyUndoDue) postDelayed(this::showDailyUndoDialog, 320);
        }
        if (next != Scene.HOME) tutorialTip = false;
        invalidate();
    }

    private boolean applyMove(int cell, boolean flag, byte[] verifiedLayout) {
        return applyMove(cell, flag, verifiedLayout, 0, false);
    }

    private boolean applyMove(int cell, boolean flag, byte[] verifiedLayout, long noGuessSeed,
                              boolean hasNoGuessSeed) {
        if (scene != Scene.BOARD || field.isOver() || generation != null) return false;
        if (!flag && field.noGuess && field.state == Minefield.READY && verifiedLayout == null) {
            if (field.canReveal(cell)) generate(cell);
            return false;
        }
        changed.clear();
        boolean ready = field.state == Minefield.READY;
        int openedBefore = field.opened;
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
                if (!replaying) rememberUndo(openedBefore);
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
                if (!replaying && field.state == Minefield.WON) grantUndoReward();
            }
        }
        if (!replaying && currentRecord != null && currentRecord.matches(field)) {
            long time = recordTime(now);
            if (hasNoGuessSeed) currentRecord.addMove(flag, cell, time, noGuessSeed);
            else currentRecord.addMove(flag, cell, time);
        }
        updateOverview();
        changed.clear();
        save();
        invalidate();
        checkTutorialProgress();
        return true;
    }

    private void rememberUndo(int openedBefore) {
        undoCells = new int[changed.size()];
        for (int i = 0; i < undoCells.length; i++) undoCells[i] = changed.get(i);
        undoOpened = openedBefore;
        undoReady = true;
    }

    private void grantUndoReward() {
        undoReward = Minefield.undoReward(field.preset, field.columns, field.rows, field.mines, field.mineRate);
        if (undoReward <= 0) return;
        undoStock += undoReward;
        preferences.edit().putInt(UNDO_STOCK_KEY, undoStock).apply();
    }

    private void undoFromResult() {
        if (replaying || scene != Scene.RESULT || field == null || field.state != Minefield.LOST) return;
        if (!undoReady || undoCells == null || undoStock <= 0) return;
        field.undoReveal(undoCells, undoOpened);
        for (int cell : undoCells) {
            if (cell < 0 || cell >= reveals.length) continue;
            reveals[cell] = 0;
            flags[cell] = 0;
        }
        undoReady = false;
        undoCells = null;
        undoStock--;
        undoReward = 0;
        preferences.edit().putInt(UNDO_STOCK_KEY, undoStock).apply();
        explosionAt = 0;
        resultAt = 0;
        if (currentRecord != null && currentRecord.matches(field)) {
            currentRecord.removeLastMove();
            currentRecord.undoCount++;
        }
        started = SystemClock.uptimeMillis();
        audio.play(GameAudio.Effect.BUTTON);
        updateOverview();
        transition(Scene.BOARD);
        save();
        invalidate();
    }

    private void refreshDailyUndo() {
        String today = undoDayKey();
        if (today.equals(preferences.getString(UNDO_DAY_KEY, null))) return;
        undoStock++;
        preferences.edit().putInt(UNDO_STOCK_KEY, undoStock).putString(UNDO_DAY_KEY, today).apply();
        dailyUndoDue = true;
        if (scene == Scene.HOME) postDelayed(this::showDailyUndoDialog, 320);
    }

    private void showDailyUndoDialog() {
        if (!dailyUndoDue || scene != Scene.HOME || activity.isFinishing()) return;
        dailyUndoDue = false;
        dismissGameDialog();
        GameDialog dialog = new GameDialog(activity, audio, palette, "每日悔棋");
        dialog.addContent(GameDialog.text(activity,
                "今天的免费悔棋 +1 次，现在共有 " + undoStock + " 次。", 15, palette.text, false), 12);
        dialog.addContent(GameDialog.text(activity,
                "踩到地雷后，可以在结算页悔棋一次，继续这一局。", 14, palette.muted, false), 6);
        LinearLayout actions = new LinearLayout(activity);
        dialog.addContent(actions, 18);
        dialog.addButton(actions, "知道了", true, dialog::dismiss);
        gameDialog = dialog;
        dialog.setOnDismissListener(() -> {
            if (gameDialog == dialog) gameDialog = null;
        });
        dialog.show();
    }

    private static String undoDayKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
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
        generate(cell, random.nextLong());
    }

    private void generate(int cell, long seed) {
        generate(cell, seed, -1);
    }

    private void generate(int cell, long seed, int moveIndex) {
        Minefield request = field.copyOpening(false);
        long version = ++generationVersion;
        generationNote = null;
        locating = false;
        playbackLocateAt = 0;
        pendingSeek = -1;
        generation = worker.submit(() -> {
            byte[] result = NoGuess.generate(request, cell, seed);
            post(() -> {
                if (version != generationVersion) return;
                generation = null;
                if (result == null) {
                    if (fastForwarding) {
                        failContinueAnimated();
                        return;
                    }
                    generationNote = replaying ? "回放中断：无法生成棋盘" : "未生成无猜棋盘，点格重试";
                } else {
                    if (replaying && moveIndex >= 0) {
                        playbackLayout = result;
                        playbackLayoutMove = moveIndex;
                    }
                    if (applyMove(cell, false, result, seed, true)) {
                        if (replaying) {
                            playbackIndex++;
                            if (field.isOver()) {
                                generationNote = null;
                                if (fastForwarding) {
                                    failContinueAnimated();
                                    return;
                                }
                            } else if (fastForwarding && playbackMoves != null
                                    && playbackIndex >= playbackMoves.size()) {
                                completeContinueAnimated();
                            } else scheduleNextPlayback();
                        }
                    } else if (replaying) {
                        if (fastForwarding) {
                            failContinueAnimated();
                            return;
                        }
                        generationNote = "回放中断";
                    }
                }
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
        locating = false;
        playbackLocateAt = 0;
        pendingSeek = -1;
    }

    boolean back() {
        if (tutorialStep >= 0) {
            exitTutorial(false);
            return true;
        }
        if (fastForwarding || restoring) return true;
        if (scene == Scene.HOME) {
            dismissGameDialog();
            gameDialog = new GameDialog(activity, audio, palette, "退出游戏");
            gameDialog.addContent(GameDialog.text(activity, "确定退出游戏吗？", 15, palette.text, false), 12);
            gameDialog.show("退出", activity::finish);
        } else if (scene == Scene.SPLASH) transition(Scene.HOME);
        else if (scene == Scene.RESULT) {
            if (replaying) finishPlayback();
            else showBoard();
        }
        else showHome();
        return true;
    }

    void resume() {
        running = true;
        woodlandBackdrop.setRunning(true);
        candyBackdrop.setRunning(true);
        refreshDailyUndo();
        long now = SystemClock.uptimeMillis();
        if (scene == Scene.BOARD && field != null && field.state == Minefield.PLAYING && started == 0
                && (!replaying || !playbackPaused) && !fastForwarding && !restoring) started = now;
        if (scene == Scene.BOARD && !replaying && !restoring && field != null && !field.isOver())
            resumeRecordClock(now);
        if (replaying && !playbackPaused) {
            if (playbackSuspendAt > 0) {
                playbackBase += now - playbackSuspendAt;
                playbackSuspendAt = 0;
            }
            scheduleNextPlayback();
        }
        invalidate();
    }

    void pause() {
        running = false;
        woodlandBackdrop.setRunning(false);
        candyBackdrop.setRunning(false);
        removeCallbacks(clockTick);
        removeCallbacks(playbackStep);
        long now = SystemClock.uptimeMillis();
        if (replaying && !playbackPaused && playbackSuspendAt == 0) playbackSuspendAt = now;
        endCameraSegment();
        pauseRecordClock(now);
        stopPress();
        if (!restoring && !fastForwarding) cancelGeneration();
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

    private long recordTime(long now) {
        return recordAccumulated + (recordStarted == 0 ? 0 : now - recordStarted);
    }

    private void startRecordClock(long now) {
        recordAccumulated = 0;
        recordStarted = now;
    }

    private void resumeRecordClock(long now) {
        if (recordStarted == 0) recordStarted = now;
    }

    private void pauseRecordClock(long now) {
        if (recordStarted == 0) return;
        recordAccumulated = recordTime(now);
        recordStarted = 0;
    }

    static String timeText(long milliseconds) {
        if (milliseconds < 0) milliseconds = 0;
        long seconds = milliseconds / 1000;
        long minutes = seconds / 60;
        seconds %= 60;
        long millis = milliseconds % 1000;
        String fraction = millis < 10 ? "00" + millis : millis < 100 ? "0" + millis : Long.toString(millis);
        return (minutes < 10 ? "0" : "") + minutes + ":" + (seconds < 10 ? "0" : "") + seconds
                + "." + fraction;
    }

    private void save() {
        if (field == null || replaying || restoring || tutorialStep >= 0) return;
        SharedPreferences.Editor editor = preferences.edit();
        if (currentRecord != null && currentRecord.matches(field)) {
            currentRecord.elapsed = elapsed(SystemClock.uptimeMillis());
            currentRecord.state = field.state;
            store.putCurrent(currentRecord);
            if (field.state == Minefield.WON && !bestSaved) {
                store.insertBest(currentRecord);
                bestSaved = true;
            }
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(64 + field.cells.length * 2);
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                output.writeInt(SAVE_VERSION);
                output.writeLong(elapsed(SystemClock.uptimeMillis()));
                field.write(output);
                boolean undoStored = undoReady && undoCells != null;
                output.writeBoolean(undoStored);
                if (undoStored) {
                    output.writeInt(undoOpened);
                    output.writeInt(undoCells.length);
                    for (int cell : undoCells) output.writeInt(cell);
                }
                output.writeBoolean(challengeSourceElapsed >= 0);
                if (challengeSourceElapsed >= 0) output.writeLong(challengeSourceElapsed);
            }
            editor.putString("board", Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP));
        } catch (IOException error) {
            android.util.Log.w("MineSweeper", "Failed to save board", error);
        }
        editor.apply();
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
            undoReady = false;
            undoCells = null;
            challengeSourceElapsed = -1;
            if (input.available() > 0 && input.readBoolean()) {
                int openedBefore = input.readInt();
                int count = input.readInt();
                if (count < 0 || count > field.cells.length) throw new IOException("Invalid undo state");
                int[] cells = new int[count];
                for (int i = 0; i < count; i++) {
                    int cell = input.readInt();
                    if (cell < 0 || cell >= field.cells.length) throw new IOException("Invalid undo cell");
                    cells[i] = cell;
                }
                undoOpened = openedBefore;
                undoCells = cells;
                undoReady = field.state == Minefield.LOST;
            }
            if (input.available() > 0 && input.readBoolean()) {
                long savedChallenge = input.readLong();
                if (savedChallenge >= 0) challengeSourceElapsed = savedChallenge;
            }
        } catch (IOException | IllegalArgumentException error) {
            android.util.Log.w("MineSweeper", "Failed to load board", error);
        }
    }

    private boolean tutorialPromptNeeded() {
        return tutorialStep < 0 && !preferences.getBoolean(TUTORIAL_ASKED_KEY, false);
    }

    private void showTutorialPrompt() {
        if (scene != Scene.HOME || activity.isFinishing() || tutorialStep >= 0) return;
        if (preferences.getBoolean(TUTORIAL_ASKED_KEY, false)) return;
        preferences.edit().putBoolean(TUTORIAL_ASKED_KEY, true).apply();
        dismissGameDialog();
        GameDialog dialog = new GameDialog(activity, audio, palette, "新手引导");
        dialog.addContent(GameDialog.text(activity, "您需要教学么？", 15, palette.text, false), 12);
        LinearLayout actions = new LinearLayout(activity);
        actions.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        dialog.addContent(actions, 18);
        dialog.addButton(actions, "我是高手懂嘛？", false, dialog::dismiss);
        dialog.addButton(actions, "我是新手", true, () -> {
            dialog.dismiss();
            startTutorial();
        });
        gameDialog = dialog;
        dialog.setOnDismissListener(() -> {
            if (gameDialog == dialog) gameDialog = null;
            if (dailyUndoDue && tutorialStep < 0) postDelayed(this::showDailyUndoDialog, 320);
        });
        dialog.show();
    }

    private void startTutorial() {
        if (tutorialStep >= 0) return;
        dismissGameDialog();
        cancelGeneration();
        stopPress();
        preferences.edit().putBoolean(TUTORIAL_ASKED_KEY, true).apply();
        currentRecord = null;
        bestSaved = false;
        replaying = false;
        fastForwarding = false;
        restoring = false;
        challengeSourceElapsed = -1;
        field = Minefield.fixed(TUTORIAL_COLUMNS, TUTORIAL_ROWS, TUTORIAL_MINES);
        random = new Random();
        prepareBoard();
        accumulated = 0;
        started = SystemClock.uptimeMillis();
        flagTool = false;
        doubleTapCell = -1;
        undoReady = false;
        undoCells = null;
        undoReward = 0;
        undoOpened = 0;
        recordAccumulated = 0;
        recordStarted = 0;
        entranceAt = SystemClock.uptimeMillis();
        activeUntil = entranceAt + 535;
        tutorialTip = false;
        tutorialFocus.setEmpty();
        tutorialFeedbackAt = 0;
        tutorialFeedbackBounds.setEmpty();
        tutorialDown = TOUCH_NONE;
        tutorialStep = 0;
        transition(Scene.BOARD);
        setTutorialStep(0);
        invalidate();
    }

    private void exitTutorial(boolean finished) {
        if (tutorialStep < 0) return;
        tutorialStep = -1;
        tutorialDown = TOUCH_NONE;
        tutorialFocusActive = false;
        tutorialLines = new String[0];
        tutorialExitBounds.setEmpty();
        tutorialNextBounds.setEmpty();
        tutorialFeedbackAt = 0;
        tutorialFeedbackBounds.setEmpty();
        tutorialTip = finished;
        removeCallbacks(hold);
        stopPress();
        cancelGeneration();
        armedHit = null;
        field = null;
        currentRecord = null;
        replaying = false;
        fastForwarding = false;
        restoring = false;
        accumulated = 0;
        started = 0;
        flagTool = false;
        doubleTapCell = -1;
        undoReady = false;
        undoCells = null;
        undoReward = 0;
        undoOpened = 0;
        challengeSourceElapsed = -1;
        recordAccumulated = 0;
        recordStarted = 0;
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
            restoreCurrentRecord();
            if (currentRecord != null && field.state == Minefield.READY)
                random = new Random(currentRecord.seed);
        }
        transition(Scene.HOME);
        invalidate();
    }

    private void setTutorialStep(int step) {
        tutorialStep = step;
        tutorialStepAt = SystemClock.uptimeMillis();
        doubleTapCell = -1;
        stopPress();
        tutorialDown = TOUCH_NONE;
        RectF goal = new RectF();
        if (tutorialTargetRect(step, goal)) {
            tutorialFocusFrom.set(tutorialFocus.isEmpty() ? goal : tutorialFocus);
            tutorialFocusGoal.set(goal);
            tutorialFocusAt = tutorialStepAt;
            tutorialFocusActive = true;
            tutorialRadius = Math.min(14, Math.min(goal.width(), goal.height()) * .28f);
        } else {
            tutorialFocusActive = false;
            tutorialFocusAt = tutorialStepAt;
        }
        layoutTutorialPanel();
        invalidate();
    }

    private void layoutTutorialPanel() {
        if (tutorialStep < 0 || tutorialStep >= TUTORIAL_PROMPTS.length) {
            tutorialLines = new String[0];
            return;
        }
        tutorialExitBounds.set(WIDTH - 12 - 64, 14, WIDTH - 12, 38);
        float lineHeight = 21;
        int kind = TUTORIAL_KIND[tutorialStep];
        if (tutorialFocusActive) {
            float cardWidth = 280;
            float left = clamp(tutorialFocusGoal.centerX() - cardWidth / 2, 12, WIDTH - 12 - cardWidth);
            float innerLeft = left + 14, innerRight = left + cardWidth - 14;
            tutorialLines = wrapText(TUTORIAL_PROMPTS[tutorialStep], innerRight - innerLeft, 15, false);
            float cardHeight = 34 + tutorialLines.length * lineHeight + 12;
            float aboveTop = tutorialFocusGoal.top - 10 - cardHeight;
            float belowTop = tutorialFocusGoal.bottom + 10;
            if (aboveTop >= 46) {
                tutorialTipAbove = true;
                tutorialPanel.set(left, aboveTop, left + cardWidth, aboveTop + cardHeight);
            } else if (belowTop + cardHeight <= height - 12) {
                tutorialTipAbove = false;
                tutorialPanel.set(left, belowTop, left + cardWidth, belowTop + cardHeight);
            } else {
                tutorialTipAbove = aboveTop > 0;
                float top = tutorialTipAbove ? Math.max(46, aboveTop) : belowTop;
                top = Math.min(top, Math.max(12, height - 12 - cardHeight));
                tutorialPanel.set(left, top, left + cardWidth, top + cardHeight);
            }
            tutorialPointerX = clamp(tutorialFocusGoal.centerX(), tutorialPanel.left + 18, tutorialPanel.right - 18);
            tutorialNextBounds.setEmpty();
        } else {
            float cardWidth = 336;
            float left = (WIDTH - cardWidth) / 2f, innerLeft = left + 14, innerRight = left + cardWidth - 14;
            tutorialLines = wrapText(TUTORIAL_PROMPTS[tutorialStep], innerRight - innerLeft, 15, false);
            float top = Math.max(56, height * .22f);
            float bodyBottom = top + 34 + tutorialLines.length * lineHeight;
            if (kind == GUIDE_NEXT || kind == GUIDE_FINISH) {
                tutorialNextBounds.set(innerLeft, bodyBottom + 8, innerRight, bodyBottom + 8 + 40);
                tutorialPanel.set(left, top, left + cardWidth, tutorialNextBounds.bottom + 14);
            } else {
                tutorialNextBounds.setEmpty();
                tutorialPanel.set(left, top, left + cardWidth, bodyBottom + 12);
            }
            tutorialTipAbove = false;
        }
    }

    private void pulseTutorialFeedback() {
        if (tutorialFocusGoal.isEmpty()) return;
        tutorialFeedbackBounds.set(tutorialFocusGoal);
        tutorialFeedbackAt = SystemClock.uptimeMillis();
    }

    private String[] wrapText(String label, float maxWidth, float size, boolean bold) {
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextSize(size);
        ArrayList<String> lines = new ArrayList<>();
        for (String paragraph : label.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < paragraph.length(); i++) {
                char ch = paragraph.charAt(i);
                line.append(ch);
                if (paint.measureText(line.toString()) > maxWidth && line.length() > 1) {
                    line.setLength(line.length() - 1);
                    lines.add(line.toString());
                    line.setLength(0);
                    line.append(ch);
                }
            }
            lines.add(line.toString());
        }
        return lines.toArray(new String[0]);
    }

    private boolean tutorialTargetRect(int step, RectF out) {
        int kind = TUTORIAL_KIND[step];
        if (kind == GUIDE_FLIP) {
            out.set(20, height - 95, 146, height - 43);
            out.inset(-4, -4);
            return true;
        }
        if (kind == GUIDE_FLAG) {
            out.set(155, height - 95, 281, height - 43);
            out.inset(-4, -4);
            return true;
        }
        if (kind == GUIDE_TAP || kind == GUIDE_HOLD || kind == GUIDE_DOUBLE) {
            int cell = TUTORIAL_TARGET[step];
            if (field == null || cell < 0) return false;
            float size = unit * zoom;
            float l = left + (cell % field.columns) * size;
            float t = top + (cell / field.columns) * size;
            out.set(l, t, l + size, t + size);
            out.inset(-2, -2);
            return true;
        }
        return false;
    }

    private boolean inTutorialButton(int kind, float x, float y) {
        if (y < height - 95 || y > height - 43) return false;
        if (kind == GUIDE_FLIP) return x >= 20 && x <= 146;
        return x >= 155 && x <= 281;
    }

    private void checkTutorialProgress() {
        if (tutorialStep < 0 || tutorialStep >= TUTORIAL_KIND.length || field == null) return;
        int kind = TUTORIAL_KIND[tutorialStep];
        if (kind != GUIDE_TAP && kind != GUIDE_HOLD && kind != GUIDE_DOUBLE) return;
        boolean done;
        switch (tutorialStep) {
            case 2: done = field.cells[TUTORIAL_START] == Minefield.OPEN; break;
            case 3: done = field.cells[TUTORIAL_MINE_A] == Minefield.FLAGGED; break;
            case 4: done = field.cells[TUTORIAL_SAFE_A] == Minefield.OPEN; break;
            case 5: done = field.cells[TUTORIAL_TWO_A] == Minefield.FLAGGED
                    && field.cells[TUTORIAL_TWO_B] == Minefield.FLAGGED; break;
            case 7: done = field.cells[TUTORIAL_MINE_B] == Minefield.FLAGGED; break;
            case 8: done = field.cells[TUTORIAL_MINE_B] == Minefield.COVERED; break;
            case 9: done = field.cells[TUTORIAL_MINE_B] == Minefield.FLAGGED; break;
            case 10: done = field.cells[TUTORIAL_SAFE_B] == Minefield.OPEN; break;
            default: done = false;
        }
        if (done) {
            pulseTutorialFeedback();
            setTutorialStep(tutorialStep + 1);
        }
    }

    private boolean tutorialTouch(MotionEvent event) {
        int action = event.getActionMasked();
        float x = toBoardX(event.getX()), y = event.getY() / density;
        if (action == MotionEvent.ACTION_DOWN) {
            downX = x;
            downY = y;
            dragging = false;
            tutorialDown = TOUCH_NONE;
            if (tutorialExitBounds.contains(x, y)) {
                tutorialDown = TOUCH_EXIT;
                return true;
            }
            if (!tutorialNextBounds.isEmpty() && tutorialNextBounds.contains(x, y)) {
                tutorialDown = TOUCH_NEXT;
                return true;
            }
            int kind = TUTORIAL_KIND[tutorialStep];
            if (kind == GUIDE_FLIP || kind == GUIDE_FLAG) {
                if (inTutorialButton(kind, x, y)) {
                    tutorialDown = TOUCH_BUTTON;
                    armedHit = hitAt(x, y);
                    pressedAt = SystemClock.uptimeMillis();
                    invalidate();
                }
                return true;
            }
            if (kind == GUIDE_TAP || kind == GUIDE_HOLD || kind == GUIDE_DOUBLE) {
                int cell = TUTORIAL_TARGET[tutorialStep];
                if (cellAt(x, y) == cell) {
                    tutorialDown = TOUCH_CELL;
                    pressed = cell;
                    pressedAt = SystemClock.uptimeMillis();
                    moveArmed = kind == GUIDE_HOLD;
                    activeUntil = Math.max(activeUntil, pressedAt + 80);
                    if (moveArmed && field.canFlag(cell)) {
                        long elapsed = pressedAt - event.getDownTime();
                        postDelayed(hold, Math.max(0, FLAG_HOLD_MILLIS - elapsed));
                    }
                    invalidate();
                }
            }
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            if (tutorialDown == TOUCH_CELL) stopPress();
            armedHit = null;
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (tutorialDown == TOUCH_CELL && outsideTapSlop(x, y)) {
                dragging = true;
                stopPress();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            int down = tutorialDown;
            tutorialDown = TOUCH_NONE;
            if (down == TOUCH_EXIT) {
                if (tutorialExitBounds.contains(x, y)) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    audio.play(GameAudio.Effect.BUTTON);
                    exitTutorial(false);
                }
                return true;
            }
            if (down == TOUCH_NEXT) {
                if (tutorialNextBounds.contains(x, y)) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    audio.play(GameAudio.Effect.BUTTON);
                    if (TUTORIAL_KIND[tutorialStep] == GUIDE_FINISH) exitTutorial(true);
                    else setTutorialStep(tutorialStep + 1);
                }
                return true;
            }
            if (down == TOUCH_BUTTON) {
                armedHit = null;
                int kind = TUTORIAL_KIND[tutorialStep];
                if (inTutorialButton(kind, x, y)) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    audio.play(GameAudio.Effect.BUTTON);
                    pulseTutorialFeedback();
                    if (kind == GUIDE_FLAG) chooseTool(true);
                    setTutorialStep(tutorialStep + 1);
                }
                invalidate();
                return true;
            }
            if (down == TOUCH_CELL) {
                int cell = TUTORIAL_TARGET[tutorialStep];
                int kind = TUTORIAL_KIND[tutorialStep];
                boolean stationary = !dragging && !outsideTapSlop(x, y);
                boolean wasPressed = pressed == cell;
                stopPress();
                if (stationary && wasPressed) {
                    if (kind == GUIDE_HOLD) {
                        invalidate();
                        return true;
                    }
                    long tapAt = SystemClock.uptimeMillis();
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    pulseTutorialFeedback();
                    if (kind == GUIDE_DOUBLE) {
                        boolean chord = cell == doubleTapCell
                                && tapAt - doubleTapAt <= ViewConfiguration.getDoubleTapTimeout()
                                && field.cells[cell] == Minefield.OPEN && field.canReveal(cell);
                        doubleTapCell = chord ? -1 : cell;
                        doubleTapAt = tapAt;
                        if (!applyMove(cell, chord ? false : flagTool, null))
                            audio.play(GameAudio.Effect.CELL_TAP);
                    } else {
                        if (!applyMove(cell, flagTool, null)) audio.play(GameAudio.Effect.CELL_TAP);
                    }
                }
                invalidate();
                return true;
            }
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            if (tutorialDown == TOUCH_CELL) stopPress();
            tutorialDown = TOUCH_NONE;
            armedHit = null;
            invalidate();
        }
        return true;
    }

    private void drawTutorialOverlay(Canvas canvas, long now) {
        if (tutorialStep < 0 || tutorialStep >= TUTORIAL_PROMPTS.length) return;
        boolean pressing = tutorialDown == TOUCH_CELL || tutorialDown == TOUCH_BUTTON;
        float pressGlow = pressing ? ease(progress(now - pressedAt, 110)) : 0;
        float appear = ease(progress(now - tutorialFocusAt, 260));
        if (tutorialFocusActive) {
            tutorialFocus.set(
                    tutorialFocusFrom.left + (tutorialFocusGoal.left - tutorialFocusFrom.left) * appear,
                    tutorialFocusFrom.top + (tutorialFocusGoal.top - tutorialFocusFrom.top) * appear,
                    tutorialFocusFrom.right + (tutorialFocusGoal.right - tutorialFocusFrom.right) * appear,
                    tutorialFocusFrom.bottom + (tutorialFocusGoal.bottom - tutorialFocusFrom.bottom) * appear);
            float pulse = .5f + .5f * (float) Math.sin((now - tutorialStepAt) * 2 * Math.PI / 1400);
            float grow = 1.5f + 3f * pulse + 1.5f * pressGlow;
            tutorialHole.set(tutorialFocus);
            tutorialHole.inset(-grow, -grow);
            int layer = canvas.saveLayer(0, 0, WIDTH, height, null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color(palette.resultShade, .82f));
            canvas.drawRect(0, 0, WIDTH, height, paint);
            paint.setXfermode(tutorialClear);
            canvas.drawRoundRect(tutorialHole, tutorialRadius + grow, tutorialRadius + grow, paint);
            paint.setXfermode(null);
            canvas.restoreToCount(layer);
            boolean holding = pressing && TUTORIAL_KIND[tutorialStep] == GUIDE_HOLD && pressed >= 0;
            float hold = holding ? clamp((now - pressedAt) / (float) FLAG_HOLD_MILLIS, 0, 1) : 0;
            float tint = Math.max(.14f * pressGlow, .24f * hold);
            if (tint > 0) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(color(palette.accent, tint));
                canvas.drawRoundRect(tutorialHole, tutorialRadius + grow, tutorialRadius + grow, paint);
            }
            float glow = clamp(.55f + .45f * pulse + .45f * pressGlow, 0, 1);
            outline(canvas, tutorialHole.left, tutorialHole.top, tutorialHole.right, tutorialHole.bottom,
                    tutorialRadius + grow, color(palette.accent, .22f * glow), 8 + 3 * pressGlow);
            outline(canvas, tutorialHole.left, tutorialHole.top, tutorialHole.right, tutorialHole.bottom,
                    tutorialRadius + grow, color(palette.accent, .65f * glow), 3 + 1.5f * pressGlow);
            outline(canvas, tutorialHole.left, tutorialHole.top, tutorialHole.right, tutorialHole.bottom,
                    tutorialRadius + grow, color(palette.accent, .9f), 1.5f);
        } else {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color(palette.resultShade, .82f));
            canvas.drawRect(0, 0, WIDTH, height, paint);
        }
        long flashAge = now - tutorialFeedbackAt;
        if (tutorialFeedbackAt > 0 && flashAge >= 0 && flashAge < 520 && !tutorialFeedbackBounds.isEmpty()) {
            float f = clamp(flashAge / 520f, 0f, 1f);
            float grow = 4f + 26f * ease(f);
            float alpha = 1 - f;
            outline(canvas, tutorialFeedbackBounds.left - grow, tutorialFeedbackBounds.top - grow,
                    tutorialFeedbackBounds.right + grow, tutorialFeedbackBounds.bottom + grow,
                    14 + grow, color(palette.accent, alpha * .5f), 7f * (1 - f) + 1f);
            outline(canvas, tutorialFeedbackBounds.left - grow * .45f, tutorialFeedbackBounds.top - grow * .45f,
                    tutorialFeedbackBounds.right + grow * .45f, tutorialFeedbackBounds.bottom + grow * .45f,
                    14 + grow * .45f, color(palette.accent, alpha * .7f), 2f);
        }
        round(canvas, tutorialPanel.left, tutorialPanel.top, tutorialPanel.right, tutorialPanel.bottom, 18,
                palette.surface);
        outline(canvas, tutorialPanel.left, tutorialPanel.top, tutorialPanel.right, tutorialPanel.bottom, 18,
                color(palette.accent, .45f), 1);
        if (tutorialFocusActive) {
            path.reset();
            if (tutorialTipAbove) {
                float edge = tutorialPanel.bottom - 1;
                path.moveTo(tutorialPointerX - 9, edge);
                path.lineTo(tutorialPointerX + 9, edge);
                path.lineTo(tutorialPointerX, edge + 10);
            } else {
                float edge = tutorialPanel.top + 1;
                path.moveTo(tutorialPointerX - 9, edge);
                path.lineTo(tutorialPointerX + 9, edge);
                path.lineTo(tutorialPointerX, edge - 10);
            }
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(palette.surface);
            canvas.drawPath(path, paint);
        }
        float innerLeft = tutorialPanel.left + 14;
        text(canvas, "新手教程  " + (tutorialStep + 1) + "/" + TUTORIAL_PROMPTS.length,
                innerLeft, tutorialPanel.top + 24, 12, palette.accent, true, false);
        float lineHeight = 21;
        float bodyTop = tutorialPanel.top + 34;
        for (int i = 0; i < tutorialLines.length; i++)
            text(canvas, tutorialLines[i], innerLeft, bodyTop + 15 + i * lineHeight, 15, palette.text,
                    false, false);
        if (!tutorialNextBounds.isEmpty()) {
            round(canvas, tutorialNextBounds.left, tutorialNextBounds.top, tutorialNextBounds.right,
                    tutorialNextBounds.bottom, 14,
                    tutorialDown == TOUCH_NEXT ? palette.primaryPressed : palette.primaryFill);
            text(canvas, TUTORIAL_KIND[tutorialStep] == GUIDE_FINISH ? "知道了" : "下一步",
                    (tutorialNextBounds.left + tutorialNextBounds.right) / 2,
                    (tutorialNextBounds.top + tutorialNextBounds.bottom) / 2 + 6, 16,
                    palette.primaryText, true, true);
        }
        round(canvas, tutorialExitBounds.left, tutorialExitBounds.top, tutorialExitBounds.right,
                tutorialExitBounds.bottom, 10, palette.panel);
        outline(canvas, tutorialExitBounds.left, tutorialExitBounds.top, tutorialExitBounds.right,
                tutorialExitBounds.bottom, 10, palette.border, 1);
        text(canvas, "退出教程", (tutorialExitBounds.left + tutorialExitBounds.right) / 2,
                (tutorialExitBounds.top + tutorialExitBounds.bottom) / 2 + 4, 11, palette.muted, true, true);
    }

    private void drawHelpTip(Canvas canvas) {
        float l = 170, t = 74, r = 362, b = 108;
        path.reset();
        path.moveTo(257, t);
        path.lineTo(273, t);
        path.lineTo(265, t - 11);
        path.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(palette.surface);
        canvas.drawPath(path, paint);
        round(canvas, l, t, r, b, 12, palette.surface);
        outline(canvas, l, t, r, b, 12, color(palette.accent, .7f), 1);
        text(canvas, "忘了怎么操作？点这里回来看", (l + r) / 2, t + 22, 12, palette.accent, true, true);
    }

    private final class HomeAccessibility extends AccessibilityNodeProvider {
        private int focused = -1, hovered = -1;

        @Override public AccessibilityNodeInfo createAccessibilityNodeInfo(int index) {
            if (scene != Scene.HOME) return null;
            if (index == HOST_VIEW_ID) {
                AccessibilityNodeInfo host = AccessibilityNodeInfo.obtain(GameView.this);
                onInitializeAccessibilityNodeInfo(host);
                host.setClickable(false);
                host.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
                host.addChild(GameView.this, SETTINGS_ID);
                host.addChild(GameView.this, HELP_ID);
                return host;
            }
            if (index != SETTINGS_ID && index != HELP_ID) return null;
            boolean settings = index == SETTINGS_ID;
            AccessibilityNodeInfo node = AccessibilityNodeInfo.obtain(GameView.this, index);
            node.setParent(GameView.this);
            node.setPackageName(getContext().getPackageName());
            node.setClassName(Button.class.getName());
            node.setText(settings ? SETTINGS_LABEL : HELP_DESCRIPTION);
            node.setEnabled(isEnabled());
            node.setFocusable(true);
            node.setClickable(true);
            node.setAccessibilityFocused(index == focused);
            node.setVisibleToUser(isShown() && getWindowVisibility() == VISIBLE);
            node.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
            node.addAction(index == focused ? AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS
                    : AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS);
            RectF area = settings ? settingsBounds : helpBounds;
            Rect bounds = new Rect((int)(viewportLeft + area.left * density), (int)(area.top * density),
                    (int)Math.ceil(viewportLeft + area.right * density), (int)Math.ceil(area.bottom * density));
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
            if (scene != Scene.HOME || (index != SETTINGS_ID && index != HELP_ID)) return false;
            if (action == AccessibilityNodeInfo.ACTION_CLICK && !mixingInput && isEnabled()) {
                audio.play(GameAudio.Effect.BUTTON);
                if (index == SETTINGS_ID) showSettings();
                else showHelp();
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
            event.getText().add(index == HELP_ID ? HELP_DESCRIPTION : SETTINGS_LABEL);
            getParent().requestSendAccessibilityEvent(GameView.this, event);
        }
    }

    private static final class Hit {
        final RectF bounds;
        final String label;
        final Runnable action;
        Hit(RectF bounds, String label, Runnable action) { this.bounds = bounds; this.label = label; this.action = action; }
    }
}
