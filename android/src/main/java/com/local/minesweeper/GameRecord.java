package com.local.minesweeper;

import android.util.Base64;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

final class GameRecord {
    static final int MAX_RECORDS = 10;
    private static final int VERSION = 4;
    private static final int COMPACT_VERSION = 3;
    private static final int MAX_UNDO_COUNT = 100_000;
    private static final int LEGACY_VERSION = 1;
    private static final long LEGACY_MOVE_DELAY = 240;
    private static final long MAX_EVENT_TIME = 30L * 24 * 60 * 60 * 1000;
    private static final int TIME_UNIT_MILLIS = 32;
    private static final long MAX_TIME_UNITS = MAX_EVENT_TIME / TIME_UNIT_MILLIS;
    private static final int CAMERA_KEEP_MILLIS = 128;
    // 回放对超过 300ms 的相机间隔不插值，生成码时保留停顿前的最后一个采样。
    private static final long CAMERA_IDLE_MILLIS = 300;
    private static final int CAMERA_ZOOM_SCALE = 1024;
    private static final int CAMERA_POSITION_SCALE = 4;
    private static final int MAX_MOVES = 250_000;
    private static final int MAX_CAMERAS = 20_000;
    private static final int MAX_CODE_BYTES = 4 * 1024 * 1024;
    private static final int MAX_LIST_BYTES = 16 * 1024 * 1024;

    final long id, seed, created;
    final int columns, rows, mines, preset, mineRate;
    final boolean noGuess;
    final ArrayList<Move> moves = new ArrayList<>();
    final ArrayList<Camera> cameras = new ArrayList<>();
    long elapsed;
    int state = Minefield.READY;
    int undoCount;

    GameRecord(long id, long seed, int columns, int rows, int mines, int preset, int mineRate, boolean noGuess) {
        this.id = id;
        this.seed = seed;
        this.columns = columns;
        this.rows = rows;
        this.mines = mines;
        this.preset = preset;
        this.mineRate = mineRate;
        this.noGuess = noGuess;
        this.created = id;
    }

    private GameRecord(DataInputStream in, int version) throws IOException {
        if (version >= COMPACT_VERSION) {
            id = in.readLong();
            created = id;
            seed = in.readLong();
            columns = readVarInt(in);
            rows = readVarInt(in);
            mines = readVarInt(in);
            preset = in.readUnsignedByte();
            mineRate = in.readUnsignedByte();
            noGuess = (in.readUnsignedByte() & 1) != 0;
            elapsed = readVarLong(in);
            state = in.readUnsignedByte();
            undoCount = version >= VERSION ? readVarInt(in) : 0;
        } else {
            id = in.readLong();
            created = in.readLong();
            seed = in.readLong();
            columns = in.readInt();
            rows = in.readInt();
            mines = in.readInt();
            preset = in.readInt();
            mineRate = in.readInt();
            noGuess = in.readBoolean();
            elapsed = in.readLong();
            state = in.readInt();
            undoCount = 0;
        }
        int min = preset == 3 ? Minefield.MIN_CUSTOM_SIZE : 5;
        int max = preset == 3 ? Minefield.MAX_CUSTOM_SIZE : 100;
        if (preset < 0 || preset > 3 || columns < min || columns > max || rows < min || rows > max
                || mineRate < 0 || mineRate > 99 || elapsed < 0
                || state < Minefield.READY || state > Minefield.LOST
                || undoCount < 0 || undoCount > MAX_UNDO_COUNT)
            throw new IOException("Invalid game record");
        int cells = columns * rows;
        if (mines < 1 || mines >= cells) throw new IOException("Invalid game record");
        if (version >= COMPACT_VERSION) readCompactBody(in, cells);
        else readLegacyBody(in, version, cells);
    }

    private void readLegacyBody(DataInputStream in, int version, int cells) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_MOVES) throw new IOException("Invalid move count");
        for (int i = 0; i < count; i++) {
            int cell = in.readInt();
            boolean flag = in.readBoolean();
            long time = version > LEGACY_VERSION ? in.readLong() : i * LEGACY_MOVE_DELAY;
            boolean hasNoGuessSeed = in.readBoolean();
            long noGuessSeed = hasNoGuessSeed ? in.readLong() : 0;
            if (cell < 0 || cell >= cells || time < 0 || time > MAX_EVENT_TIME)
                throw new IOException("Invalid move");
            moves.add(new Move(flag, cell, time, noGuessSeed, hasNoGuessSeed));
        }
        if (version > LEGACY_VERSION) {
            int countCameras = in.readInt();
            if (countCameras < 0 || countCameras > MAX_CAMERAS) throw new IOException("Invalid camera count");
            long previousTime = -1;
            for (int i = 0; i < countCameras; i++) {
                long time = in.readLong();
                float cameraZoom = in.readFloat();
                float cameraLeft = in.readFloat();
                float cameraTop = in.readFloat();
                if (time < previousTime || time > MAX_EVENT_TIME || !validCamera(cameraZoom, cameraLeft, cameraTop))
                    throw new IOException("Invalid camera sample");
                previousTime = time;
                cameras.add(new Camera(time, cameraZoom, cameraLeft, cameraTop));
            }
        }
    }

    private void readCompactBody(DataInputStream in, int cells) throws IOException {
        int count = readVarInt(in);
        if (count < 0 || count > MAX_MOVES) throw new IOException("Invalid move count");
        long cell = 0;
        long timeUnits = 0;
        for (int i = 0; i < count; i++) {
            cell += unzigzag(readVarInt(in));
            int flags = in.readUnsignedByte();
            timeUnits += unzigzag(readVarInt(in));
            if ((flags & ~3) != 0 || cell < 0 || cell >= cells || timeUnits < 0 || timeUnits > MAX_TIME_UNITS)
                throw new IOException("Invalid move");
            boolean hasNoGuessSeed = (flags & 2) != 0;
            long noGuessSeed = hasNoGuessSeed ? in.readLong() : 0;
            moves.add(new Move((flags & 1) != 0, (int) cell, timeUnits * TIME_UNIT_MILLIS, noGuessSeed,
                    hasNoGuessSeed));
        }
        int countCameras = readVarInt(in);
        if (countCameras < 0 || countCameras > MAX_CAMERAS) throw new IOException("Invalid camera count");
        long cameraUnits = 0, zoom = 0, left = 0, top = 0;
        for (int i = 0; i < countCameras; i++) {
            cameraUnits += readVarInt(in);
            zoom += unzigzag(readVarInt(in));
            left += unzigzag(readVarInt(in));
            top += unzigzag(readVarInt(in));
            if (cameraUnits < 0 || cameraUnits > MAX_TIME_UNITS || zoom <= 0 || zoom > 4_000_000
                    || left < -8_000_000 || left > 8_000_000 || top < -8_000_000 || top > 8_000_000)
                throw new IOException("Invalid camera sample");
            cameras.add(new Camera(cameraUnits * TIME_UNIT_MILLIS, zoom / (float) CAMERA_ZOOM_SCALE,
                    left / (float) CAMERA_POSITION_SCALE, top / (float) CAMERA_POSITION_SCALE));
        }
    }

    private static boolean validCamera(float cameraZoom, float cameraLeft, float cameraTop) {
        return !Float.isNaN(cameraZoom) && !Float.isInfinite(cameraZoom) && cameraZoom > 0
                && !Float.isNaN(cameraLeft) && !Float.isInfinite(cameraLeft)
                && !Float.isNaN(cameraTop) && !Float.isInfinite(cameraTop);
    }

    void addMove(boolean flag, int cell, long time) {
        if (moves.size() < MAX_MOVES) moves.add(new Move(flag, cell, time));
    }

    void addMove(boolean flag, int cell, long time, long noGuessSeed) {
        if (moves.size() < MAX_MOVES) moves.add(new Move(flag, cell, time, noGuessSeed));
    }

    void removeLastMove() {
        if (!moves.isEmpty()) moves.remove(moves.size() - 1);
    }

    void addCamera(long time, float cameraZoom, float cameraLeft, float cameraTop) {
        if (cameras.size() < MAX_CAMERAS) cameras.add(new Camera(time, cameraZoom, cameraLeft, cameraTop));
    }

    void removeLastCamera() {
        if (!cameras.isEmpty()) cameras.remove(cameras.size() - 1);
    }

    // 段界标记与上一条采样完全相同；旧码是均匀采样，不会出现相邻重复，据此区分两种布局。
    static boolean hasCameraMarker(List<Camera> cameras) {
        for (int i = 1; i < cameras.size(); i++)
            if (cameras.get(i).matches(cameras.get(i - 1))) return true;
        return false;
    }

    Camera lastCamera() {
        return cameras.isEmpty() ? null : cameras.get(cameras.size() - 1);
    }

    long lastEventTime() {
        long last = moves.isEmpty() ? 0 : moves.get(moves.size() - 1).time;
        Camera camera = lastCamera();
        return camera == null ? last : Math.max(last, camera.time);
    }

    boolean matches(Minefield field) {
        return field != null && columns == field.columns && rows == field.rows && mines == field.mines
                && preset == field.preset && noGuess == field.noGuess && mineRate == field.mineRate;
    }

    GameRecord copyWithId(long newId) {
        GameRecord copy = new GameRecord(newId, seed, columns, rows, mines, preset, mineRate, noGuess);
        copy.elapsed = elapsed;
        copy.state = state;
        copy.undoCount = undoCount;
        copy.moves.addAll(moves);
        copy.cameras.addAll(cameras);
        return copy;
    }

    String code() {
        try {
            List<GameRecord> single = new ArrayList<>(1);
            single.add(this);
            return Base64.encodeToString(encode(single), Base64.NO_WRAP);
        } catch (IOException error) {
            throw new IllegalStateException("Failed to encode game record", error);
        }
    }

    static GameRecord decodeCode(String text) throws IOException {
        if (text == null) throw new IOException("Missing game code");
        if (text.length() > (long) MAX_CODE_BYTES * 2 + 8) throw new IOException("Game code is too large");
        String compact = longestBase64(text);
        if (compact.length() == 0) throw new IOException("Missing game code");
        ArrayList<GameRecord> records = decode(compact, MAX_CODE_BYTES);
        if (records.size() != 1) throw new IOException("Invalid game code");
        return records.get(0);
    }

    // 论坛复制出来的文本会在码后追加「来自TapTap[ID:…]」，其中的字母数字也是 Base64 字符，只取最长的一段。
    private static String longestBase64(String text) {
        char[] chars = new char[text.length()];
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            char value = text.charAt(i);
            if (!Character.isWhitespace(value)) chars[count++] = value;
        }
        int bestStart = 0;
        int bestLength = 0;
        int start = -1;
        for (int i = 0; i <= count; i++) {
            if (i < count && isBase64Char(chars[i])) {
                if (start < 0) start = i;
            } else if (start >= 0) {
                if (i - start > bestLength) {
                    bestStart = start;
                    bestLength = i - start;
                }
                start = -1;
            }
        }
        return new String(chars, bestStart, bestLength);
    }

    private static boolean isBase64Char(char value) {
        return (value >= 'A' && value <= 'Z') || (value >= 'a' && value <= 'z')
                || (value >= '0' && value <= '9') || value == '+' || value == '/' || value == '=';
    }

    static String encodeList(List<GameRecord> records) throws IOException {
        return Base64.encodeToString(encode(records), Base64.NO_WRAP);
    }

    static ArrayList<GameRecord> decodeList(String text) throws IOException {
        if (text == null || text.length() == 0) return new ArrayList<>();
        return decode(text, MAX_LIST_BYTES);
    }

    private static byte[] encode(List<GameRecord> records) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(bytes);
             DataOutputStream out = new DataOutputStream(deflater)) {
            out.writeInt(VERSION);
            out.writeInt(records.size());
            for (GameRecord record : records) record.write(out);
        }
        return bytes.toByteArray();
    }

    private static ArrayList<GameRecord> decode(String text, int maxBytes) throws IOException {
        if (text.length() > (long) maxBytes * 2 + 8) throw new IOException("Game code is too large");
        // 完整码是补齐过的 Base64，长度必为 4 的倍数；对不上说明复制时被截断了。
        if (text.length() % 4 != 0) throw new IncompleteCodeException();
        byte[] encoded;
        try {
            encoded = Base64.decode(text, Base64.NO_WRAP);
        } catch (IllegalArgumentException error) {
            throw new IOException("Invalid game code", error);
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InflaterInputStream inflater = new InflaterInputStream(new ByteArrayInputStream(encoded))) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = inflater.read(buffer)) != -1) {
                if (bytes.size() + read > maxBytes) throw new IOException("Game code is too large");
                bytes.write(buffer, 0, read);
            }
        } catch (EOFException error) {
            throw new IncompleteCodeException();
        }
        ArrayList<GameRecord> records = new ArrayList<>();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            int version = in.readInt();
            if (version < LEGACY_VERSION || version > VERSION) throw new IOException("Unsupported game code");
            int count = in.readInt();
            if (count < 0 || count > MAX_RECORDS) throw new IOException("Invalid record count");
            for (int i = 0; i < count; i++) records.add(new GameRecord(in, version));
            if (in.read() != -1) throw new IOException("Trailing game code data");
        }
        return records;
    }

    private void write(DataOutputStream out) throws IOException {
        out.writeLong(id);
        out.writeLong(seed);
        writeVarInt(out, columns);
        writeVarInt(out, rows);
        writeVarInt(out, mines);
        out.writeByte(preset);
        out.writeByte(mineRate);
        out.writeByte(noGuess ? 1 : 0);
        writeVarLong(out, elapsed);
        out.writeByte(state);
        writeVarInt(out, undoCount);
        writeVarInt(out, moves.size());
        int previousCell = 0;
        long previousUnits = 0;
        for (Move move : moves) {
            writeVarInt(out, zigzag(move.cell - previousCell));
            previousCell = move.cell;
            out.writeByte((move.flag ? 1 : 0) | (move.hasNoGuessSeed ? 2 : 0));
            long units = Math.round(move.time / (double) TIME_UNIT_MILLIS);
            writeVarInt(out, zigzag((int)(units - previousUnits)));
            previousUnits = units;
            if (move.hasNoGuessSeed) out.writeLong(move.noGuessSeed);
        }
        ArrayList<Camera> sampled = hasCameraMarker(cameras) ? cameras : sampledCameras();
        writeVarInt(out, sampled.size());
        long previousCameraUnits = 0;
        int previousZoom = 0, previousLeft = 0, previousTop = 0;
        for (Camera camera : sampled) {
            long units = Math.round(camera.time / (double) TIME_UNIT_MILLIS);
            writeVarInt(out, (int)(units - previousCameraUnits));
            previousCameraUnits = units;
            int zoom = Math.round(camera.zoom * CAMERA_ZOOM_SCALE);
            int left = Math.round(camera.left * CAMERA_POSITION_SCALE);
            int top = Math.round(camera.top * CAMERA_POSITION_SCALE);
            writeVarInt(out, zigzag(zoom - previousZoom));
            writeVarInt(out, zigzag(left - previousLeft));
            writeVarInt(out, zigzag(top - previousTop));
            previousZoom = zoom;
            previousLeft = left;
            previousTop = top;
        }
    }

    // 回放对 300ms 以内的相机间隔做线性插值，所以码里每 128ms 保留一个采样，
    // 并保留停顿前的最后一个采样，避免回放停在拖动中途的样子。
    private ArrayList<Camera> sampledCameras() {
        if (cameras.size() <= 1) return cameras;
        ArrayList<Camera> sampled = new ArrayList<>();
        for (int i = 0; i < cameras.size(); i++) {
            Camera camera = cameras.get(i);
            boolean idle = i + 1 == cameras.size()
                    || cameras.get(i + 1).time - camera.time > CAMERA_IDLE_MILLIS;
            boolean spaced = sampled.isEmpty()
                    || camera.time - sampled.get(sampled.size() - 1).time >= CAMERA_KEEP_MILLIS;
            if (idle || spaced) sampled.add(camera);
        }
        return sampled;
    }

    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    private static int readVarInt(DataInputStream in) throws IOException {
        int value = 0;
        for (int shift = 0; shift <= 28; shift += 7) {
            int bits = in.readUnsignedByte();
            if (shift == 28 && (bits & 0x70) != 0) throw new IOException("Invalid game code");
            value |= (bits & 0x7F) << shift;
            if ((bits & 0x80) == 0) return value;
        }
        throw new IOException("Invalid game code");
    }

    private static void writeVarLong(DataOutputStream out, long value) throws IOException {
        while ((value & ~0x7FL) != 0) {
            out.writeByte((int)(value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte((int) value);
    }

    private static long readVarLong(DataInputStream in) throws IOException {
        long value = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            int bits = in.readUnsignedByte();
            if (shift == 63 && (bits & 0x7E) != 0) throw new IOException("Invalid game code");
            value |= (long)(bits & 0x7F) << shift;
            if ((bits & 0x80) == 0) return value;
        }
        throw new IOException("Invalid game code");
    }

    private static int zigzag(int value) {
        return (value << 1) ^ (value >> 31);
    }

    private static int unzigzag(int value) {
        return (value >>> 1) ^ -(value & 1);
    }

    static final class IncompleteCodeException extends IOException {
        IncompleteCodeException() {
            super("Incomplete game code");
        }
    }

    static final class Move {
        final boolean flag;
        final int cell;
        final long time; // Milliseconds since the board appeared.
        // Failed no-guess attempts advance the RNG, so the successful seed is stored with the move.
        final long noGuessSeed;
        final boolean hasNoGuessSeed;

        Move(boolean flag, int cell, long time) {
            this(flag, cell, time, 0, false);
        }

        Move(boolean flag, int cell, long time, long noGuessSeed) {
            this(flag, cell, time, noGuessSeed, true);
        }

        private Move(boolean flag, int cell, long time, long noGuessSeed, boolean hasNoGuessSeed) {
            this.flag = flag;
            this.cell = cell;
            this.time = time;
            this.noGuessSeed = noGuessSeed;
            this.hasNoGuessSeed = hasNoGuessSeed;
        }
    }

    static final class Camera {
        final long time; // Milliseconds since the board appeared.
        final float zoom, left, top;

        Camera(long time, float zoom, float left, float top) {
            this.time = time;
            this.zoom = zoom;
            this.left = left;
            this.top = top;
        }

        boolean matches(Camera other) {
            return time == other.time && zoom == other.zoom && left == other.left && top == other.top;
        }
    }
}
