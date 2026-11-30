package com.example.taskmgr.service;

public class SmokingStats {

    public int entriesCount;
    public int totalSmoked;
    public int todaySmoked;
    public int weekSmoked;
    public int monthSmoked;
    public int maxPerDay;
    public int avgPerDay;
    public int daysWithout;
    public int trackedDays;
    public int longestStreakDays;
    public Long firstSmokedAt;
    public Long lastSmokedAt;

    public double avgPerEntry;

    public int[] byHour = new int[24];
    public int[] byWeekday = new int[7];
    public int peakHour = -1;
    public int peakHourCount;
    public int peakWeekday = -1;
    public int peakWeekdayCount;

    public double packPrice;
    public int packSize = 20;
    public double costPerCigarette;
    public double spentTotal;
    public double spentToday;
    public double spentWeek;
    public double spentMonth;
    public double savedSinceLast;
    public double projectedYearCost;

    public boolean hasData() {
        return entriesCount > 0;
    }

    public boolean hasPricing() {
        return packPrice > 0 && packSize > 0;
    }
}
