package com.local.minesweeper;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

final class WoodlandBackdrop extends View {
    private static final int DUST_COUNT = 38;
    private static final int FRAME_MILLIS = 50;
    private static final int SQUIRREL_FRAME_MILLIS = 32;
    private static final int CLIMB_MILLIS = 3200;
    private static final SquirrelRig.Clip[] STOP_ACTIONS = {
            SquirrelRig.Clip.TURN, SquirrelRig.Clip.HOP, SquirrelRig.Clip.NUT
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF image = new RectF();
    private final PathMeasure trunkRoute = new PathMeasure();
    private final float[] trunkPosition = new float[2];
    private final float[] trunkTangent = new float[2];
    private final WoodlandFoliage canopy =
            new WoodlandFoliage(.355f, -.012f, 1.025f, .239f, .97f, .05f, .12f, .53f, .85f, 6100);
    private final WoodlandFoliage leftFern =
            new WoodlandFoliage(-.018f, .793f, .265f, .956f, .22f, .86f, .87f, .19f, 1.2f, 4600);
    private final WoodlandFoliage rightFern =
            new WoodlandFoliage(.765f, .820f, 1.027f, .971f, .78f, .86f, .13f, .19f, 1.05f, 5350);
    private final WoodlandFoliage[] foliage = { canopy, leftFern, rightFern };
    private final SquirrelRig squirrel = new SquirrelRig();
    private final Random visits = new Random();
    private final float[] dustX = new float[DUST_COUNT];
    private final float[] dustY = new float[DUST_COUNT];
    private final float[] dustSize = new float[DUST_COUNT];
    private Bitmap backdrop;
    private float unit, trunkRootX, trunkRootY;
    private boolean running, homeScene, stopOnLeft;
    private long elapsed, lastFrame;
    private long visitAt = 6300;
    private int actionIndex = visits.nextInt(STOP_ACTIONS.length);
    private float stopAcross, stopDepth;
    private SquirrelRig.Clip stopAction;

    WoodlandBackdrop(Context context) {
        super(context);
        setVisibility(INVISIBLE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Random scatter = new Random(8421);
        for (int i = 0; i < DUST_COUNT; i++) {
            float along = scatter.nextFloat() * (i < 22 ? .42f : 1f);
            float spread = scatter.nextFloat();
            dustX[i] = i < 32 ? .95f - .61f * along + (.5f - spread) * .28f : .12f + .76f * along;
            dustY[i] = i < 32 ? .014f + .59f * along + .12f * spread : .86f + .12f * spread;
            dustSize[i] = .45f + .76f * scatter.nextFloat();
        }
    }

    void showWoodland(boolean show) {
        if (show && backdrop == null) {
            backdrop = BitmapFactory.decodeResource(getResources(), R.drawable.woodland_backdrop);
            if (backdrop != null) loadFoliage();
            positionArtwork();
        }
        int visibility = show && backdrop != null ? VISIBLE : INVISIBLE;
        if (getVisibility() != visibility) {
            lastFrame = 0;
            setVisibility(visibility);
            invalidate();
        }
    }

    private void loadFoliage() {
        canopy.setArtwork(BitmapFactory.decodeResource(getResources(), R.drawable.woodland_canopy));
        Bitmap fern = BitmapFactory.decodeResource(getResources(), R.drawable.woodland_fern);
        if (fern == null) return;
        leftFern.setArtwork(fern);
        Matrix mirror = new Matrix();
        mirror.setScale(-1, 1);
        rightFern.setArtwork(Bitmap.createBitmap(fern, 0, 0, fern.getWidth(), fern.getHeight(), mirror, true));
    }

    boolean hasArtwork() {
        return backdrop != null;
    }

    void setHomeScene(boolean home) {
        if (homeScene == home) return;
        homeScene = home;
        if (stopAction != null) {
            stopAction = null;
            visitAt = elapsed + 4000;
        }
    }

    void setRunning(boolean running) {
        this.running = running;
        lastFrame = 0;
        if (running && getVisibility() == VISIBLE) invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        positionArtwork();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        lastFrame = 0;
        if (focused && getVisibility() == VISIBLE) invalidate();
    }

    private void positionArtwork() {
        if (backdrop == null || getWidth() <= 0 || getHeight() <= 0) return;
        unit = Math.min(getWidth() / 400f, getHeight() / 552f);
        float scale = Math.max((float) getWidth() / backdrop.getWidth(),
                (float) getHeight() / backdrop.getHeight());
        float width = backdrop.getWidth() * scale;
        float height = backdrop.getHeight() * scale;
        // Keep the narrow upper trunk in frame on tall screens.
        float left = Math.max((getWidth() - width) / 2, -.012f * width);
        float top = (getHeight() - height) / 2;
        image.set(left, top, left + width, top + height);
        for (WoodlandFoliage layer : foliage) layer.position(image);
        positionTrunkRoute();
    }

    private void positionTrunkRoute() {
        // Trace the bark from its roots into the upper shadow in the 768 × 1365 artwork.
        Path route = new Path();
        route.moveTo(132, 1102);
        route.cubicTo(92, 1038, 58, 936, 39, 834);
        route.cubicTo(20, 732, 22, 619, 23, 535);
        route.cubicTo(24, 489, 23, 451, 19, 415);
        Matrix toScreen = new Matrix();
        toScreen.setScale(image.width() / 768, image.height() / 1365);
        toScreen.postTranslate(image.left, image.top);
        route.transform(toScreen);
        trunkRoute.setPath(route, false);
        trunkRoute.getPosTan(0, trunkPosition, null);
        trunkRootX = trunkPosition[0];
        trunkRootY = trunkPosition[1];
    }

    @Override protected void onDraw(Canvas canvas) {
        if (image.isEmpty()) return;
        boolean animate = running && hasWindowFocus();
        if (animate) {
            long now = SystemClock.uptimeMillis();
            if (lastFrame > 0) elapsed += now - lastFrame;
            lastFrame = now;
        } else lastFrame = 0;

        paint.setColor(0xffffffff);
        canvas.drawBitmap(backdrop, null, image, paint);
        for (WoodlandFoliage layer : foliage) layer.draw(canvas, paint, elapsed);
        drawDust(canvas);
        boolean visiting = drawSquirrelVisit(canvas);
        if (animate) postInvalidateDelayed(visiting ? SQUIRREL_FRAME_MILLIS : FRAME_MILLIS);
    }

    private void drawDust(Canvas canvas) {
        for (int i = 0; i < DUST_COUNT; i++) {
            long phase = elapsed + 619L * i;
            float x = image.left + image.width() * dustX[i] + 9 * unit * wave(phase, 7600 + 185 * i);
            float y = image.top + image.height() * dustY[i] + 12 * unit * wave(phase, 9900 + 200 * i);
            float glow = .5f + .5f * wave(phase, 3500 + 110 * i);
            int alpha = 28 + Math.round(136 * glow * glow);
            float radius = dustSize[i] * unit;
            paint.setColor((alpha / 4 << 24) | 0xffdd8c);
            canvas.drawCircle(x, y, radius * 2, paint);
            paint.setColor((alpha << 24) | 0xffedbd);
            canvas.drawCircle(x, y, radius, paint);
        }
    }

    private boolean drawSquirrelVisit(Canvas canvas) {
        if (elapsed < visitAt) return false;
        if (stopAction == null) {
            stopAcross = visits.nextFloat();
            stopDepth = visits.nextFloat();
            stopOnLeft = visits.nextBoolean();
            stopAction = STOP_ACTIONS[actionIndex];
            actionIndex = (actionIndex + 1) % STOP_ACTIONS.length;
        }

        float left = (getWidth() - 400 * unit) / 2;
        float clearing = homeScene ? 88 + 245 * stopAcross :
                stopOnLeft ? 33 + 16 * stopAcross : 348 + 16 * stopAcross;
        float stopX = left + clearing * unit;
        float floor = getHeight() - (homeScene ? 17 : 8) * unit;
        float depth = homeScene ? Math.min(57 * unit, .07f * getHeight()) : 6 * unit;
        float stopY = floor - stopDepth * depth;
        float entryX = getWidth() + 38 * unit;
        float scale = .50f * unit;
        int runIn = 600 + Math.round((entryX - stopX) / (.23f * unit));
        int restUntil = runIn + 820 + stopAction.duration + 740;
        float toTrunk = (float) Math.hypot(stopX - trunkRootX, stopY - trunkRootY);
        int climbAt = restUntil + 430 + Math.round(toTrunk / (.23f * unit));
        long age = elapsed - visitAt;

        if (age < runIn) {
            float p = smooth((float) age / runIn);
            squirrel.draw(canvas, mix(entryX, stopX, p), mix(floor, stopY, p), scale, 0, false,
                    SquirrelRig.Clip.RUN, age);
        } else if (age < restUntil) {
            long resting = age - runIn;
            long actionTime = resting - 820;
            if (actionTime >= 0 && actionTime < stopAction.duration)
                squirrel.draw(canvas, stopX, stopY, scale, 0, false, stopAction, actionTime);
            else squirrel.draw(canvas, stopX, stopY, scale, 0, false, SquirrelRig.Clip.IDLE, resting);
        } else if (age < climbAt) {
            long depart = age - restUntil;
            float p = smooth((float) depart / (climbAt - restUntil));
            squirrel.draw(canvas, mix(stopX, trunkRootX, p), mix(stopY, trunkRootY, p), scale, 0, trunkRootX > stopX,
                    SquirrelRig.Clip.RUN, depart);
        } else if (age < climbAt + CLIMB_MILLIS) {
            drawClimb(canvas, scale, age - climbAt);
        } else {
            stopAction = null;
            visitAt = elapsed + 16500 + visits.nextInt(9000);
            return false;
        }
        return true;
    }

    private void drawClimb(Canvas canvas, float scale, long climbing) {
        float progress = (float) climbing / CLIMB_MILLIS;
        trunkRoute.getPosTan(progress * trunkRoute.getLength(), trunkPosition, trunkTangent);
        float x = trunkPosition[0], y = trunkPosition[1];
        float angle = (float) Math.toDegrees(Math.atan2(trunkTangent[1], trunkTangent[0]));
        if (progress <= .83f) {
            squirrel.draw(canvas, x, y, scale, angle, true, SquirrelRig.Clip.CLIMB, climbing);
        } else {
            int alpha = Math.round(255 * (1 - smooth((progress - .83f) / .17f)));
            float margin = 38 * unit;
            int layer = canvas.saveLayerAlpha(x - margin, y - margin, x + margin, y + margin, alpha);
            squirrel.draw(canvas, x, y, scale, angle, true, SquirrelRig.Clip.CLIMB, climbing);
            canvas.restoreToCount(layer);
        }
    }

    private static float mix(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    private static float smooth(float amount) {
        float p = Math.max(0, Math.min(1, amount));
        return p * p * (3 - 2 * p);
    }

    private static float wave(long time, long period) {
        return (float)Math.sin((time % period) * (2 * Math.PI / period));
    }
}
