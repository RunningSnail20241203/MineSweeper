package com.local.minesweeper;

import java.util.ArrayList;
import java.util.List;

final class RecordStoreTest {
    public static void main(String[] args) {
        testSelectBest();
        testCustomOrder();
        testRecent();
        System.out.println("RecordStore ranking, custom order, caps and recent list passed.");
    }

    private static void testSelectBest() {
        ArrayList<GameRecord> source = new ArrayList<>();
        source.add(record(1, 0, false, 9, 11, 10, 0, 100, Minefield.WON));
        source.add(record(2, 1, false, 14, 17, 40, 0, 50, Minefield.WON));
        source.add(record(3, 2, false, 20, 24, 99, 0, 80, Minefield.WON));
        source.add(record(4, 0, true, 9, 11, 10, 0, 40, Minefield.WON));
        source.add(record(5, 1, false, 14, 17, 40, 0, 20, Minefield.LOST));
        source.add(record(6, 3, false, 12, 16, 33, 17, 30, Minefield.WON));

        assertEquals(ids(RecordStore.selectBest(source, RecordStore.TAB_CLASSIC_BEGINNER)),
                new long[] { 1 }, "classic beginner");
        assertEquals(ids(RecordStore.selectBest(source, RecordStore.TAB_CLASSIC_INTERMEDIATE)),
                new long[] { 2 }, "classic intermediate");
        assertEquals(ids(RecordStore.selectBest(source, RecordStore.TAB_CLASSIC_EXPERT)),
                new long[] { 3 }, "classic expert");
        assertEquals(ids(RecordStore.selectBest(source, RecordStore.TAB_CLASSIC_CUSTOM)),
                new long[] { 6 }, "classic custom");
        assertEquals(ids(RecordStore.selectBest(source, RecordStore.TAB_NOGUESS_BEGINNER)),
                new long[] { 4 }, "no guess beginner");
        assertEquals(ids(RecordStore.selectBest(source, RecordStore.TAB_NOGUESS_INTERMEDIATE)),
                new long[0], "no guess intermediate");

        ArrayList<GameRecord> many = new ArrayList<>();
        for (int i = 0; i < 8; i++)
            many.add(record(100 + i, 0, false, 9, 11, 10, 0, 200 - i * 10, Minefield.WON));
        List<GameRecord> limited = RecordStore.selectBest(many, RecordStore.TAB_CLASSIC_BEGINNER);
        if (limited.size() != RecordStore.BEST_PER_PRESET)
            throw new AssertionError("preset pool cap: " + limited.size());
        for (int i = 1; i < limited.size(); i++)
            if (limited.get(i).elapsed < limited.get(i - 1).elapsed)
                throw new AssertionError("preset pool order");
    }

    private static void testCustomOrder() {
        ArrayList<GameRecord> source = new ArrayList<>();
        source.add(record(1, 3, false, 9, 11, 20, 20, 100, Minefield.WON));
        source.add(record(2, 3, false, 14, 17, 60, 20, 120, Minefield.WON));
        source.add(record(3, 3, true, 14, 17, 70, 25, 200, Minefield.WON));
        source.add(record(4, 3, false, 14, 17, 60, 20, 90, Minefield.WON));
        assertEquals(ids(RecordStore.selectBest(source, RecordStore.TAB_CLASSIC_CUSTOM)),
                new long[] { 4, 2, 1 }, "classic custom order");
        assertEquals(ids(RecordStore.selectBest(source, RecordStore.TAB_NOGUESS_CUSTOM)),
                new long[] { 3 }, "no guess custom filter");

        ArrayList<GameRecord> many = new ArrayList<>();
        for (int i = 0; i < 15; i++)
            many.add(record(200 + i, 3, false, 10 + i, 10, 20, 17, 100, Minefield.WON));
        List<GameRecord> limited = RecordStore.selectBest(many, RecordStore.TAB_CLASSIC_CUSTOM);
        if (limited.size() != RecordStore.BEST_CUSTOM)
            throw new AssertionError("custom pool cap: " + limited.size());
        for (int i = 1; i < limited.size(); i++)
            if (RecordStore.compareCustom(limited.get(i - 1), limited.get(i)) > 0)
                throw new AssertionError("custom pool order");
    }

    private static void testRecent() {
        ArrayList<GameRecord> all = new ArrayList<>();
        for (int i = 1; i <= 25; i++)
            all.add(record(i, 0, false, 9, 11, 10, 0, i * 10, Minefield.PLAYING));
        all.add(record(25, 0, false, 9, 11, 10, 0, 10, Minefield.WON));
        List<GameRecord> recent = RecordStore.recentList(all);
        if (recent.size() != RecordStore.MAX_RECENT)
            throw new AssertionError("recent cap: " + recent.size());
        if (recent.get(0).id != 25 || recent.get(1).id != 24
                || recent.get(recent.size() - 1).id != 6)
            throw new AssertionError("recent order or duplicates");
        for (int i = 1; i < recent.size(); i++)
            if (recent.get(i).id >= recent.get(i - 1).id)
                throw new AssertionError("recent not descending or duplicate");
    }

    private static GameRecord record(long id, int preset, boolean noGuess, int columns, int rows, int mines,
                                     int rate, long elapsed, int state) {
        GameRecord record = new GameRecord(id, id * 13 + 7, columns, rows, mines, preset, rate, noGuess);
        record.elapsed = elapsed;
        record.state = state;
        return record;
    }

    private static long[] ids(List<GameRecord> records) {
        long[] ids = new long[records.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = records.get(i).id;
        return ids;
    }

    private static void assertEquals(long[] actual, long[] expected, String label) {
        if (actual.length != expected.length)
            throw new AssertionError(label + " length: " + actual.length + " expected " + expected.length);
        for (int i = 0; i < actual.length; i++)
            if (actual[i] != expected[i])
                throw new AssertionError(label + " index " + i + ": " + actual[i] + " expected " + expected[i]);
    }
}
