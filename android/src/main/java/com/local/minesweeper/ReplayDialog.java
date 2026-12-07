package com.local.minesweeper;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static com.local.minesweeper.GameDialog.MEDIUM;
import static com.local.minesweeper.GameDialog.dp;
import static com.local.minesweeper.GameDialog.rounded;
import static com.local.minesweeper.GameDialog.text;

final class ReplayDialog {
    interface OnPlay {
        void play(GameRecord record);
    }

    private static final SimpleDateFormat DATE = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());

    static GameDialog show(Activity activity, GameAudio audio, GamePalette palette, List<GameRecord> records,
                           OnPlay onPlay) {
        GameDialog dialog = new GameDialog(activity, audio, palette, "回放");
        LinearLayout form = new LinearLayout(activity);
        form.setGravity(Gravity.CENTER_VERTICAL);
        form.setFocusableInTouchMode(true);
        EditText input = new EditText(activity);
        input.setHint("粘贴扫雷码");
        input.setTextColor(palette.text);
        input.setHintTextColor(palette.muted);
        input.setTextSize(13);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setMaxLines(4);
        input.setMinHeight(dp(activity, 48));
        input.setBackground(rounded(activity, palette.panel, palette.border, 12));
        int inset = dp(activity, 10);
        input.setPadding(inset, inset, inset, inset);
        form.addView(input, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        Button confirm = dialog.addButton(form, "确认", true, () -> {
            String code = input.getText().toString();
            if (code.trim().isEmpty()) {
                input.setError("请输入扫雷码");
                return;
            }
            GameRecord record;
            try {
                record = GameRecord.decodeCode(code);
            } catch (GameRecord.IncompleteCodeException error) {
                input.setError("扫雷码不完整");
                return;
            } catch (IOException | RuntimeException error) {
                input.setError("扫雷码无效");
                return;
            }
            onPlay.play(record);
        });
        LinearLayout.LayoutParams confirmSize = (LinearLayout.LayoutParams) confirm.getLayoutParams();
        confirmSize.width = dp(activity, 64);
        confirmSize.weight = 0;
        dialog.addContent(form, 12);
        form.requestFocus();
        dialog.addContent(text(activity, "本地记录", 15, palette.text, true), 16);
        if (records.isEmpty()) {
            TextView empty = text(activity, "还没有对局记录，开始一局吧。", 15, palette.muted, false);
            empty.setGravity(Gravity.CENTER);
            dialog.addContent(empty, 12);
            dialog.show();
            return dialog;
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        for (GameRecord record : records) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(rounded(activity, palette.panel, palette.border, 14));
            row.setPadding(dp(activity, 12), dp(activity, 9), dp(activity, 8), dp(activity, 9));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(view -> {
                audio.play(GameAudio.Effect.BUTTON);
                onPlay.play(record);
            });

            TextView summary = new TextView(activity);
            summary.setText(summary(record));
            summary.setTextSize(14);
            summary.setTextColor(palette.text);
            summary.setTypeface(MEDIUM);
            summary.setLineSpacing(0, 1.18f);
            row.addView(summary, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));

            TextView code = text(activity, "扫雷码", 13, palette.primaryText, true);
            code.setGravity(Gravity.CENTER);
            code.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
            code.setBackground(rounded(activity, palette.primaryFill, 0, 12));
            code.setClickable(true);
            code.setFocusable(true);
            code.setOnClickListener(view -> {
                audio.play(GameAudio.Effect.BUTTON);
                copyCode(activity, record);
            });
            LinearLayout.LayoutParams codeParams = new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
            codeParams.leftMargin = dp(activity, 10);
            row.addView(code, codeParams);

            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
            if (list.getChildCount() > 0) rowParams.topMargin = dp(activity, 8);
            list.addView(row, rowParams);
        }
        scroll.addView(list, new ScrollView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        dialog.addContent(scroll, 12);
        dialog.show();
        return dialog;
    }

    private static String summary(GameRecord record) {
        String level = record.preset >= 0 && record.preset < GameView.LEVELS.length
                ? GameView.LEVELS[record.preset] : "自定义";
        String result = record.state == Minefield.WON ? "胜利"
                : record.state == Minefield.LOST ? "失败" : "进行中";
        return level + " · " + (record.noGuess ? "无猜" : "经典") + " · " + time(record.elapsed) + " · " + result
                + "\n" + DATE.format(new Date(record.created));
    }

    private static String time(long milliseconds) {
        long seconds = milliseconds / 1000;
        return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60);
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
