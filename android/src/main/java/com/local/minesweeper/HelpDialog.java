package com.local.minesweeper;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static com.local.minesweeper.GameDialog.MEDIUM;
import static com.local.minesweeper.GameDialog.dp;
import static com.local.minesweeper.GameDialog.rounded;
import static com.local.minesweeper.GameDialog.text;

final class HelpDialog {
    private static final String[] TAB_LABELS = { "记录", "悔棋" };
    private static final int COVERED = -1, FLAG = -2, MINE = -3, LIST = -4;
    private static final int ANIM_NONE = 0, ANIM_REVEAL = 1, ANIM_LONG_PRESS = 2, ANIM_FLAG_MODE = 3,
            ANIM_UNDO = 4, ANIM_REPLAY = 5, ANIM_RULES = 6;

    private static final int[] BASIC_BOARD = {
            FLAG, 1, 0,
            1, 2, 1,
            0, 1, FLAG
    };
    private static final int[] BASIC_SAFE = { 1, 2, 3, 5, 6, 7 };
    private static final int[] BASIC_VALUES = { 1, 0, 1, 1, 0, 1 };
    private static final int[] REVEAL = {
            FLAG, COVERED, COVERED,
            COVERED, 2, COVERED,
            COVERED, COVERED, FLAG
    };
    private static final int[] SINGLE_FLAG = {
            COVERED, COVERED, COVERED,
            COVERED, FLAG, COVERED,
            COVERED, COVERED, COVERED
    };
    private static final int[] FLAG_MODE = {
            COVERED, FLAG, COVERED,
            FLAG, 2, COVERED,
            COVERED, COVERED, COVERED
    };
    private static final int[] MODE_BOARD = {
            COVERED, COVERED, FLAG,
            COVERED, 1, COVERED,
            COVERED, COVERED, COVERED
    };
    private static final int[] VIEW_BOARD = {
            COVERED, 0, COVERED,
            0, 0, COVERED,
            COVERED, COVERED, COVERED
    };
    private static final int[] LIST_BOARD = { LIST };
    private static final int[] CHALLENGE_BOARD = {
            COVERED, COVERED, COVERED,
            COVERED, 1, COVERED,
            FLAG, COVERED, COVERED
    };
    private static final int[] CONTINUE_BOARD = {
            0, COVERED, COVERED,
            COVERED, 1, COVERED,
            COVERED, COVERED, COVERED
    };
    private static final int[] UNDO_BOARD = {
            COVERED, 0, COVERED,
            0, MINE, 0,
            COVERED, 0, COVERED
    };
    private static final int[] FLAG_MODE_REVEALS = { 0, 2, 5, 6, 7, 8 };

    private static final Item[][] PAGES = {
            {
                    new Item(LIST_BOARD, ANIM_REPLAY, "历史记录与回放",
                            "对局自动保存，可在「历史记录」按最近、经典、无猜及难度查看；点开一条记录可回放全过程，支持暂停与拖动进度。"),
                    new Item(CHALLENGE_BOARD, ANIM_NONE, "我也行",
                            "回放中点「我也行」，用同一盘面开始挑战；更快通关即为挑战成功，可分享扫雷码。"),
                    new Item(LIST_BOARD, ANIM_NONE, "扫雷码",
                            "历史记录页可粘贴扫雷码导入对局或回放；结算页和历史条目可复制扫雷码分享。"),
                    new Item(CONTINUE_BOARD, ANIM_NONE, "继续上局",
                            "退出游戏后，主页「继续上局」会接着上次的进度继续。")
            },
            {
                    new Item(UNDO_BOARD, ANIM_UNDO, "踩雷悔棋",
                            "踩到地雷后可在结算页用 1 次悔棋回退踩雷那一手，继续本局；已用时间不返还。"),
                    new Item(SINGLE_FLAG, ANIM_NONE, "每日赠送",
                            "每天首次进入游戏赠送 1 次悔棋，跨多天也只加 1 次，次数可累计。"),
                    new Item(MODE_BOARD, ANIM_NONE, "通关奖励",
                            "通关按难度奖励悔棋次数：中级 +1、高级 +2，自定义按盘面大小与雷率计算（最多 +5）；初级不奖励。")
            }
    };

    private final Activity activity;
    private final GameAudio audio;
    private final GamePalette palette;
    private final Runnable tutorialAction;
    private final Dialog dialog;
    private final TextView[] tabs = new TextView[TAB_LABELS.length];
    private final ScrollView scroll;
    private final LinearLayout page;
    private int selected;
    private Runnable dismissListener;

    private static final class Item {
        final int[] diagram;
        final int anim;
        final String title, body;

        Item(int[] diagram, int anim, String title, String body) {
            this.diagram = diagram;
            this.anim = anim;
            this.title = title;
            this.body = body;
        }
    }

    static HelpDialog show(Activity activity, GameAudio audio, GamePalette palette, Runnable tutorialAction) {
        HelpDialog help = new HelpDialog(activity, audio, palette, tutorialAction);
        help.show();
        return help;
    }

    private HelpDialog(Activity activity, GameAudio audio, GamePalette palette, Runnable tutorialAction) {
        this.activity = activity;
        this.audio = audio;
        this.palette = palette;
        this.tutorialAction = tutorialAction;
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle("玩法说明");
        dialog.setCanceledOnTouchOutside(true);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int inset = dp(activity, 18);
        root.setPadding(inset, inset, inset, inset);
        root.setBackground(rounded(activity, palette.surface, palette.border, 24));

        TextView heading = text(activity, "玩法说明", 22, palette.text, true);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        root.addView(heading);

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (int i = 0; i < TAB_LABELS.length; i++) {
            final int tab = i;
            TextView tabView = chip(TAB_LABELS[i]);
            tabView.setOnClickListener(view -> {
                audio.play(GameAudio.Effect.BUTTON);
                select(tab);
            });
            tabs[i] = tabView;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1);
            if (i > 0) params.leftMargin = dp(activity, 6);
            tabRow.addView(tabView, params);
        }
        LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        tabParams.topMargin = dp(activity, 12);
        root.addView(tabRow, tabParams);

        scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page, new ScrollView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1);
        scrollParams.topMargin = dp(activity, 12);
        root.addView(scroll, scrollParams);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        Button close = dialogButton("知道了", false, () -> {
            audio.play(GameAudio.Effect.BUTTON);
            dialog.dismiss();
        });
        Button tutorial = dialogButton("新手教程", true, () -> {
            audio.play(GameAudio.Effect.BUTTON);
            dialog.dismiss();
            if (tutorialAction != null) tutorialAction.run();
        });
        actions.addView(close, new LinearLayout.LayoutParams(0, dp(activity, 48), 1));
        LinearLayout.LayoutParams tutorialParams = new LinearLayout.LayoutParams(0, dp(activity, 48), 1);
        tutorialParams.leftMargin = dp(activity, 10);
        actions.addView(tutorial, tutorialParams);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        actionsParams.topMargin = dp(activity, 14);
        root.addView(actions, actionsParams);

        dialog.setContentView(root);
        select(0);
    }

    private void show() {
        dialog.setOnDismissListener(ignored -> {
            if (dismissListener != null) dismissListener.run();
        });
        dialog.show();
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.66f);
        View content = activity.findViewById(android.R.id.content);
        int windowWidth = content.getWidth();
        if (windowWidth == 0) windowWidth = activity.getResources().getDisplayMetrics().widthPixels;
        int windowHeight = content.getHeight();
        if (windowHeight == 0) windowHeight = activity.getResources().getDisplayMetrics().heightPixels;
        window.setLayout(Math.min(Math.max(1, windowWidth - dp(activity, 32)), dp(activity, 388)),
                Math.round(windowHeight * .72f));
    }

    void dismiss() {
        dialog.dismiss();
    }

    boolean isShowing() {
        return dialog.isShowing();
    }

    void setOnDismissListener(Runnable listener) {
        dismissListener = listener;
    }

    private void select(int tab) {
        selected = tab;
        for (int i = 0; i < tabs.length; i++) {
            boolean active = i == selected;
            tabs[i].setTextColor(active ? palette.primaryText : palette.text);
            tabs[i].setBackground(rounded(activity, active ? palette.primaryFill : palette.panel,
                    active ? 0 : palette.border, 12));
        }
        buildPage();
        scroll.scrollTo(0, 0);
    }

    private void buildPage() {
        page.removeAllViews();
        Item[] items = PAGES[selected];
        for (int i = 0; i < items.length; i++) {
            Item item = items[i];
            boolean wide = item.anim == ANIM_RULES;
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(wide ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            row.setGravity(wide ? Gravity.NO_GRAVITY : Gravity.TOP);
            row.setBackground(rounded(activity, palette.panel, palette.border, 16));
            int padding = dp(activity, 12);
            row.setPadding(padding, padding, padding, padding);

            DiagramView diagram = new DiagramView(activity, item, i);
            if (wide) {
                row.addView(diagram, new LinearLayout.LayoutParams(MATCH_PARENT, dp(activity, 260)));
            } else {
                LinearLayout.LayoutParams diagramParams = new LinearLayout.LayoutParams(dp(activity, 84), dp(activity, 84));
                diagramParams.rightMargin = dp(activity, 12);
                row.addView(diagram, diagramParams);
            }

            LinearLayout column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            column.addView(text(activity, item.title, 16, palette.text, true));
            TextView body = text(activity, item.body, 15, palette.muted, false);
            body.setLineSpacing(0, 1.2f);
            body.setPadding(0, dp(activity, 4), 0, 0);
            column.addView(body);
            if (wide) {
                LinearLayout.LayoutParams columnParams = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
                columnParams.topMargin = dp(activity, 12);
                row.addView(column, columnParams);
            } else {
                row.addView(column, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
            }

            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
            if (page.getChildCount() > 0) rowParams.topMargin = dp(activity, 10);
            page.addView(row, rowParams);
        }
    }

    private Button dialogButton(String label, boolean primary, Runnable action) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextSize(16);
        button.setTypeface(MEDIUM);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(0, 0, 0, 0);
        button.setStateListAnimator(null);
        button.setSoundEffectsEnabled(false);
        button.setTextColor(primary ? palette.primaryText : palette.text);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[] {android.R.attr.state_pressed},
                rounded(activity, primary ? palette.primaryPressed : palette.pressedPanel,
                        primary ? 0 : palette.border, 14));
        background.addState(new int[] {android.R.attr.state_focused},
                rounded(activity, primary ? palette.primaryFill : palette.panel,
                        primary ? palette.highlight : palette.accent, 14));
        background.addState(new int[0], rounded(activity, primary ? palette.primaryFill : palette.panel,
                primary ? 0 : palette.border, 14));
        button.setBackground(background);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private TextView chip(String label) {
        TextView view = text(activity, label, 15, palette.text, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
        view.setMinHeight(dp(activity, 36));
        view.setClickable(true);
        view.setFocusable(true);
        view.setSoundEffectsEnabled(false);
        return view;
    }

    private final class DiagramView extends View {
        private final int[] layout;
        private final int anim;
        private final long phaseOffset;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path flagPath = new Path();
        private final RectF arcBounds = new RectF();

        DiagramView(Context context, Item item, int index) {
            super(context);
            layout = item.diagram;
            anim = item.anim;
            phaseOffset = index * 640L;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            float width = getWidth(), height = getHeight();
            if (anim == ANIM_NONE || !animationsEnabled()) {
                drawStatic(canvas, width, height);
                return;
            }
            float t = (SystemClock.uptimeMillis() + phaseOffset) % cycleMillis();
            switch (anim) {
                case ANIM_REVEAL: drawRevealFrame(canvas, width, height, t); break;
                case ANIM_LONG_PRESS: drawLongPressFrame(canvas, width, height, t); break;
                case ANIM_FLAG_MODE: drawFlagModeFrame(canvas, width, height, t); break;
                case ANIM_UNDO: drawUndoFrame(canvas, width, height, t); break;
                case ANIM_REPLAY: drawReplayFrame(canvas, width, height, t); break;
                case ANIM_RULES: drawRulesFrame(canvas, width, height, t); break;
            }
            if (isShown() && getWindowVisibility() == VISIBLE) postInvalidateOnAnimation();
        }

        private int cycleMillis() {
            switch (anim) {
                case ANIM_REVEAL: return 3000;
                case ANIM_LONG_PRESS: return 3400;
                case ANIM_FLAG_MODE: return 4000;
                case ANIM_UNDO: return 3400;
                case ANIM_REPLAY: return 2800;
                case ANIM_RULES: return 6400;
                default: return 3000;
            }
        }

        private boolean animationsEnabled() {
            return Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
        }

        private float cellX(int index, float cell) { return (index % 3 + .5f) * cell; }
        private float cellY(int index, float cell) { return (index / 3 + .5f) * cell; }

        private void drawStatic(Canvas canvas, float width, float height) {
            if (layout.length == 1 && layout[0] == LIST) {
                drawList(canvas, width, height, .55f);
                return;
            }
            boolean center = anim == ANIM_RULES;
            if (center) {
                canvas.save();
                float board = Math.min(width, height);
                canvas.translate((width - board) / 2f, (height - board) / 2f);
                width = board;
                height = board;
            }
            float cell = Math.min(width, height) / 3f, tile = cell * .84f;
            for (int i = 0; i < layout.length; i++) {
                int value = layout[i];
                float cx = cellX(i, cell), cy = cellY(i, cell);
                if (value == MINE) {
                    drawTile(canvas, cx, cy, tile, 1, 0, 1);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(palette.hitMine);
                    float half = tile / 2, radius = tile * .22f;
                    canvas.drawRoundRect(cx - half, cy - half, cx + half, cy + half, radius, radius, paint);
                    drawMine(canvas, cx, cy, tile, 1);
                    continue;
                }
                boolean open = value >= 0;
                drawTile(canvas, cx, cy, tile, open ? 1 : 0, 0, 1);
                if (value > 0) drawNumber(canvas, cx, cy, tile, value, 1, 1);
                else if (value == FLAG) drawFlag(canvas, cx, cy, tile, 1, 1, 0);
            }
            if (center) canvas.restore();
        }

        private void drawRulesFrame(Canvas canvas, float width, float height, float t) {
            float board = Math.min(width, height);
            float cell = board / 3f, tile = cell * .84f;
            float fade = clamp01(t < 150 ? t / 150f : t > 5900 ? 1 - (t - 5900) / 500f : 1f);
            canvas.save();
            canvas.translate((width - board) / 2f, (height - board) / 2f);
            for (int i = 0; i < 9; i++) {
                if (i == 4) continue;
                float cx = cellX(i, cell), cy = cellY(i, cell);
                int order = i < 4 ? i : i - 1;
                float glow = easeOut(seg(t, 1050 + order * 35, 1230 + order * 35))
                        * clamp01(1 - seg(t, 2250, 2550));
                if (i == 0 || i == 8) {
                    int k = i == 0 ? 0 : 1;
                    float mineShow = easeOut(seg(t, 1350 + k * 120, 1650 + k * 120));
                    float flagShow = easeOut(seg(t, 2400 + k * 120, 2750 + k * 120));
                    float red = mineShow * (1 - flagShow);
                    if (red > 0) {
                        float half = tile / 2, radius = tile * .22f;
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(withAlpha(GamePalette.mix(palette.swatch, palette.hitMine, red), fade));
                        canvas.drawRoundRect(cx - half, cy - half, cx + half, cy + half, radius, radius, paint);
                    }
                    if (red < 1) drawTile(canvas, cx, cy, tile, 0, 0, fade * (1 - red));
                    drawMine(canvas, cx, cy, tile, mineShow * (1 - flagShow) * fade);
                    if (flagShow > 0)
                        drawFlag(canvas, cx, cy, tile, flagShow * fade, .35f + .65f * flagShow, -tile * .45f * (1 - flagShow));
                } else {
                    int safeOrder = -1, value = 0;
                    for (int k = 0; k < BASIC_SAFE.length; k++) {
                        if (BASIC_SAFE[k] == i) {
                            safeOrder = k;
                            value = BASIC_VALUES[k];
                        }
                    }
                    float open = safeOrder < 0 ? 0 : easeOut(seg(t, 3050 + safeOrder * 130, 3300 + safeOrder * 130));
                    drawTile(canvas, cx, cy, tile, open, 0, fade);
                    if (value > 0 && open > 0)
                        drawNumber(canvas, cx, cy, tile, value, open * fade, .7f + .3f * open);
                }
                if (glow > 0) drawOutline(canvas, cx, cy, tile, palette.accent, glow * .8f * fade);
            }
            float cx = cellX(4, cell), cy = cellY(4, cell);
            float sink = pressSink(t, 380, 700);
            float open = easeOut(seg(t, 700, 950));
            drawTile(canvas, cx, cy, tile, open, sink, fade);
            if (open > 0) drawNumber(canvas, cx, cy, tile, 2, open * fade, .7f + .3f * open);
            float ring = seg(t, 700, 860);
            if (ring > 0 && ring < 1) drawTapRing(canvas, cx, cy, tile, ring, fade);
            float done = easeOut(seg(t, 4250, 4600));
            if (done > 0) {
                float pad = cell * .04f;
                float left = cell * .5f - tile * .5f - pad;
                float right = cell * 2.5f + tile * .5f + pad;
                float pulse = .55f + .45f * (float) Math.sin((t - 4250) / 300f * Math.PI * 2);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(2f, tile * .07f));
                paint.setColor(withAlpha(palette.accent, done * pulse * fade));
                canvas.drawRoundRect(left, left, right, right, cell * .18f, cell * .18f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            canvas.restore();
        }

        private void drawOutline(Canvas canvas, float cx, float cy, float tile, int color, float alpha) {
            if (alpha <= 0) return;
            float half = tile / 2;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, tile * .06f));
            paint.setColor(withAlpha(color, alpha));
            canvas.drawRoundRect(cx - half, cy - half, cx + half, cy + half, tile * .22f, tile * .22f, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawRevealFrame(Canvas canvas, float width, float height, float t) {
            float cell = Math.min(width, height) / 3f, tile = cell * .84f;
            float fade = clamp01(t < 120 ? t / 120f : t > 2500 ? 1 - (t - 2500) / 500f : 1f);
            for (int i = 0; i < 9; i++) {
                if (i == 4) continue;
                float cx = cellX(i, cell), cy = cellY(i, cell);
                drawTile(canvas, cx, cy, tile, 0, 0, fade);
                if (i == 0 || i == 8) {
                    float drop = easeOut(seg(t, 100, 400));
                    if (drop > 0) drawFlag(canvas, cx, cy, tile, drop * fade, .35f + .65f * drop, -tile * .45f * (1 - drop));
                }
            }
            float cx = cellX(4, cell), cy = cellY(4, cell);
            float sink = pressSink(t, 500, 850);
            float open = easeOut(seg(t, 850, 1100));
            drawTile(canvas, cx, cy, tile, open, sink, fade);
            if (open > 0) drawNumber(canvas, cx, cy, tile, 2, open * fade, .7f + .3f * open);
            float ring = seg(t, 850, 1000);
            if (ring > 0 && ring < 1) drawTapRing(canvas, cx, cy, tile, ring, fade);
        }

        private void drawLongPressFrame(Canvas canvas, float width, float height, float t) {
            float cell = Math.min(width, height) / 3f, tile = cell * .84f;
            float fade = clamp01(t > 2800 ? 1 - (t - 2800) / 600f : 1f);
            for (int i = 0; i < 9; i++) {
                if (i == 4) continue;
                drawTile(canvas, cellX(i, cell), cellY(i, cell), tile, 0, 0, fade);
            }
            float cx = cellX(4, cell), cy = cellY(4, cell);
            float sink = pressSink(t, 200, 1150);
            drawTile(canvas, cx, cy, tile, 0, sink, fade);
            float hold = seg(t, 300, 900);
            if (hold > 0 && hold < 1) drawHoldRing(canvas, cx, cy + tile * .05f * sink, tile, hold, fade);
            float flag = easeOut(seg(t, 900, 1150));
            if (flag > 0) drawFlag(canvas, cx, cy, tile, flag * fade, .35f + .65f * flag, -tile * .5f * (1 - flag));
        }

        private void drawFlagModeFrame(Canvas canvas, float width, float height, float t) {
            float cell = Math.min(width, height) / 3f, tile = cell * .84f;
            float fade = clamp01(t > 3500 ? 1 - (t - 3500) / 500f : 1f);
            for (int i = 0; i < 9; i++) {
                if (i == 4) continue;
                float cx = cellX(i, cell), cy = cellY(i, cell);
                if (i == 1 || i == 3) {
                    drawTile(canvas, cx, cy, tile, 0, 0, fade);
                    float flag = easeOut(seg(t, 650, 1000));
                    if (flag > 0) drawFlag(canvas, cx, cy, tile, flag * fade, .35f + .65f * flag, -tile * .45f * (1 - flag));
                } else {
                    int order = -1;
                    for (int k = 0; k < FLAG_MODE_REVEALS.length; k++)
                        if (FLAG_MODE_REVEALS[k] == i) order = k;
                    float open = order < 0 ? 0 : easeOut(seg(t, 1850 + order * 80, 2050 + order * 80));
                    drawTile(canvas, cx, cy, tile, open, 0, fade);
                }
            }
            float cx = cellX(4, cell), cy = cellY(4, cell);
            float sink = Math.max(pressSink(t, 400, 580), pressSink(t, 1500, 1700));
            drawTile(canvas, cx, cy, tile, 1, sink, fade);
            drawNumber(canvas, cx, cy, tile, 2, fade, 1);
            float firstRing = seg(t, 420, 580), secondRing = seg(t, 1520, 1720);
            if (firstRing > 0 && firstRing < 1) drawTapRing(canvas, cx, cy, tile, firstRing, fade);
            if (secondRing > 0 && secondRing < 1) {
                drawTapRing(canvas, cx, cy, tile, Math.max(0, secondRing - .25f), fade);
                drawTapRing(canvas, cx, cy, tile, secondRing, fade);
            }
        }

        private void drawUndoFrame(Canvas canvas, float width, float height, float t) {
            float cell = Math.min(width, height) / 3f, tile = cell * .84f;
            for (int i = 0; i < 9; i++) {
                if (i == 4) continue;
                boolean open = i == 1 || i == 3 || i == 5 || i == 7;
                drawTile(canvas, cellX(i, cell), cellY(i, cell), tile, open ? 1 : 0, 0, 1);
            }
            float cx = cellX(4, cell), cy = cellY(4, cell);
            float sink = pressSink(t, 380, 620);
            float hit = easeOut(seg(t, 620, 900));
            float undo = easeOut(seg(t, 2000, 2350));
            float mineAmount = hit * (1 - undo);
            float half = tile / 2 * (1 - .07f * sink);
            float drawCy = cy + tile * .05f * sink;
            float radius = tile * .22f;
            int fill = GamePalette.mix(palette.swatch, palette.hitMine, mineAmount);
            if (sink > 0) fill = GamePalette.mix(fill, palette.accent, .19f * sink);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill);
            canvas.drawRoundRect(cx - half, drawCy - half, cx + half, drawCy + half, radius, radius, paint);
            if (mineAmount < 1) {
                int border = sink > 0 ? GamePalette.mix(palette.border, palette.accent, .58f * sink) : palette.border;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, tile * .04f));
                paint.setColor(withAlpha(border, (1 - mineAmount) * .9f));
                canvas.drawRoundRect(cx - half, drawCy - half, cx + half, drawCy + half, radius, radius, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            if (mineAmount > 0) drawMine(canvas, cx, drawCy, tile, mineAmount);
            float ring = seg(t, 500, 660);
            if (ring > 0 && ring < 1) drawTapRing(canvas, cx, cy, tile, ring, 1);
            float burst = seg(t, 620, 1150);
            if (burst > 0 && burst < 1) drawBurst(canvas, cx, cy, tile, burst);
            float undoRing = seg(t, 2000, 2400);
            if (undoRing > 0 && undoRing < 1) drawUndoRing(canvas, cx, cy, tile, undoRing);
        }

        private void drawReplayFrame(Canvas canvas, float width, float height, float t) {
            drawList(canvas, width, height, Math.min(1f, t / 2200f));
        }

        private void drawTile(Canvas canvas, float cx, float cy, float tile, float open, float sink, float alpha) {
            if (alpha <= 0) return;
            open = clamp01(open);
            sink = clamp01(sink);
            float half = tile / 2 * (1 - .07f * sink);
            float drawCy = cy + tile * .05f * sink;
            float radius = tile * .22f;
            int fill = GamePalette.mix(palette.swatch, palette.revealed, open);
            if (sink > 0) fill = GamePalette.mix(fill, palette.accent, .19f * sink);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(fill, alpha));
            canvas.drawRoundRect(cx - half, drawCy - half, cx + half, drawCy + half, radius, radius, paint);
            if (open < 1) {
                int border = sink > 0 ? GamePalette.mix(palette.border, palette.accent, .58f * sink) : palette.border;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, tile * .04f));
                paint.setColor(withAlpha(border, alpha * (1 - open) * .9f));
                canvas.drawRoundRect(cx - half, drawCy - half, cx + half, drawCy + half, radius, radius, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }

        private void drawNumber(Canvas canvas, float cx, float cy, float tile, int value, float alpha, float scale) {
            if (alpha <= 0) return;
            paint.setColor(withAlpha(palette.numbers[value], alpha));
            paint.setTypeface(MEDIUM);
            paint.setTextSize(tile * .52f);
            paint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics metrics = paint.getFontMetrics();
            float baseline = -(metrics.ascent + metrics.descent) / 2f;
            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(scale, scale);
            canvas.drawText(Integer.toString(value), 0, baseline, paint);
            canvas.restore();
            paint.setTextAlign(Paint.Align.LEFT);
        }

        private void drawFlag(Canvas canvas, float cx, float cy, float tile, float alpha, float scale, float drop) {
            if (alpha <= 0) return;
            canvas.save();
            canvas.translate(cx, cy + drop);
            canvas.scale(scale, scale);
            float w = tile * .30f, h = tile * .34f;
            float poleX = -w * .45f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(palette.accent, alpha));
            paint.setStrokeWidth(tile * .075f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(poleX, -h, poleX, h, paint);
            flagPath.reset();
            flagPath.moveTo(poleX, -h);
            flagPath.lineTo(poleX + w * 1.25f, -h * .48f);
            flagPath.lineTo(poleX, 0);
            flagPath.close();
            canvas.drawPath(flagPath, paint);
            canvas.drawLine(-w * 1.15f, h, w * .25f, h, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
            canvas.restore();
        }

        private void drawMine(Canvas canvas, float cx, float cy, float tile, float alpha) {
            if (alpha <= 0) return;
            float r = tile * .26f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(palette.shadow, alpha));
            canvas.drawCircle(cx, cy, r, paint);
            paint.setStrokeWidth(tile * .06f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 8; i++) {
                double angle = Math.PI / 4 * i;
                float dx = (float) Math.cos(angle), dy = (float) Math.sin(angle);
                canvas.drawLine(cx + dx * r * .8f, cy + dy * r * .8f,
                        cx + dx * r * 1.45f, cy + dy * r * 1.45f, paint);
            }
            paint.setColor(withAlpha(palette.surface, alpha));
            canvas.drawCircle(cx - r * .28f, cy - r * .28f, r * .22f, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        }

        private void drawTapRing(Canvas canvas, float cx, float cy, float tile, float amount, float alpha) {
            float radius = tile * (.34f + .30f * easeOut(amount));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, tile * .055f));
            paint.setColor(withAlpha(palette.accent, (1 - amount) * .65f * alpha));
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawHoldRing(Canvas canvas, float cx, float cy, float tile, float amount, float alpha) {
            float radius = tile * .64f;
            arcBounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, tile * .06f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(withAlpha(palette.accent, .9f * alpha));
            canvas.drawArc(arcBounds, -90, 360 * amount, false, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawBurst(Canvas canvas, float cx, float cy, float tile, float amount) {
            float radius = tile * (.35f + .55f * easeOut(amount));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, tile * .08f * (1 - amount)));
            paint.setColor(withAlpha(palette.danger, (1 - amount) * .85f));
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawUndoRing(Canvas canvas, float cx, float cy, float tile, float amount) {
            float radius = tile * (.9f - .5f * easeOut(amount));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, tile * .055f));
            paint.setColor(withAlpha(palette.accent, (float) Math.sin(amount * Math.PI) * .85f));
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawList(Canvas canvas, float width, float height, float progress) {
            float padX = width * .08f;
            float barHeight = height * .17f;
            float gap = height * .11f;
            float y = (height - (barHeight * 3 + gap * 2)) / 2f;
            float stroke = Math.max(1f, height * .012f);
            for (int i = 0; i < 3; i++) {
                float l = padX, r = width - padX;
                boolean first = i == 0;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(first ? palette.primaryFill : palette.swatch);
                canvas.drawRoundRect(l, y, r, y + barHeight, barHeight / 2, barHeight / 2, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(stroke);
                paint.setColor(first ? palette.primaryFill : palette.border);
                canvas.drawRoundRect(l, y, r, y + barHeight, barHeight / 2, barHeight / 2, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(first ? palette.primaryText : palette.muted);
                canvas.drawCircle(l + barHeight * .55f, y + barHeight / 2, barHeight * .15f, paint);
                float lineLeft = l + barHeight * .95f;
                float lineRight = r - barHeight * .55f;
                float lineHeight = barHeight * .18f;
                float head = first
                        ? lineLeft + (lineRight - lineLeft) * (.15f + .85f * clamp01(progress))
                        : lineLeft + (lineRight - lineLeft) * (.38f + i * .08f);
                canvas.drawRoundRect(lineLeft, y + barHeight / 2 - lineHeight / 2,
                        head, y + barHeight / 2 + lineHeight / 2, lineHeight / 2, lineHeight / 2, paint);
                if (first) {
                    float radius = barHeight * .2f;
                    canvas.drawCircle(head, y + barHeight / 2, radius, paint);
                }
                y += barHeight + gap;
            }
        }
    }

    private static float clamp01(float value) {
        return Math.max(0, Math.min(1, value));
    }

    private static float seg(float t, float start, float end) {
        if (t <= start) return 0;
        if (t >= end) return 1;
        return (t - start) / (end - start);
    }

    private static float easeOut(float p) {
        return 1 - (1 - p) * (1 - p);
    }

    private static float pressSink(float t, float pressStart, float releaseAt) {
        if (t < pressStart) return 0;
        if (t < pressStart + 110) return (t - pressStart) / 110f;
        if (t < releaseAt) return 1;
        if (t < releaseAt + 140) return 1 - (t - releaseAt) / 140f;
        return 0;
    }

    private static int withAlpha(int color, float alpha) {
        int value = Math.round(255 * clamp01(alpha));
        return (value << 24) | (color & 0x00ffffff);
    }
}
