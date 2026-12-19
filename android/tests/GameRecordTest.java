package com.local.minesweeper;

import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.DeflaterOutputStream;

final class GameRecordTest {
    public static void main(String[] args) throws Exception {
        testRoundTrip();
        testLegacyV3();
        System.out.println("GameRecord v4 round trip, undo count and v3 compatibility passed.");
    }

    private static void testRoundTrip() throws Exception {
        GameRecord record = new GameRecord(12345, 987654321L, 14, 17, 40, 1, 0, true);
        record.elapsed = 4567;
        record.state = Minefield.WON;
        record.undoCount = 3;
        record.addMove(false, 55, 0, 777L);
        record.addMove(true, 56, 1216);
        record.addCamera(0, 1.0f, 10.5f, 20.25f);
        record.addCamera(1216, 1.0f, 10.5f, 20.25f);
        record.addCamera(1216, 1.0f, 10.5f, 20.25f);

        String code = record.code();
        GameRecord decoded = GameRecord.decodeCode(code);
        if (decoded.id != record.id || decoded.seed != record.seed || decoded.columns != 14
                || decoded.rows != 17 || decoded.mines != 40 || decoded.preset != 1
                || decoded.mineRate != 0 || !decoded.noGuess || decoded.elapsed != 4567
                || decoded.state != Minefield.WON || decoded.undoCount != 3
                || decoded.moves.size() != 2 || decoded.moves.get(0).cell != 55
                || !decoded.moves.get(0).hasNoGuessSeed || decoded.moves.get(0).noGuessSeed != 777L
                || !decoded.moves.get(1).flag || decoded.moves.get(1).time != 1216
                || decoded.cameras.size() != 3) {
            throw new AssertionError("v4 round trip mismatch");
        }

        GameRecord copy = record.copyWithId(99999);
        if (copy.id != 99999 || copy.seed != record.seed || copy.undoCount != 3
                || copy.state != Minefield.WON || copy.elapsed != 4567
                || copy.moves.size() != 2 || copy.cameras.size() != 3) {
            throw new AssertionError("copyWithId mismatch");
        }
    }

    private static void testLegacyV3() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(bytes);
             DataOutputStream out = new DataOutputStream(deflater)) {
            out.writeInt(3);
            out.writeInt(1);
            out.writeLong(4242);
            out.writeLong(777L);
            writeVarInt(out, 9);
            writeVarInt(out, 11);
            writeVarInt(out, 10);
            out.writeByte(0);
            out.writeByte(0);
            out.writeByte(0);
            writeVarLong(out, 1234);
            out.writeByte(Minefield.LOST);
            writeVarInt(out, 0);
            writeVarInt(out, 0);
        }
        String code = Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
        GameRecord decoded = GameRecord.decodeCode(code);
        if (decoded.id != 4242 || decoded.columns != 9 || decoded.rows != 11 || decoded.state != Minefield.LOST
                || decoded.elapsed != 1234 || decoded.undoCount != 0) {
            throw new AssertionError("v3 compatibility mismatch");
        }
    }

    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    private static void writeVarLong(DataOutputStream out, long value) throws IOException {
        while ((value & ~0x7FL) != 0) {
            out.writeByte((int)(value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte((int)value);
    }
}
