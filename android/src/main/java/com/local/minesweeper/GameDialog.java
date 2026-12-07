package com.local.minesweeper;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

final class GameDialog {
    interface OnThemeSelected { void select(GamePalette choice); }

    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private final Activity activity;
    private final GameAudio audio;
    private final GamePalette palette;
    private final Dialog dialog;
    private final LinearLayout panel;

    GameDialog(Activity activity, GameAudio audio, GamePalette palette, String title) {
        this.activity = activity;
        this.audio = audio;
        this.palette = palette;
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle(title);
        dialog.setCanceledOnTouchOutside(true);

        panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int inset = dp(activity, 18);
        panel.setPadding(inset, inset, inset, inset);
        panel.setBackground(rounded(activity, palette.surface, palette.border, 24));
        TextView heading = text(activity, title, 22, palette.text, true);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        panel.addView(heading);
    }

    void addContent(View view, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        params.topMargin = dp(activity, margin);
        panel.addView(view, params);
    }

    private void addVolumeSlider(String label, boolean soundEffects) {
        int volume = soundEffects ? audio.effectVolume() : audio.musicVolume();
        TextView value = text(activity, label + " " + volume + "%", 15, palette.text, true);
        value.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        addContent(value, 12);

        SeekBar slider = new SeekBar(activity, null, 0, R.style.VolumeSeekBar);
        slider.setContentDescription(label);
        slider.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        StateListDrawable focusOutline = new StateListDrawable();
        focusOutline.addState(new int[] {android.R.attr.state_focused},
                rounded(activity, Color.TRANSPARENT, palette.accent, 5));
        slider.setBackground(focusOutline);
        GradientDrawable fill = rounded(activity, palette.accent, 0, 4);
        LayerDrawable track = new LayerDrawable(new Drawable[] {
                rounded(activity, palette.panel, palette.border, 5),
                new ClipDrawable(fill, Gravity.LEFT, ClipDrawable.HORIZONTAL)
        });
        track.setId(0, android.R.id.background);
        track.setId(1, android.R.id.progress);
        int border = dp(activity, 1);
        track.setLayerInset(1, border, border, border, border);
        slider.setProgressDrawable(track);
        slider.setMax(100);
        slider.setProgress(volume);
        slider.setSoundEffectsEnabled(false);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean tracking, changed;

            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                value.setText(label + " " + progress + "%");
                if (soundEffects) audio.setEffectVolume(progress);
                else audio.setMusicVolume(progress);
                if (tracking) changed = true;
                else finishChange();
            }

            @Override public void onStartTrackingTouch(SeekBar bar) {
                tracking = true;
                changed = false;
            }

            @Override public void onStopTrackingTouch(SeekBar bar) {
                tracking = false;
                if (changed) finishChange();
            }

            private void finishChange() {
                audio.saveVolumes();
                if (soundEffects) audio.play(GameAudio.Effect.BUTTON);
            }
        });
        addContent(slider, 0);
    }

    void dismiss() {
        dialog.dismiss();
    }

    boolean isShowing() {
        return dialog.isShowing();
    }

    void setOnDismissListener(Runnable onDismiss) {
        dialog.setOnDismissListener(ignored -> onDismiss.run());
    }

    void show(String primaryLabel, Runnable onConfirm) {
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        addContent(actions, 12);
        addButton(actions, "取消", false, dialog::dismiss);
        addButton(actions, primaryLabel, true, () -> {
            onConfirm.run();
            dialog.dismiss();
        });
        show();
    }

    void showSettings(OnThemeSelected onThemeSelected) {
        int horizontalInset = dp(activity, 26);
        panel.setPadding(horizontalInset, panel.getPaddingTop(), horizontalInset, panel.getPaddingBottom());
        addContent(text(activity, "主题", 15, palette.text, true), 12);
        RadioGroup themes = new RadioGroup(activity);
        themes.setOrientation(RadioGroup.HORIZONTAL);
        themes.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        GamePalette[] choices = GamePalette.values();
        for (GamePalette choice : choices) {
            RadioButton option = new RadioButton(activity);
            option.setId(choice.ordinal() + 1);
            option.setText(choice.label);
            option.setTextSize(16);
            option.setTextColor(palette.text);
            int swatchSize = Math.max(dp(activity, 48),
                    (int) Math.ceil(option.getPaint().measureText(choice.label)) + dp(activity, 8));
            GradientDrawable uncheckedSwatch = rounded(activity, choice.swatch, palette.muted, 2);
            uncheckedSwatch.setSize(swatchSize, swatchSize);
            GradientDrawable checkedSwatch = rounded(activity, choice.swatch, 0, 2);
            checkedSwatch.setSize(swatchSize, swatchSize);
            checkedSwatch.setStroke(dp(activity, 2), palette.accent);
            StateListDrawable swatch = new StateListDrawable();
            swatch.addState(new int[] {android.R.attr.state_checked}, checkedSwatch);
            swatch.addState(new int[0], uncheckedSwatch);

            option.setButtonDrawable(null);
            option.setCompoundDrawablesRelativeWithIntrinsicBounds(null, swatch, null, null);
            option.setCompoundDrawablePadding(dp(activity, 4));
            option.setGravity(Gravity.CENTER);
            int verticalPadding = dp(activity, 4);
            option.setPadding(0, verticalPadding, 0, verticalPadding);
            option.setSoundEffectsEnabled(false);
            option.setOnClickListener(view -> audio.play(GameAudio.Effect.BUTTON));
            themes.addView(option, new RadioGroup.LayoutParams(0, WRAP_CONTENT, 1));
        }
        themes.check(palette.ordinal() + 1);
        addContent(themes, 0);
        addVolumeSlider("背景音乐", false);
        addVolumeSlider("音效", true);
        LinearLayout actions = new LinearLayout(activity);
        addContent(actions, 20);
        addButton(actions, "完成", true, () -> {
            onThemeSelected.select(choices[themes.getCheckedRadioButtonId() - 1]);
            dialog.dismiss();
        });
        show();
    }

    void show() {
        dialog.setContentView(panel);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.66f);
        dialog.show();
        int windowWidth = activity.findViewById(android.R.id.content).getWidth();
        if (windowWidth == 0) windowWidth = activity.getResources().getDisplayMetrics().widthPixels;
        window.setLayout(Math.min(Math.max(1, windowWidth - dp(activity, 32)), dp(activity, 388)),
                WRAP_CONTENT);
    }

    Button addButton(LinearLayout row, String label, boolean primary, Runnable action) {
        Context context = row.getContext();
        Button button = new Button(context);
        button.setText(label);
        button.setTextSize(16);
        button.setTypeface(MEDIUM);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(0, 0, 0, 0);
        button.setStateListAnimator(null);
        button.setSoundEffectsEnabled(false);
        button.setOnClickListener(view -> {
            audio.play(GameAudio.Effect.BUTTON);
            action.run();
        });
        styleButton(button, primary);
        if (palette == GamePalette.CANDY) {
            StateListAnimator motion = new StateListAnimator();
            motion.addState(new int[] {android.R.attr.state_pressed}, ObjectAnimator.ofPropertyValuesHolder(button,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1.024f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, .924f)).setDuration(60));
            ObjectAnimator release = ObjectAnimator.ofPropertyValuesHolder(button,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f));
            release.setDuration(180);
            release.setInterpolator(new OvershootInterpolator(1.4f));
            motion.addState(new int[0], release);
            button.setStateListAnimator(motion);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(context, 48), 1);
        if (row.getChildCount() > 0) params.leftMargin = dp(context, 10);
        row.addView(button, params);
        return button;
    }

    private void styleButton(Button button, boolean primary) {
        Context context = button.getContext();
        button.setTextColor(primary ? palette.primaryText : palette.text);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[] {android.R.attr.state_pressed},
                rounded(context, primary ? palette.primaryPressed : palette.pressedPanel, primary ? 0 : palette.border, 14));
        background.addState(new int[] {android.R.attr.state_focused},
                rounded(context, primary ? palette.primaryFill : palette.panel,
                        primary ? palette.highlight : palette.accent, 14));
        background.addState(new int[0],
                rounded(context, primary ? palette.primaryFill : palette.panel, primary ? 0 : palette.border, 14));
        button.setBackground(background);
    }

    static TextView text(Context context, String label, int size, int color, boolean medium) {
        TextView view = new TextView(context);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(color);
        if (medium) view.setTypeface(MEDIUM);
        return view;
    }

    static GradientDrawable rounded(Context context, int color, int border, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radius));
        if (border != 0) drawable.setStroke(dp(context, 1), border);
        return drawable;
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
