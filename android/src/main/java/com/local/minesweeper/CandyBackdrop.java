package com.local.minesweeper;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

final class CandyBackdrop extends View {
    private static final float[][] PATHS = {
            { -.13f, .27f, 1.13f, .33f },
            { 1.13f, .84f, -.13f, .73f },
            { -.01f, -.13f, .11f, 1.13f },
            { .91f, 1.13f, .84f, -.13f },
            { -.13f, .94f, 1.13f, .68f },
            { 1.13f, .38f, -.13f, .26f }
    };

    private final Paint skyPaint = new Paint();
    private final Paint candyPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect sprite = new Rect();
    private final RectF bounds = new RectF();
    private Bitmap candies;
    private long started, elapsed;

    CandyBackdrop(Context context) {
        super(context);
        setVisibility(INVISIBLE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void showCandy(boolean show) {
        if (show && candies == null)
            candies = BitmapFactory.decodeResource(getResources(), R.drawable.candy_drift);
        setVisibility(show ? VISIBLE : INVISIBLE);
    }

    void setRunning(boolean running) {
        running = running && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
        if (running == (started != 0)) return;
        long now = SystemClock.uptimeMillis();
        if (running) started = now;
        else {
            elapsed += now - started;
            started = 0;
        }
        if (isShown()) invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        GamePalette palette = GamePalette.CANDY;
        skyPaint.setShader(new LinearGradient(0, 0, 0, Math.max(1, h),
                palette.backdropStart, palette.background, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        canvas.drawRect(0, 0, w, h, skyPaint);
        if (candies == null) return;
        long time = elapsed + (started == 0 ? 0 : SystemClock.uptimeMillis() - started);
        int tile = candies.getWidth() / 2;
        float scale = Math.min(w, h);
        for (int i = 0; i < PATHS.length; i++) {
            float[] path = PATHS[i];
            long duration = 24000 + 2600L * i;
            float t = (time + 7500L * (i + 1)) % duration / (float) duration;
            float x = w * (path[0] + (path[2] - path[0]) * t);
            float y = h * (path[1] + (path[3] - path[1]) * t);
            float half = scale * (.062f + .013f * (i % 3));
            int sx = (i % 2) * tile, sy = (i / 2 % 2) * tile;
            sprite.set(sx, sy, sx + tile, sy + tile);
            bounds.set(x - half, y - half, x + half, y + half);
            candyPaint.setAlpha(102 + 14 * (i % 3));
            canvas.drawBitmap(candies, sprite, bounds, candyPaint);
        }
        if (started != 0 && isShown() && getWindowVisibility() == VISIBLE)
            postInvalidateOnAnimation();
    }
}
