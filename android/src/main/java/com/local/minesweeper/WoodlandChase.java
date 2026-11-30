package com.local.minesweeper;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

final class WoodlandChase {
    private static final float SCENERY_WIDTH = 480;
    private static final long CHASE_MILLIS = 15000;
    private static final int INK = 0xff3e3829;
    private static final int FUR = 0xfff8ead4;
    private static final int FUR_SHADE = 0xffd7bfa2;
    private static final int RUSSET = 0xffbe652e;
    private static final int RUSSET_SHADE = 0xff8e4629;
    private static final int[] TREE_X = { 19, 65, 117, 182, 238, 314, 363, 425, 466 };
    private static final int[] TREE_LEAN = { -6, 9, -4, 5, -11, 7, 4, -8, 9 };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Shader sky = new LinearGradient(0, 0, 0, 175, 0xff344b35, 0xff92a364, Shader.TileMode.CLAMP);
    private final Shader sunlight = new RadialGradient(264, 28, 169, 0x9bfff1ac, 0x00fff1ac, Shader.TileMode.CLAMP);
    private final Shader titleShade = new LinearGradient(0, 0, 0, 70,
            new int[] { 0xd0233526, 0x74273624, 0x00273624 }, new float[] { 0, .72f, 1 }, Shader.TileMode.CLAMP);

    void draw(Canvas canvas, float width, float height, long elapsed) {
        float ground = height - 11;
        canvas.save();
        canvas.clipRect(0, 0, width, height);
        paint.setColor(0xffffffff);
        paint.setShader(sky);
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(sunlight);
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(null);
        drawTrees(canvas, ground, elapsed % 32000 * (SCENERY_WIDTH / 32000));
        drawTrail(canvas, ground, height, elapsed % 8000 * (SCENERY_WIDTH / 8000));
        paint.setColor(0xffffffff);
        paint.setShader(titleShade);
        canvas.drawRect(0, 0, width, 70, paint);
        paint.setShader(null);

        float cycle = elapsed % CHASE_MILLIS;
        float stumble = smooth(cycle, 5500, 520);
        float stand = smooth(cycle, 6400, 660);
        float catchUp = smooth(cycle, 7060, 2850);
        float easeOff = smooth(cycle, 10100, 2900);
        float tipped = stumble * (1 - stand);
        float gap = 88 + 54 * stumble * (1 - catchUp) - 20 * catchUp * (1 - easeOff);
        float squirrelX = 270 + 14 * wave(elapsed, 3500);
        float rabbitX = squirrelX - gap;
        float stride = wave(elapsed, 480);
        float squirrelStride = wave(elapsed + 90, 370);

        oval(canvas, rabbitX - 27, ground - 3, rabbitX + 22, ground + 4, 0x54334025);
        oval(canvas, squirrelX - 24, ground - 2, squirrelX + 16, ground + 3, 0x54334025);
        float dust = smooth(cycle, 5790, 620);
        if (dust > 0 && dust < 1) {
            int tint = ((int)(156 * (1 - dust)) << 24) | 0xeee0a2;
            for (int i = 0; i < 4; i++) {
                float x = rabbitX - 6 - (6 + i * 8) * dust;
                float y = ground - 4 - (3 + i * 3) * dust;
                oval(canvas, x - 3 - 3 * dust, y - 2, x + 3 + 3 * dust, y + 2, tint);
            }
        }
        drawRabbit(canvas, rabbitX, ground - Math.max(0, stride) * 6 * (1 - tipped) - 17 * tipped,
                stride * (1 - tipped), tipped);
        drawSquirrel(canvas, squirrelX, ground - Math.max(0, squirrelStride) * 5, squirrelStride);
        canvas.restore();
    }

    private void drawTrees(Canvas canvas, float ground, float shift) {
        for (int tile = 0; tile < 2; tile++) {
            float origin = tile * SCENERY_WIDTH - shift;
            for (int i = 0; i < TREE_X.length; i++) {
                float x = origin + TREE_X[i], lean = TREE_LEAN[i];
                if (x < -40 || x > SCENERY_WIDTH) continue;
                int shade = i % 3 == 0 ? 0x99567048 : 0xb3465f3e;
                float base = ground - 13 - i % 3 * 4;
                line(canvas, x, base, x + lean, -15, shade, 5 + i % 3 * 3);
                line(canvas, x + lean * .5f, 28, x + (i % 2 == 0 ? 23 : -24), 8, shade, 3.5f);
                oval(canvas, x - 32, -27, x + 33, 15 + i % 3 * 5, 0x6d385736);
                oval(canvas, x - 11, -16, x + 34, 20, 0x475d7847);
            }
        }
    }

    private void drawTrail(Canvas canvas, float ground, float bottom, float shift) {
        for (int tile = 0; tile < 2; tile++) {
            float x = tile * SCENERY_WIDTH - shift;
            path.reset();
            path.moveTo(x, ground - 18);
            path.cubicTo(x + 65, ground - 18, x + 115, ground - 34, x + 197, ground - 26);
            path.cubicTo(x + 295, ground - 16, x + 335, ground - 9, x + SCENERY_WIDTH, ground - 18);
            path.lineTo(x + SCENERY_WIDTH, bottom);
            path.lineTo(x, bottom);
            path.close();
            fill(canvas, 0xff839e56);
            path.reset();
            path.moveTo(x, ground - 4);
            path.cubicTo(x + 116, ground - 6, x + 151, ground - 19, x + 248, ground - 12);
            path.cubicTo(x + 327, ground - 6, x + 408, ground - 2, x + SCENERY_WIDTH, ground - 4);
            path.lineTo(x + SCENERY_WIDTH, ground + 7);
            path.cubicTo(x + 391, ground + 12, x + 346, ground + 6, x + 242, ground + 3);
            path.cubicTo(x + 154, ground - 1, x + 106, ground + 7, x, ground + 7);
            path.close();
            fill(canvas, 0xffc9b581);
            for (int i = 0; i < 13; i++) {
                float grassX = x + 11 + i * 37;
                float y = ground + 8 - (i % 3) * 3;
                int tint = i % 2 == 0 ? 0xff536e37 : 0xff6d8746;
                line(canvas, grassX, y, grassX - 3, y - 6, tint, 1.25f);
                line(canvas, grassX, y, grassX + 3.5f, y - 7.5f, tint, 1.25f);
                if (i % 4 == 1) oval(canvas, grassX + 9, y - 8, grassX + 13, y - 4, 0xffead184);
            }
        }
    }

    private void drawRabbit(Canvas canvas, float x, float y, float stride, float tipped) {
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(-6 * stride + 83 * tipped, 0, -13);
        float forward = 7 * stride;
        oval(canvas, -26 - forward, -8, -7 - forward, 0, INK);
        oval(canvas, 8 + forward, -9, 22 + forward, -1, FUR_SHADE);
        oval(canvas, -32, -22, -18, -9, INK);
        oval(canvas, -31, -22, -19, -11, FUR);
        canvas.save();
        canvas.rotate(-18 - 9 * stride, 10, -33);
        oval(canvas, 4, -54, 14, -30, INK);
        oval(canvas, 5.5f, -53, 12.5f, -32, FUR_SHADE);
        canvas.rotate(19, 16, -34);
        oval(canvas, 13, -58, 24, -32, INK);
        oval(canvas, 14.5f, -57, 22.5f, -34, FUR);
        oval(canvas, 16.5f, -54, 20.5f, -39, 0xffd9938e);
        canvas.restore();
        oval(canvas, -27, -34, 21, -3, INK);
        oval(canvas, -26, -34, 20, -5, FUR);
        oval(canvas, -20, -23, 18, -5, 0xffedddc1);
        oval(canvas, -24 - forward, -8, -6 - forward, -.5f, FUR_SHADE);
        oval(canvas, 10 + forward, -8, 23 + forward, 0, FUR);
        oval(canvas, 1, -42, 31, -15, INK);
        oval(canvas, 2, -42, 30, -17, FUR);
        oval(canvas, 22, -29, 33, -18, FUR);
        oval(canvas, 15.5f, -34, 21, -28, INK);
        oval(canvas, 16.5f, -33.5f, 18.5f, -31.5f, 0xfffff9e7);
        oval(canvas, 28.5f, -28.5f, 33, -24, 0xffa56362);
        oval(canvas, 18.5f, -26, 24, -22.5f, 0xffe9b7a6);
        canvas.restore();
    }

    private void drawSquirrel(Canvas canvas, float x, float y, float stride) {
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(-7 * stride, 0, -10);
        path.reset();
        path.moveTo(-12, -9);
        path.cubicTo(-37, -11, -43, -38, -28, -45);
        path.cubicTo(-13, -52, -6, -35, -17, -33);
        path.cubicTo(-25, -32, -26, -24, -12, -18);
        path.close();
        fill(canvas, RUSSET_SHADE);
        path.reset();
        path.moveTo(-16, -21);
        path.cubicTo(-35, -26, -34, -40, -26, -43);
        path.cubicTo(-20, -46, -12, -42, -15, -37);
        path.cubicTo(-31, -37, -29, -27, -16, -21);
        path.close();
        fill(canvas, 0xffdf9252);
        float forward = 6 * stride;
        oval(canvas, -16 - forward, -8, 1 - forward, -1, RUSSET_SHADE);
        oval(canvas, 8 + forward, -9, 21 + forward, -2, RUSSET_SHADE);
        oval(canvas, -18, -25, 16, -4, RUSSET_SHADE);
        oval(canvas, -17, -26, 16, -6, RUSSET);
        oval(canvas, -5, -19, 15, -6, 0xffedb37b);
        oval(canvas, 12, -39, 19, -27, RUSSET_SHADE);
        oval(canvas, 13, -37, 17.5f, -30, 0xffdd8862);
        oval(canvas, 6, -34, 29, -15, RUSSET_SHADE);
        oval(canvas, 7, -34, 29, -17, RUSSET);
        oval(canvas, 21, -26, 31, -18, 0xffe9af79);
        oval(canvas, 18, -29, 22, -24, INK);
        oval(canvas, 18.5f, -28.5f, 20, -26.6f, 0xffffebcb);
        oval(canvas, 28, -26, 32, -22, INK);
        canvas.restore();
    }

    private void fill(Canvas canvas, int shade) {
        paint.setColor(shade);
        canvas.drawPath(path, paint);
    }

    private void oval(Canvas canvas, float left, float top, float right, float bottom, int shade) {
        paint.setColor(shade);
        canvas.drawOval(left, top, right, bottom, paint);
    }

    private void line(Canvas canvas, float x, float y, float endX, float endY, int shade, float width) {
        paint.setColor(shade);
        paint.setStrokeWidth(width);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(x, y, endX, endY, paint);
    }

    private static float smooth(float time, float start, float duration) {
        float fraction = Math.max(0, Math.min(1, (time - start) / duration));
        return fraction * fraction * (3 - 2 * fraction);
    }

    private static float wave(long time, long period) {
        return (float)Math.sin((time % period) * (2 * Math.PI / period));
    }
}
