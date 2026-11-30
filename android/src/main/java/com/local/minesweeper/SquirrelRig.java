package com.local.minesweeper;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

final class SquirrelRig {
    enum Clip {
        IDLE(0), RUN(0), TURN(1500), HOP(1740), NUT(3030), CLIMB(0);

        final int duration;

        Clip(int duration) { this.duration = duration; }
    }

    private static final int OUTLINE = 0xff643d2d;
    private static final int FUR = 0xffc27743;
    private static final int SHADE = 0xff9a522f;
    private static final int CREAM = 0xfff5c890;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();

    void draw(Canvas canvas, float x, float y, float scale, float orientation, boolean faceRight,
              Clip clip, long time) {
        boolean climbing = clip == Clip.CLIMB;
        float breath = wave(time, 2250);
        float gait = 0, bend = 0, lift = 0, pitch = 0, nod = 0, reach = 0, chew = 0, ear = 0;
        float stretch = 1 + .037f * breath;
        float tail = 5 * wave(time + 290, 2700);
        float direction = faceRight ? 1 : -1;
        float width = 1, turnOffset = 0;

        switch (clip) {
            case RUN:
                int cycle = 320;
                gait = wave(time, cycle);
                bend = 1 - Math.abs(gait);
                lift = 4 * bend;
                pitch = 8 * wave(time + 64, cycle);
                stretch = 1 - .085f * gait;
                tail += 15 * wave(time + 70, cycle);
                nod = -pitch * .4f;
                break;
            case CLIMB:
                gait = wave(time, 370);
                bend = .5f + .5f * wave(time + 65, 370);
                pitch = 2.5f * wave(time + 60, 370);
                stretch = 1 - .035f * gait;
                tail += 5 * wave(time + 70, 370);
                nod = 19 - 2 * gait;
                break;
            case TURN:
                float turn = 2 * (float) Math.PI * smooth((float) time / clip.duration);
                float yaw = -(float) Math.cos(turn);
                direction = Math.copySign(1, yaw);
                width = .44f + .56f * Math.abs(yaw);
                turnOffset = 10 * (float) Math.sin(turn);
                gait = .55f * wave(time, 240);
                lift = 2 * Math.abs(gait);
                tail += 18 * (float) Math.sin(turn);
                nod = 7 * (float) Math.sin(turn);
                break;
            case HOP:
                float jump = time % 580 / 580f;
                lift = 21 * 4 * jump * (1 - jump);
                stretch = .92f + .19f * (lift / 21);
                pitch = -9 * (1 - 2 * jump);
                gait = .50f * (1 - 2 * jump);
                bend = .75f * lift / 21;
                tail += 19 * wave(time + 78, 580);
                ear = -12 * wave(time - 25, 580);
                break;
            case NUT:
                reach = smooth(time / 480f) * (1 - smooth((time - 2320) / 320f));
                chew = time >= 480 && time < 2260 ? Math.max(0, wave(time - 480, 315)) : 0;
                nod = (5 + 6 * chew) * reach;
                stretch -= .04f * reach;
                tail += 4 * reach;
                break;
            case IDLE:
                nod = 2 * wave(time + 360, 2650);
                ear = 4 * wave(time + 130, 3100);
                break;
        }

        canvas.save();
        canvas.translate(x, y);
        if (climbing) canvas.rotate(orientation);
        // Along the upward trunk tangent, flipping local Y puts the paws on the left.
        canvas.scale(scale * direction, climbing ? -scale : scale);
        if (!climbing) {
            float shadow = 18 - .25f * lift;
            oval(canvas, -shadow + turnOffset, -1, shadow + turnOffset, 3, 0x55302620);
        } else {
            oval(canvas, -22, -12, 24, 2, 0x44302620);
        }
        if (clip == Clip.NUT && time >= 2320) {
            float flight = Math.min(1, (time - 2320) / 540f);
            pinecone(canvas, 25 + 36 * flight, -22 * (1 - flight) - 48 * flight * (1 - flight),
                    300 * flight, .86f);
        }
        canvas.translate(turnOffset, -lift);
        canvas.scale(width, stretch, 0, -1);
        canvas.rotate(pitch, 0, -12);

        tail(canvas, tail, .65f * tail + 6 * wave(time + 520, 1850));
        leg(canvas, -11, -13, (climbing ? 27 : 36) * gait - 11, 30 * bend, 8, SHADE);
        leg(canvas, 12, -14, climbing ? -40 * gait - 20 : -47 * gait - 9, 36 * bend, 7, SHADE);
        oval(canvas, -18, -27, 18, -4, OUTLINE);
        oval(canvas, -17, -27, 17, -5, FUR);
        oval(canvas, -7, -20, 16, -6, CREAM);
        leg(canvas, -11, -12, (climbing ? -30 : -43) * gait + 12, 40 * bend, 8, FUR);
        leg(canvas, 12, -15, climbing ? 42 * gait - 22 : 46 * gait - 107 * reach,
                30 * bend - 40 * reach, 8, FUR);
        head(canvas, nod, ear, chew, time);

        if (clip == Clip.NUT && time >= 130 && time < 2320) {
            float bringUp = smooth((time - 130) / 350f);
            pinecone(canvas, 8 + 17 * bringUp, -10 - 12 * bringUp + chew,
                    -28 + 26 * bringUp, .77f);
        }
        canvas.restore();
    }

    private void tail(Canvas canvas, float swing, float tipSwing) {
        canvas.save();
        canvas.translate(-13, -13);
        canvas.rotate(swing);
        shape.reset();
        shape.moveTo(3, 4);
        shape.cubicTo(-11, 6, -25, -6, -25, -20);
        shape.lineTo(-15, -22);
        shape.cubicTo(-18, -11, -12, -7, 3, -4);
        shape.close();
        fill(canvas, SHADE);
        canvas.translate(-20, -17);
        canvas.rotate(tipSwing);
        shape.reset();
        shape.moveTo(7, 4);
        shape.cubicTo(-9, 3, -16, -14, -6, -25);
        shape.cubicTo(3, -36, 22, -25, 15, -14);
        shape.cubicTo(12, -9, 3, -14, 0, -5);
        shape.cubicTo(0, -1, 3, 2, 7, 4);
        shape.close();
        fill(canvas, SHADE);
        shape.reset();
        shape.moveTo(-5, -9);
        shape.cubicTo(-13, -29, 14, -33, 15, -19);
        shape.cubicTo(9, -26, -4, -22, -5, -9);
        shape.close();
        fill(canvas, 0xffe2a268);
        canvas.restore();
    }

    private void leg(Canvas canvas, float x, float y, float hipAngle, float kneeAngle, float length, int shade) {
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(hipAngle);
        oval(canvas, -3.8f, -4, 3.8f, length + 1.8f, shade);
        canvas.translate(0, length);
        canvas.rotate(kneeAngle);
        oval(canvas, -2.5f, -2.5f, 3, 4, shade);
        oval(canvas, -1, 2, 5.6f, 5.5f, shade);
        canvas.restore();
    }

    private void head(Canvas canvas, float angle, float ear, float chew, long time) {
        canvas.save();
        canvas.rotate(angle, 11, -22);
        canvas.save();
        canvas.rotate(ear, 16, -29);
        oval(canvas, 12, -42, 20, -27, OUTLINE);
        oval(canvas, 13, -40, 19, -29, FUR);
        oval(canvas, 14, -38, 18, -31, 0xffdca183);
        canvas.restore();
        oval(canvas, 7, -36, 30, -15, OUTLINE);
        oval(canvas, 8, -36, 29.5f, -16, FUR);
        oval(canvas, 19, -26, 31, -16 + 2.4f * chew, CREAM);
        oval(canvas, 26, -25.5f, 32, -21, OUTLINE);
        boolean blink = time % 3450 >= 3320;
        oval(canvas, 18, blink ? -27.7f : -30.6f, 22.6f, -25, OUTLINE);
        if (!blink) oval(canvas, 18.9f, -30, 20.5f, -28.4f, 0xffffebcb);
        canvas.restore();
    }

    private void pinecone(Canvas canvas, float x, float y, float angle, float scale) {
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(angle);
        canvas.scale(scale, scale);
        oval(canvas, -4.5f, -7, 4.5f, 5, 0xff714434);
        oval(canvas, -3, -5, 1, -2, 0xffcb9256);
        oval(canvas, 0, -3, 3.8f, 0, 0xffd1a061);
        oval(canvas, -3, 0, .8f, 2.8f, 0xffbf8955);
        oval(canvas, -.5f, 2.1f, 2.9f, 4.2f, 0xffb9804c);
        canvas.restore();
    }

    private void fill(Canvas canvas, int shade) {
        paint.setColor(shade);
        canvas.drawPath(shape, paint);
    }

    private void oval(Canvas canvas, float left, float top, float right, float bottom, int shade) {
        paint.setColor(shade);
        canvas.drawOval(left, top, right, bottom, paint);
    }

    private static float wave(long time, float period) {
        return (float) Math.sin((time % period) * (2 * Math.PI / period));
    }

    private static float smooth(float time) {
        float p = Math.max(0, Math.min(1, time));
        return p * p * (3 - 2 * p);
    }
}
