package com.example.taskmgr.data.dao;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.taskmgr.data.DatabaseHelper;
import com.example.taskmgr.model.SmokingEntry;
import com.example.taskmgr.service.SmokingStats;
import com.example.taskmgr.util.DateUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class SmokingDao {

    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    private final DatabaseHelper dbHelper;

    public SmokingDao(Context context) {
        this.dbHelper = DatabaseHelper.getInstance(context);
    }

    public long insert(SmokingEntry entry) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("smoked_at", entry.smokedAt);
        cv.put("count", Math.max(1, entry.count));
        if (entry.note != null && !entry.note.isEmpty()) cv.put("note", entry.note);
        else cv.putNull("note");
        return db.insert("smoking_log", null, cv);
    }

    public void delete(long id) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete("smoking_log", "id = ?", new String[]{String.valueOf(id)});
    }

    public void deleteAll() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete("smoking_log", null, null);
    }

    public List<SmokingEntry> getRecent(int limit) {
        List<SmokingEntry> result = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.query("smoking_log", null, null, null, null, null,
            "smoked_at DESC", String.valueOf(limit))) {
            while (c.moveToNext()) result.add(fromCursor(c));
        }
        return result;
    }

    public SmokingStats getStats() {
        SmokingStats s = new SmokingStats();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        long startOfToday = DateUtils.startOfDay(System.currentTimeMillis());

        try (Cursor c = db.rawQuery(
            "SELECT COALESCE(SUM(count), 0), COUNT(*), MIN(smoked_at), MAX(smoked_at) " +
                "FROM smoking_log", null)) {
            if (c.moveToFirst()) {
                s.totalSmoked = c.getInt(0);
                s.entriesCount = c.getInt(1);
                if (!c.isNull(2)) s.firstSmokedAt = c.getLong(2);
                if (!c.isNull(3)) s.lastSmokedAt = c.getLong(3);
            }
        }

        try (Cursor c = db.rawQuery(
            "SELECT COALESCE(SUM(count), 0) FROM smoking_log WHERE smoked_at >= ?",
            new String[]{String.valueOf(startOfToday)})) {
            if (c.moveToFirst()) s.todaySmoked = c.getInt(0);
        }

        long startOfWeek = startOfWeek(startOfToday);
        try (Cursor c = db.rawQuery(
            "SELECT COALESCE(SUM(count), 0) FROM smoking_log WHERE smoked_at >= ?",
            new String[]{String.valueOf(startOfWeek)})) {
            if (c.moveToFirst()) s.weekSmoked = c.getInt(0);
        }

        long startOfMonth = startOfMonth(startOfToday);
        try (Cursor c = db.rawQuery(
            "SELECT COALESCE(SUM(count), 0) FROM smoking_log WHERE smoked_at >= ?",
            new String[]{String.valueOf(startOfMonth)})) {
            if (c.moveToFirst()) s.monthSmoked = c.getInt(0);
        }

        try (Cursor c = db.rawQuery(
            "SELECT COALESCE(MAX(day_total), 0) FROM (" +
                "  SELECT SUM(count) AS day_total FROM smoking_log" +
                "  GROUP BY date(smoked_at / 1000, 'unixepoch', 'localtime')" +
                ")", null)) {
            if (c.moveToFirst()) s.maxPerDay = c.getInt(0);
        }

        try (Cursor c = db.rawQuery(
            "SELECT CAST(strftime('%H', smoked_at / 1000, 'unixepoch', 'localtime') AS INTEGER) AS h, " +
                "SUM(count) FROM smoking_log GROUP BY h", null)) {
            while (c.moveToNext()) {
                int hour = c.getInt(0);
                if (hour >= 0 && hour < 24) s.byHour[hour] = c.getInt(1);
            }
        }

        try (Cursor c = db.rawQuery(
            "SELECT CAST(strftime('%w', smoked_at / 1000, 'unixepoch', 'localtime') AS INTEGER) AS w, " +
                "SUM(count) FROM smoking_log GROUP BY w", null)) {
            while (c.moveToNext()) {
                int weekday = c.getInt(0);
                int index = (weekday + 6) % 7;
                if (index >= 0 && index < 7) s.byWeekday[index] = c.getInt(1);
            }
        }

        for (int h = 0; h < 24; h++) {
            if (s.byHour[h] > s.peakHourCount) {
                s.peakHourCount = s.byHour[h];
                s.peakHour = h;
            }
        }
        for (int d = 0; d < 7; d++) {
            if (s.byWeekday[d] > s.peakWeekdayCount) {
                s.peakWeekdayCount = s.byWeekday[d];
                s.peakWeekday = d;
            }
        }

        int maxGap = 0;
        long previousDay = -1;
        try (Cursor c = db.rawQuery(
            "SELECT MIN(smoked_at) FROM smoking_log " +
                "GROUP BY date(smoked_at / 1000, 'unixepoch', 'localtime') " +
                "ORDER BY MIN(smoked_at)", null)) {
            while (c.moveToNext()) {
                long day = DateUtils.startOfDay(c.getLong(0));
                if (previousDay >= 0) {
                    int gap = (int) Math.max(0,
                        Math.round((day - previousDay) / (double) DAY_MS) - 1);
                    if (gap > maxGap) maxGap = gap;
                }
                previousDay = day;
            }
        }

        if (s.lastSmokedAt != null) {
            long lastDay = DateUtils.startOfDay(s.lastSmokedAt);
            s.daysWithout = (int) Math.max(0,
                Math.round((startOfToday - lastDay) / (double) DAY_MS));
        }
        s.longestStreakDays = Math.max(maxGap, s.daysWithout);

        if (s.firstSmokedAt != null) {
            long firstDay = DateUtils.startOfDay(s.firstSmokedAt);
            s.trackedDays = (int) Math.max(1,
                Math.round((startOfToday - firstDay) / (double) DAY_MS) + 1);
            s.avgPerDay = Math.round((float) s.totalSmoked / s.trackedDays);
        }
        if (s.entriesCount > 0) {
            s.avgPerEntry = (double) s.totalSmoked / s.entriesCount;
        }

        s.packSize = getPackSize();
        s.packPrice = getPackPrice();
        s.costPerCigarette = s.packSize > 0 ? s.packPrice / s.packSize : 0;
        if (s.hasPricing()) {
            s.spentTotal = s.totalSmoked * s.costPerCigarette;
            s.spentToday = s.todaySmoked * s.costPerCigarette;
            s.spentWeek = s.weekSmoked * s.costPerCigarette;
            s.spentMonth = s.monthSmoked * s.costPerCigarette;
            s.savedSinceLast = s.daysWithout * (double) s.avgPerDay * s.costPerCigarette;
            s.projectedYearCost = s.avgPerDay * 365.0 * s.costPerCigarette;
        }

        return s;
    }

    public double getPackPrice() {
        String raw = getSetting("smoking_pack_price");
        if (raw == null) return 0;
        try {
            return Math.max(0, Double.parseDouble(raw));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public int getPackSize() {
        String raw = getSetting("smoking_pack_size");
        if (raw == null) return 20;
        try {
            int size = Integer.parseInt(raw);
            return size > 0 ? size : 20;
        } catch (NumberFormatException e) {
            return 20;
        }
    }

    public void setPackSettings(double price, int size) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        putSetting(db, "smoking_pack_price", String.valueOf(Math.max(0, price)));
        putSetting(db, "smoking_pack_size", String.valueOf(size > 0 ? size : 20));
    }

    private void putSetting(SQLiteDatabase db, String key, String value) {
        ContentValues cv = new ContentValues();
        cv.put("`key`", key);
        cv.put("value", value);
        db.insertWithOnConflict("app_settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private String getSetting(String key) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
            "SELECT value FROM app_settings WHERE `key` = ?", new String[]{key})) {
            if (c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        }
        return null;
    }

    private static long startOfWeek(long startOfToday) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(startOfToday);
        int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
        int daysFromMonday = (dayOfWeek + 5) % 7;
        cal.add(Calendar.DAY_OF_MONTH, -daysFromMonday);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private static long startOfMonth(long startOfToday) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(startOfToday);
        cal.set(Calendar.DAY_OF_MONTH, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private SmokingEntry fromCursor(Cursor c) {
        SmokingEntry e = new SmokingEntry();
        e.id = c.getLong(c.getColumnIndexOrThrow("id"));
        e.smokedAt = c.getLong(c.getColumnIndexOrThrow("smoked_at"));
        e.count = c.getInt(c.getColumnIndexOrThrow("count"));
        int noteIdx = c.getColumnIndex("note");
        if (noteIdx >= 0 && !c.isNull(noteIdx)) e.note = c.getString(noteIdx);
        return e;
    }
}
