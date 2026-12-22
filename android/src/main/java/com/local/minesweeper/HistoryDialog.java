package com.local.minesweeper;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static com.local.minesweeper.GameDialog.MEDIUM;
import static com.local.minesweeper.GameDialog.dp;
import static com.local.minesweeper.GameDialog.rounded;
import static com.local.minesweeper.GameDialog.text;

final class HistoryDialog {
    interface Source {
        List<GameRecord> load(int tab);
    }

    interface OnOpen {
        void open(GameRecord record);
    }

    interface OnImport {
        void receive(GameRecord record);
    }

    private static final SimpleDateFormat DATE = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
    private static final String[] TOP_LABELS = { "最近", "经典", "无猜" };
    private static final String[] SUB_LABELS = { "初级", "中级", "高级", "自定义" };

    private final Activity activity;
    private final GameAudio audio;
    private final GamePalette palette;
    private final Executor executor;
    private final Source source;
    private final OnOpen onOpen;
    private final OnImport onImport;
    private final Dialog dialog;
    private final LinearLayout list;
    private final TextView[] topTabs = new TextView[TOP_LABELS.length];
    private final TextView[] subTabs = new TextView[SUB_LABELS.length];
    private HorizontalScrollView subScroll;
    private EditText input;
    private int topSelected, subSelected;
    private int loadGeneration;
    private Runnable dismissListener;

    static HistoryDialog show(Activity activity, GameAudio audio, GamePalette palette, Executor executor,
                              Source source, OnOpen onOpen, OnImport onImport) {
        HistoryDialog history = new HistoryDialog(activity, audio, palette, executor, source, onOpen, onImport);
        history.show();
        return history;
    }

    private HistoryDialog(Activity activity, GameAudio audio, GamePalette palette, Executor executor,
                          Source source, OnOpen onOpen, OnImport onImport) {
        this.activity = activity;
        this.audio = audio;
        this.palette = palette;
        this.executor = executor;
        this.source = source;
        this.onOpen = onOpen;
        this.onImport = onImport;
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(palette.background);
        int horizontal = dp(activity, 16);
        root.setPadding(horizontal, dp(activity, 28), horizontal, dp(activity, 16));

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(activity, "历史记录", 22, palette.text, true);
        header.addView(title, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        TextView close = chip("关闭", false);
        close.setOnClickListener(view -> {
            audio.play(GameAudio.Effect.BUTTON);
            dismiss();
        });
        header.addView(close);
        root.addView(header);

        LinearLayout importRow = new LinearLayout(activity);
        importRow.setGravity(Gravity.CENTER_VERTICAL);
        input = new EditText(activity);
        input.setHint("粘贴扫雷码");
        input.setTextColor(palette.text);
        input.setHintTextColor(palette.muted);
        input.setTextSize(13);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setMaxLines(3);
        input.setMinHeight(dp(activity, 44));
        input.setBackground(rounded(activity, palette.panel, palette.border, 12));
        int inset = dp(activity, 10);
        input.setPadding(inset, inset, inset, inset);
        importRow.addView(input, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        TextView confirm = chip("确认", true);
        confirm.setOnClickListener(view -> submitCode());
        LinearLayout.LayoutParams confirmParams = new LinearLayout.LayoutParams(dp(activity, 62), dp(activity, 44));
        confirmParams.leftMargin = dp(activity, 8);
        importRow.addView(confirm, confirmParams);
        LinearLayout.LayoutParams importParams = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        importParams.topMargin = dp(activity, 12);
        root.addView(importRow, importParams);

        HorizontalScrollView tabScroll = new HorizontalScrollView(activity);
        tabScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < topTabs.length; i++) {
            final int tab = i;
            TextView tabView = chip(TOP_LABELS[i], false);
            tabView.setOnClickListener(view -> {
                audio.play(GameAudio.Effect.BUTTON);
                selectTop(tab);
            });
            topTabs[i] = tabView;
            LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
            if (i > 0) tabParams.leftMargin = dp(activity, 6);
            tabRow.addView(tabView, tabParams);
        }
        tabScroll.addView(tabRow);
        LinearLayout.LayoutParams tabScrollParams = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        tabScrollParams.topMargin = dp(activity, 12);
        root.addView(tabScroll, tabScrollParams);

        subScroll = new HorizontalScrollView(activity);
        subScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout subRow = new LinearLayout(activity);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < subTabs.length; i++) {
            final int sub = i;
            TextView subView = chip(SUB_LABELS[i], false);
            subView.setOnClickListener(view -> {
                audio.play(GameAudio.Effect.BUTTON);
                selectSub(sub);
            });
            subTabs[i] = subView;
            LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
            if (i > 0) subParams.leftMargin = dp(activity, 6);
            subRow.addView(subView, subParams);
        }
        subScroll.addView(subRow);
        LinearLayout.LayoutParams subScrollParams = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        subScrollParams.topMargin = dp(activity, 6);
        root.addView(subScroll, subScrollParams);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new ScrollView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1);
        scrollParams.topMargin = dp(activity, 12);
        root.addView(scroll, scrollParams);

        dialog.setContentView(root);
    }

    private void show() {
        dialog.setOnDismissListener(ignored -> {
            if (dismissListener != null) dismissListener.run();
        });
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(palette.background));
            window.setLayout(MATCH_PARENT, MATCH_PARENT);
        }
        selectTop(0);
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

    private void submitCode() {
        String value = input.getText().toString();
        if (value.trim().isEmpty()) {
            input.setError("请输入扫雷码");
            return;
        }
        GameRecord record;
        try {
            record = GameRecord.decodeCode(value);
        } catch (GameRecord.IncompleteCodeException error) {
            input.setError("扫雷码不完整");
            return;
        } catch (IOException | RuntimeException error) {
            input.setError("扫雷码无效");
            return;
        }
        audio.play(GameAudio.Effect.BUTTON);
        dialog.dismiss();
        onImport.receive(record);
    }

    private void selectTop(int top) {
        topSelected = top;
        for (int i = 0; i < topTabs.length; i++) styleChip(topTabs[i], i == topSelected);
        boolean showSub = topSelected != 0;
        subScroll.setVisibility(showSub ? View.VISIBLE : View.GONE);
        if (showSub) for (int i = 0; i < subTabs.length; i++) styleChip(subTabs[i], i == subSelected);
        load();
    }

    private void selectSub(int sub) {
        subSelected = sub;
        for (int i = 0; i < subTabs.length; i++) styleChip(subTabs[i], i == subSelected);
        load();
    }

    private void load() {
        int tab = RecordStore.TAB_RECENT;
        if (topSelected == 1) tab = RecordStore.TAB_CLASSIC_BEGINNER + subSelected;
        else if (topSelected == 2) tab = RecordStore.TAB_NOGUESS_BEGINNER + subSelected;
        final int target = tab;
        int generation = ++loadGeneration;
        showMessage("加载中…");
        executor.execute(() -> {
            ArrayList<GameRecord> data;
            try {
                List<GameRecord> loaded = source.load(target);
                data = loaded == null ? new ArrayList<>() : new ArrayList<>(loaded);
            } catch (RuntimeException error) {
                data = new ArrayList<>();
            }
            final ArrayList<GameRecord> result = data;
            activity.runOnUiThread(() -> {
                if (generation != loadGeneration || !dialog.isShowing()) return;
                render(result);
            });
        });
    }

    private void render(List<GameRecord> records) {
        list.removeAllViews();
        if (records.isEmpty()) {
            TextView empty = text(activity, "没有符合条件的记录", 15, palette.muted, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(activity, 36), 0, dp(activity, 36));
            list.addView(empty, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
            return;
        }
        boolean ranked = topSelected != 0;
        for (int i = 0; i < records.size(); i++) addRow(records.get(i), ranked ? i + 1 : 0);
    }

    private void addRow(GameRecord record, int rank) {
        int stateColor = record.state == Minefield.WON ? palette.decor
                : record.state == Minefield.LOST ? palette.danger : palette.accent;
        String stateText = record.state == Minefield.WON ? "胜利"
                : record.state == Minefield.LOST ? "失败" : "进行中";
        String modeText;
        int modeColor;
        if (record.preset == 3) {
            modeText = "自定义";
            modeColor = palette.accent;
        } else if (record.noGuess) {
            modeText = "无猜";
            modeColor = palette.decor;
        } else {
            modeText = "经典";
            modeColor = palette.secondary;
        }
        String levelText = record.preset >= 0 && record.preset < 3
                ? GameView.LEVELS[record.preset]
                : record.columns + "×" + record.rows + " · " + RecordStore.recordRate(record) + "%";

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rounded(activity, palette.panel, stateColor, 14));
        row.setPadding(dp(activity, 8), dp(activity, 9), dp(activity, 8), dp(activity, 9));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(view -> {
            audio.play(GameAudio.Effect.BUTTON);
            dialog.dismiss();
            onOpen.open(record);
        });

        if (rank > 0) addRankBadge(row, rank);

        View bar = new View(activity);
        bar.setBackground(rounded(activity, stateColor, 0, 3));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(dp(activity, 5), dp(activity, 46));
        barParams.rightMargin = dp(activity, 10);
        row.addView(bar, barParams);

        LinearLayout info = new LinearLayout(activity);
        info.setOrientation(LinearLayout.VERTICAL);
        row.addView(info, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));

        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView mode = text(activity, modeText, 12, modeColor, true);
        top.addView(mode);
        TextView level = text(activity, levelText, 14, palette.text, true);
        level.setPadding(dp(activity, 8), 0, 0, 0);
        top.addView(level);
        info.addView(top);

        TextView detail = text(activity, "用时 " + GameView.timeText(record.elapsed)
                + " · 悔棋 " + record.undoCount + " 次", 13, palette.text, false);
        detail.setPadding(0, dp(activity, 3), 0, 0);
        info.addView(detail);

        TextView meta = text(activity, stateText + " · " + DATE.format(new Date(record.created)),
                12, stateColor, false);
        meta.setPadding(0, dp(activity, 2), 0, 0);
        info.addView(meta);

        TextView copy = text(activity, "扫雷码", 13, palette.primaryText, true);
        copy.setGravity(Gravity.CENTER);
        copy.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
        copy.setBackground(rounded(activity, palette.primaryFill, 0, 12));
        copy.setClickable(true);
        copy.setFocusable(true);
        copy.setOnClickListener(view -> {
            audio.play(GameAudio.Effect.BUTTON);
            copyCode(activity, record);
        });
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
        copyParams.leftMargin = dp(activity, 10);
        row.addView(copy, copyParams);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        if (list.getChildCount() > 0) rowParams.topMargin = dp(activity, 8);
        list.addView(row, rowParams);
    }

    private void addRankBadge(LinearLayout row, int rank) {
        int size = rank == 1 ? 30 : rank <= 3 ? 27 : 20;
        int color = rank == 1 ? palette.primaryText : rank <= 3 ? palette.text : palette.muted;
        TextView badge = text(activity, String.valueOf(rank), rank <= 3 ? 15 : 12, color, true);
        badge.setGravity(Gravity.CENTER);
        badge.setIncludeFontPadding(false);
        if (rank <= 3) {
            int fill = rank == 1 ? palette.primaryFill : palette.panel;
            int border = rank == 1 ? 0 : rank == 2 ? palette.accent : palette.decor;
            badge.setBackground(rounded(activity, fill, border, 16));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(activity, size), dp(activity, size));
        params.rightMargin = dp(activity, rank <= 3 ? 8 : 4);
        row.addView(badge, params);
    }

    private void showMessage(String message) {
        list.removeAllViews();
        TextView loading = text(activity, message, 15, palette.muted, false);
        loading.setGravity(Gravity.CENTER);
        loading.setPadding(0, dp(activity, 36), 0, dp(activity, 36));
        list.addView(loading, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
    }

    private TextView chip(String label, boolean primary) {
        TextView view = text(activity, label, 14, palette.text, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
        view.setMinHeight(dp(activity, 36));
        view.setClickable(true);
        view.setFocusable(true);
        view.setSoundEffectsEnabled(false);
        styleChip(view, primary);
        return view;
    }

    private void styleChip(TextView view, boolean selected) {
        view.setTextColor(selected ? palette.primaryText : palette.text);
        view.setBackground(rounded(activity, selected ? palette.primaryFill : palette.panel,
                selected ? 0 : palette.border, 12));
        view.setTypeface(MEDIUM);
    }

    static void copyCode(Activity activity, GameRecord record) {
        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        String code = record.code();
        if (code.length() > 200_000) {
            Toast.makeText(activity, "扫雷码过长，无法复制", Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("扫雷码", code));
        Toast.makeText(activity, "扫雷码已复制", Toast.LENGTH_SHORT).show();
    }

}
