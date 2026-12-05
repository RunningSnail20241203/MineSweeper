package com.local.minesweeper;

import android.util.Base64;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

final class GameRecord {
    static final int MAX_RECORDS = 10;
    private static final int VERSION = 1;
    private static final int MAX_MOVES = 250_000;
    private static final int MAX_CODE_BYTES = 4 * 1024 * 1024;
    private static final int MAX_LIST_BYTES = 16 * 1024 * 1024;

    final long id, seed, created;
    final int columns, rows, mines, preset, mineRate;
    final boolean noGuess;
    final ArrayList<Move> moves = new ArrayList<>();
    long elapsed;
    int state = Minefield.READY;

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

    private GameRecord(DataInputStream in) throws IOException {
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
        int min = preset == 3 ? Minefield.MIN_CUSTOM_SIZE : 5;
        int max = preset == 3 ? Minefield.MAX_CUSTOM_SIZE : 100;
        int cells = columns * rows;
        if (preset < 0 || preset > 3 || columns < min || columns > max || rows < min || rows > max
                || mines < 1 || mines >= cells || mineRate < 0 || mineRate > 99
                || elapsed < 0 || state < Minefield.READY || state > Minefield.LOST)
            throw new IOException("Invalid game record");
        int count = in.readInt();
        if (count < 0 || count > MAX_MOVES) throw new IOException("Invalid move count");
        for (int i = 0; i < count; i++) {
            int cell = in.readInt();
            boolean flag = in.readBoolean();
            boolean hasNoGuessSeed = in.readBoolean();
            long noGuessSeed = hasNoGuessSeed ? in.readLong() : 0;
            if (cell < 0 || cell >= cells) throw new IOException("Invalid move cell");
            moves.add(new Move(flag, cell, noGuessSeed, hasNoGuessSeed));
        }
    }

    void addMove(boolean flag, int cell) {
        if (moves.size() < MAX_MOVES) moves.add(new Move(flag, cell));
    }

    void addMove(boolean flag, int cell, long noGuessSeed) {
        if (moves.size() < MAX_MOVES) moves.add(new Move(flag, cell, noGuessSeed));
    }

    boolean matches(Minefield field) {
        return field != null && columns == field.columns && rows == field.rows && mines == field.mines
                && preset == field.preset && noGuess == field.noGuess && mineRate == field.mineRate;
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
        StringBuilder compact = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char value = text.charAt(i);
            if (!Character.isWhitespace(value)) compact.append(value);
        }
        if (compact.length() == 0) throw new IOException("Missing game code");
        ArrayList<GameRecord> records = decode(compact.toString(), MAX_CODE_BYTES);
        if (records.size() != 1) throw new IOException("Invalid game code");
        return records.get(0);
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
        }
        ArrayList<GameRecord> records = new ArrayList<>();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            if (in.readInt() != VERSION) throw new IOException("Unsupported game code");
            int count = in.readInt();
            if (count < 0 || count > MAX_RECORDS) throw new IOException("Invalid record count");
            for (int i = 0; i < count; i++) records.add(new GameRecord(in));
            if (in.read() != -1) throw new IOException("Trailing game code data");
        }
        return records;
    }

    private void write(DataOutputStream out) throws IOException {
        out.writeLong(id);
        out.writeLong(created);
        out.writeLong(seed);
        out.writeInt(columns);
        out.writeInt(rows);
        out.writeInt(mines);
        out.writeInt(preset);
        out.writeInt(mineRate);
        out.writeBoolean(noGuess);
        out.writeLong(elapsed);
        out.writeInt(state);
        out.writeInt(moves.size());
        for (Move move : moves) {
            out.writeInt(move.cell);
            out.writeBoolean(move.flag);
            out.writeBoolean(move.hasNoGuessSeed);
            if (move.hasNoGuessSeed) out.writeLong(move.noGuessSeed);
        }
    }

    static final class Move {
        final boolean flag;
        final int cell;
        // Failed no-guess attempts advance the RNG, so the successful seed is stored with the move.
        final long noGuessSeed;
        final boolean hasNoGuessSeed;

        Move(boolean flag, int cell) {
            this(flag, cell, 0, false);
        }

        Move(boolean flag, int cell, long noGuessSeed) {
            this(flag, cell, noGuessSeed, true);
        }

        private Move(boolean flag, int cell, long noGuessSeed, boolean hasNoGuessSeed) {
            this.flag = flag;
            this.cell = cell;
            this.noGuessSeed = noGuessSeed;
            this.hasNoGuessSeed = hasNoGuessSeed;
        }
    }
}
