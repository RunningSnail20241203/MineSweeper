package com.local.minesweeper;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;

final class WoodlandFoliage {
    private static final int SUBDIVISIONS = 8;
    private static final int POINT_VALUES = 2 * (SUBDIVISIONS + 1) * (SUBDIVISIONS + 1);
    private final RectF bounds;
    private final float rootU, rootV, tipU, tipV;
    private final float strength;
    private final int period;
    private final Matrix rootBone = new Matrix();
    private final Matrix tipBone = new Matrix();
    private final float[] rest = new float[POINT_VALUES];
    private final float[] rootPose = new float[POINT_VALUES];
    private final float[] tipPose = new float[POINT_VALUES];
    private final float[] posed = new float[POINT_VALUES];
    private final float[] weights = new float[POINT_VALUES];
    private Bitmap artwork;
    private float rootX, rootY, hingeX, hingeY;

    WoodlandFoliage(float left, float top, float right, float bottom,
                    float rootU, float rootV, float tipU, float tipV, float strength, int period) {
        bounds = new RectF(left, top, right, bottom);
        this.rootU = rootU;
        this.rootV = rootV;
        this.tipU = tipU;
        this.tipV = tipV;
        this.strength = strength;
        this.period = period;
    }

    void setArtwork(Bitmap artwork) {
        this.artwork = artwork != null && artwork.hasAlpha() ? artwork : null;
    }

    void position(RectF image) {
        float left = image.left + bounds.left * image.width();
        float top = image.top + bounds.top * image.height();
        float width = bounds.width() * image.width(), height = bounds.height() * image.height();
        rootX = left + rootU * width;
        rootY = top + rootV * height;
        hingeX = rootX + .56f * (tipU - rootU) * width;
        hingeY = rootY + .56f * (tipV - rootV) * height;
        float axisX = tipU - rootU, axisY = tipV - rootV;
        float axisLength = axisX * axisX + axisY * axisY;

        for (int row = 0, vertex = 0; row <= SUBDIVISIONS; row++) {
            float v = (float) row / SUBDIVISIONS;
            for (int column = 0; column <= SUBDIVISIONS; column++, vertex += 2) {
                float u = (float) column / SUBDIVISIONS;
                rest[vertex] = left + u * width;
                rest[vertex + 1] = top + v * height;
                float along = ((u - rootU) * axisX + (v - rootV) * axisY) / axisLength;
                float edge = Math.min(Math.min(u, 1 - u), Math.min(v, 1 - v));
                // Pin the outer vertices and keep the root anchored.
                weights[vertex] = smooth(edge * 7) * smooth(along * 2);
                weights[vertex + 1] = smooth((along - .40f) * 2.5f);
            }
        }
    }

    void draw(Canvas canvas, Paint paint, long elapsed) {
        if (artwork == null) return;
        rootBone.setRotate(strength * wind(elapsed, period), rootX, rootY);
        tipBone.setRotate(1.45f * strength * wind(elapsed - 430, period), hingeX, hingeY);
        tipBone.postConcat(rootBone);
        rootBone.mapPoints(rootPose, rest);
        tipBone.mapPoints(tipPose, rest);
        for (int i = 0; i < POINT_VALUES; i += 2) {
            float amount = weights[i], tip = weights[i + 1];
            posed[i] = rest[i] + amount * (rootPose[i] - rest[i] + tip * (tipPose[i] - rootPose[i]));
            posed[i + 1] = rest[i + 1] + amount *
                    (rootPose[i + 1] - rest[i + 1] + tip * (tipPose[i + 1] - rootPose[i + 1]));
        }
        canvas.drawBitmapMesh(artwork, SUBDIVISIONS, SUBDIVISIONS, posed, 0, null, 0, paint);
    }

    private static float smooth(float value) {
        float p = Math.min(1, Math.max(0, value));
        return p * p * (3 - 2 * p);
    }

    private static float wind(long time, int period) {
        return (float) Math.sin((time % period) * (2 * Math.PI / period));
    }
}
