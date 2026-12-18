package com.local.minesweeper;

import android.content.SharedPreferences;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class RecordStore {
    static final int MAX_RECENT = 20;
    static final int BEST_PER_PRESET = 5;
    static final int BEST_CUSTOM = 10;
    static final int TAB_RECENT = 0,
            TAB_CLASSIC_BEGINNER = 1, TAB_CLASSIC_INTERMEDIATE = 2,
            TAB_CLASSIC_EXPERT = 3, TAB_CLASSIC_CUSTOM = 4,
            TAB_NOGUESS_BEGINNER = 5, TAB_NOGUESS_INTERMEDIATE = 6,
            TAB_NOGUESS_EXPERT = 7, TAB_NOGUESS_CUSTOM = 8;

    private static final String KEY_CURRENT = "current";
    private static final String KEY_RECENT = "recent";
    private static final String KEY_CUSTOM_LEGACY = "best_custom";
    private static final String KEY_VERSION = "storeVersion";
    private static final String CONTENT_PREFIX = "record_";
    private static final String LEGACY_RECORDS = "records";
    private static final String LEGACY_CURRENT = "currentRecord";

    private final SharedPreferences prefs;

    RecordStore(SharedPreferences prefs) {
        this.prefs = prefs;
        migrateLegacy();
    }

    private void migrateLegacy() {
        if (!prefs.contains(KEY_VERSION)) {
            String legacy = prefs.getString(LEGACY_RECORDS, null);
            if (legacy == null) {
                prefs.edit().putInt(KEY_VERSION, 2).apply();
                return;
            }
            try {
                List<GameRecord> records = GameRecord.decodeList(legacy);
                long currentId = prefs.getLong(LEGACY_CURRENT, 0);
                for (GameRecord record : records) {
                    if (record.id == currentId) {
                        putCurrent(record);
                        if (record.state == Minefield.WON) insertBest(record);
                    } else {
                        archive(record);
                    }
                }
                prefs.edit().remove(LEGACY_RECORDS).remove(LEGACY_CURRENT).putInt(KEY_VERSION, 2).apply();
            } catch (IOException | RuntimeException error) {
                Log.w("MineSweeper", "Failed to migrate records", error);
            }
            return;
        }
        if (prefs.getInt(KEY_VERSION, 0) < 2) {
            migrateCustomPool();
            prefs.edit().putInt(KEY_VERSION, 2).apply();
        }
    }

    private void migrateCustomPool() {
        ArrayList<Entry> legacy = parsePoolString(prefs.getString(KEY_CUSTOM_LEGACY, ""), true);
        if (legacy.isEmpty()) return;
        ArrayList<Entry> classic = new ArrayList<>();
        ArrayList<Entry> noguess = new ArrayList<>();
        for (Entry entry : legacy) {
            GameRecord record = loadContent(entry.id);
            if (record == null) continue;
            ArrayList<Entry> target = record.noGuess ? noguess : classic;
            if (target.size() < BEST_CUSTOM) target.add(entry);
        }
        prefs.edit().putString(customKey(false), formatPool(classic, true))
                .putString(customKey(true), formatPool(noguess, true))
                .remove(KEY_CUSTOM_LEGACY).apply();
    }

    void putCurrent(GameRecord record) {
        try {
            prefs.edit().putString(KEY_CURRENT, record.code()).apply();
        } catch (RuntimeException error) {
            Log.w("MineSweeper", "Failed to save current record", error);
        }
    }

    void clearCurrent() {
        prefs.edit().remove(KEY_CURRENT).apply();
    }

    GameRecord loadCurrent() {
        String code = prefs.getString(KEY_CURRENT, null);
        if (code == null) return null;
        try {
            return GameRecord.decodeCode(code);
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }

    void archive(GameRecord record) {
        if (record == null) return;
        saveContent(record);
        ArrayList<Long> recent = parseIds(prefs.getString(KEY_RECENT, ""));
        recent.remove(Long.valueOf(record.id));
        recent.add(0, record.id);
        while (recent.size() > MAX_RECENT) recent.remove(recent.size() - 1);
        prefs.edit().putString(KEY_RECENT, joinIds(recent)).apply();
        if (record.state == Minefield.WON) insertBest(record);
        cleanup(0);
    }

    void removeFromRecent(long id) {
        ArrayList<Long> recent = parseIds(prefs.getString(KEY_RECENT, ""));
        if (recent.remove(Long.valueOf(id))) {
            prefs.edit().putString(KEY_RECENT, joinIds(recent)).apply();
        }
    }

    void insertBest(GameRecord record) {
        if (record == null || record.state != Minefield.WON || record.preset < 0 || record.preset > 3) return;
        boolean custom = record.preset == 3;
        int rate = recordRate(record);
        if (custom && (rate < 1 || rate > 99)) return;
        if (!saveContent(record)) return;
        String key = custom ? customKey(record.noGuess) : poolKey(record.preset, record.noGuess);
        ArrayList<Entry> entries = parsePool(key, custom);
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).id == record.id) entries.remove(i);
        }
        Entry entry = new Entry(record.id, record.elapsed, record.columns, record.rows, rate);
        entries.add(entry);
        if (custom) entries.sort(RecordStore::compareCustomEntry);
        else entries.sort(RecordStore::compareElapsedEntry);
        while (entries.size() > (custom ? BEST_CUSTOM : BEST_PER_PRESET))
            entries.remove(entries.size() - 1);
        prefs.edit().putString(key, formatPool(entries, custom)).apply();
        cleanup(record.id);
    }

    long bestTime(int preset, boolean noGuess) {
        if (preset < 0 || preset > 2) return -1;
        ArrayList<Entry> entries = parsePool(poolKey(preset, noGuess), false);
        return entries.isEmpty() ? -1 : entries.get(0).elapsed;
    }

    long bestCustomTime(int columns, int rows, int rate, boolean noGuess) {
        ArrayList<Entry> entries = parsePool(customKey(noGuess), true);
        for (Entry entry : entries) {
            if (entry.columns == columns && entry.rows == rows && entry.rate == rate) return entry.elapsed;
        }
        return -1;
    }

    long nextId(long candidate) {
        long max = candidate;
        for (long id : parseIds(prefs.getString(KEY_RECENT, ""))) max = Math.max(max, id + 1);
        for (int preset = 0; preset <= 2; preset++) {
            for (int mode = 0; mode < 2; mode++) {
                for (Entry entry : parsePool(poolKey(preset, mode == 1), false))
                    max = Math.max(max, entry.id + 1);
            }
        }
        for (Entry entry : parsePool(customKey(false), true)) max = Math.max(max, entry.id + 1);
        for (Entry entry : parsePool(customKey(true), true)) max = Math.max(max, entry.id + 1);
        return max;
    }

    ArrayList<GameRecord> loadTab(int tab, GameRecord current) {
        if (tab == TAB_RECENT) {
            ArrayList<GameRecord> list = new ArrayList<>();
            long currentId = current == null ? 0 : current.id;
            for (long id : parseIds(prefs.getString(KEY_RECENT, ""))) {
                if (id == currentId) continue;
                GameRecord record = loadContent(id);
                if (record != null) list.add(record);
            }
            if (current != null) list.add(current.copyWithId(current.id));
            return recentList(list);
        }
        boolean noGuess = tab >= TAB_NOGUESS_BEGINNER;
        int offset = noGuess ? tab - TAB_NOGUESS_BEGINNER : tab - TAB_CLASSIC_BEGINNER;
        ArrayList<GameRecord> source = offset == 3
                ? loadPoolRecords(customKey(noGuess), true)
                : loadPoolRecords(offset, noGuess);
        return selectBest(source, tab);
    }

    static ArrayList<GameRecord> recentList(List<GameRecord> records) {
        ArrayList<GameRecord> sorted = new ArrayList<>(records);
        sorted.sort((a, b) -> Long.compare(b.id, a.id));
        ArrayList<GameRecord> result = new ArrayList<>();
        HashSet<Long> seen = new HashSet<>();
        for (GameRecord record : sorted) {
            if (!seen.add(record.id)) continue;
            result.add(record);
            if (result.size() >= MAX_RECENT) break;
        }
        return result;
    }

    static ArrayList<GameRecord> selectBest(List<GameRecord> source, int tab) {
        ArrayList<GameRecord> result = new ArrayList<>();
        boolean noGuess = tab >= TAB_NOGUESS_BEGINNER;
        int offset = noGuess ? tab - TAB_NOGUESS_BEGINNER : tab - TAB_CLASSIC_BEGINNER;
        for (GameRecord record : source) {
            if (record.state != Minefield.WON || record.noGuess != noGuess) continue;
            boolean match = offset == 3 ? record.preset == 3 : record.preset == offset;
            if (match) result.add(record);
        }
        if (offset == 3) {
            result.sort(RecordStore::compareCustom);
            while (result.size() > BEST_CUSTOM) result.remove(result.size() - 1);
        } else {
            result.sort(RecordStore::compareElapsed);
            while (result.size() > BEST_PER_PRESET) result.remove(result.size() - 1);
        }
        return result;
    }

    static int compareElapsed(GameRecord a, GameRecord b) {
        int order = Long.compare(a.elapsed, b.elapsed);
        return order != 0 ? order : Long.compare(a.id, b.id);
    }

    static int compareCustom(GameRecord a, GameRecord b) {
        int order = Integer.compare(b.columns * b.rows, a.columns * a.rows);
        if (order != 0) return order;
        order = Integer.compare(recordRate(b), recordRate(a));
        if (order != 0) return order;
        order = Long.compare(a.elapsed, b.elapsed);
        return order != 0 ? order : Long.compare(a.id, b.id);
    }

    static int recordRate(GameRecord record) {
        return record.mineRate >= 1 && record.mineRate <= 99 ? record.mineRate
                : Minefield.rateForMines(record.columns, record.rows, record.mines);
    }

    private static int compareElapsedEntry(Entry a, Entry b) {
        int order = Long.compare(a.elapsed, b.elapsed);
        return order != 0 ? order : Long.compare(a.id, b.id);
    }

    private static int compareCustomEntry(Entry a, Entry b) {
        int order = Integer.compare(b.columns * b.rows, a.columns * a.rows);
        if (order != 0) return order;
        order = Integer.compare(b.rate, a.rate);
        if (order != 0) return order;
        order = Long.compare(a.elapsed, b.elapsed);
        return order != 0 ? order : Long.compare(a.id, b.id);
    }

    private ArrayList<GameRecord> loadPoolRecords(int preset, boolean noGuess) {
        return loadPoolRecords(poolKey(preset, noGuess), false);
    }

    private ArrayList<GameRecord> loadPoolRecords(String key, boolean custom) {
        ArrayList<GameRecord> result = new ArrayList<>();
        for (Entry entry : parsePool(key, custom)) {
            GameRecord record = loadContent(entry.id);
            if (record != null) result.add(record);
        }
        return result;
    }

    private GameRecord loadContent(long id) {
        String code = prefs.getString(CONTENT_PREFIX + id, null);
        if (code == null) return null;
        try {
            return GameRecord.decodeCode(code);
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }

    private boolean saveContent(GameRecord record) {
        try {
            prefs.edit().putString(CONTENT_PREFIX + record.id, record.code()).apply();
            return true;
        } catch (RuntimeException error) {
            Log.w("MineSweeper", "Failed to save record", error);
            return false;
        }
    }

    private void cleanup(long keepId) {
        Set<Long> referenced = new HashSet<>(parseIds(prefs.getString(KEY_RECENT, "")));
        for (int preset = 0; preset <= 2; preset++) {
            for (int mode = 0; mode < 2; mode++) {
                for (Entry entry : parsePool(poolKey(preset, mode == 1), false)) referenced.add(entry.id);
            }
        }
        for (Entry entry : parsePool(customKey(false), true)) referenced.add(entry.id);
        for (Entry entry : parsePool(customKey(true), true)) referenced.add(entry.id);
        if (keepId != 0) referenced.add(keepId);
        ArrayList<String> stale = new ArrayList<>();
        for (String key : prefs.getAll().keySet()) {
            if (!key.startsWith(CONTENT_PREFIX)) continue;
            long id;
            try {
                id = Long.parseLong(key.substring(CONTENT_PREFIX.length()));
            } catch (NumberFormatException error) {
                continue;
            }
            if (!referenced.contains(id)) stale.add(key);
        }
        if (stale.isEmpty()) return;
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : stale) editor.remove(key);
        editor.apply();
    }

    private static String poolKey(int preset, boolean noGuess) {
        return "best_" + preset + (noGuess ? "_1" : "_0");
    }

    private static String customKey(boolean noGuess) {
        return noGuess ? "best_custom_1" : "best_custom_0";
    }

    private static ArrayList<Long> parseIds(String value) {
        ArrayList<Long> ids = new ArrayList<>();
        if (value == null || value.isEmpty()) return ids;
        for (String part : value.split(",")) {
            if (part.isEmpty()) continue;
            try {
                ids.add(Long.parseLong(part));
            } catch (NumberFormatException ignored) {
            }
        }
        return ids;
    }

    private static String joinIds(List<Long> ids) {
        StringBuilder builder = new StringBuilder();
        for (Long id : ids) {
            if (builder.length() > 0) builder.append(',');
            builder.append(id);
        }
        return builder.toString();
    }

    private ArrayList<Entry> parsePool(String key, boolean custom) {
        return parsePoolString(prefs.getString(key, ""), custom);
    }

    private static ArrayList<Entry> parsePoolString(String value, boolean custom) {
        ArrayList<Entry> entries = new ArrayList<>();
        if (value == null || value.isEmpty()) return entries;
        for (String part : value.split(",")) {
            if (part.isEmpty()) continue;
            String[] fields = part.split(":");
            try {
                if (custom) {
                    if (fields.length != 5) continue;
                    entries.add(new Entry(Long.parseLong(fields[0]), Long.parseLong(fields[4]),
                            Integer.parseInt(fields[1]), Integer.parseInt(fields[2]),
                            Integer.parseInt(fields[3])));
                } else {
                    if (fields.length != 2) continue;
                    entries.add(new Entry(Long.parseLong(fields[0]), Long.parseLong(fields[1]), 0, 0, 0));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return entries;
    }

    private static String formatPool(List<Entry> entries, boolean custom) {
        StringBuilder builder = new StringBuilder();
        for (Entry entry : entries) {
            if (builder.length() > 0) builder.append(',');
            builder.append(entry.id).append(':');
            if (custom) {
                builder.append(entry.columns).append(':').append(entry.rows).append(':')
                        .append(entry.rate).append(':').append(entry.elapsed);
            } else {
                builder.append(entry.elapsed);
            }
        }
        return builder.toString();
    }

    private static final class Entry {
        final long id, elapsed;
        final int columns, rows, rate;

        Entry(long id, long elapsed, int columns, int rows, int rate) {
            this.id = id;
            this.elapsed = elapsed;
            this.columns = columns;
            this.rows = rows;
            this.rate = rate;
        }
    }
}
