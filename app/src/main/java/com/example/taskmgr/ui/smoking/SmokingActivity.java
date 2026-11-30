package com.example.taskmgr.ui.smoking;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.taskmgr.R;
import com.example.taskmgr.data.dao.SmokingDao;
import com.example.taskmgr.model.SmokingEntry;
import com.example.taskmgr.service.SmokingFacts;
import com.example.taskmgr.service.SmokingStats;
import com.example.taskmgr.util.DbExecutor;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SmokingActivity extends AppCompatActivity {

    private final SimpleDateFormat dateTimeFormat =
        new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
    private SmokingDao dao;
    private TextView tvDaysFree;
    private TextView tvDaysFreeLabel;
    private TextView tvLastSmoked;
    private TextView tvToday;
    private TextView tvTotal;
    private TextView tvAvg;
    private LinearLayout factsContainer;
    private TextView factsEmpty;
    private LinearLayout advancedContainer;
    private LinearLayout historyContainer;
    private TextView historyEmpty;
    private SmokingStats lastStats;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_smoking);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Отказ от курения");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        dao = new SmokingDao(this);

        tvDaysFree = findViewById(R.id.tv_days_free);
        tvDaysFreeLabel = findViewById(R.id.tv_days_free_label);
        tvLastSmoked = findViewById(R.id.tv_last_smoked);
        tvToday = findViewById(R.id.tv_today);
        tvTotal = findViewById(R.id.tv_total);
        tvAvg = findViewById(R.id.tv_avg);
        factsContainer = findViewById(R.id.facts_container);
        factsEmpty = findViewById(R.id.facts_empty);
        advancedContainer = findViewById(R.id.advanced_container);
        historyContainer = findViewById(R.id.history_container);
        historyEmpty = findViewById(R.id.history_empty);

        findViewById(R.id.btn_smoke_now).setOnClickListener(v ->
            addEntry(1, System.currentTimeMillis()));
        findViewById(R.id.btn_add_entry).setOnClickListener(v -> showAddDialog());
        findViewById(R.id.btn_smoking_settings).setOnClickListener(v -> showSettingsDialog());

        load();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_smoking, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_clear_smoking) {
            confirmClearAll();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void load() {
        DbExecutor.run(
            () -> new LoadData(dao.getStats(), dao.getRecent(50)),
            data -> {
                if (data == null) return;
                lastStats = data.stats;
                bindStats(data.stats);
                bindAdvanced(data.stats);
                bindFacts(data.stats);
                bindHistory(data.entries);
            });
    }

    @SuppressWarnings("SetTextI18n")
    private void bindStats(SmokingStats stats) {
        tvDaysFree.setText(String.valueOf(stats.hasData() ? stats.daysWithout : 0));
        tvDaysFreeLabel.setText(daysLabel(stats.hasData() ? stats.daysWithout : 0));
        tvToday.setText(String.valueOf(stats.todaySmoked));
        tvTotal.setText(String.valueOf(stats.totalSmoked));
        tvAvg.setText(String.valueOf(stats.avgPerDay));

        if (stats.lastSmokedAt != null) {
            tvLastSmoked.setText("Последняя сигарета: "
                + dateTimeFormat.format(new Date(stats.lastSmokedAt)));
        } else {
            tvLastSmoked.setText("Записей пока нет");
        }
    }

    private void bindAdvanced(SmokingStats stats) {
        advancedContainer.removeAllViews();
        List<StatRow> rows = buildAdvancedRows(stats);
        for (int i = 0; i < rows.size(); i++) {
            StatRow row = rows.get(i);
            View item = getLayoutInflater()
                .inflate(R.layout.item_smoking_stat, advancedContainer, false);
            TextView label = item.findViewById(R.id.stat_label);
            TextView value = item.findViewById(R.id.stat_value);
            label.setText(row.label());
            value.setText(row.value());
            value.setTextColor(getColor(row.colorRes()));
            advancedContainer.addView(item);

            if (i < rows.size() - 1) {
                View divider = new View(this);
                divider.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp()));
                divider.setBackgroundColor(getColor(R.color.divider));
                advancedContainer.addView(divider);
            }
        }
    }

    private List<StatRow> buildAdvancedRows(SmokingStats stats) {
        List<StatRow> rows = new ArrayList<>();

        boolean priced = stats.hasPricing();
        rows.add(new StatRow("Цена пачки",
            priced ? money(stats.packPrice) + " · " + stats.packSize + " шт." : "не задана",
            priced ? R.color.text_primary : R.color.amber));

        if (priced) {
            rows.add(new StatRow("Цена одной сигареты", money(stats.costPerCigarette),
                R.color.text_primary));
            rows.add(new StatRow("Потрачено всего", money(stats.spentTotal), R.color.raspberry));
            rows.add(new StatRow("Потрачено сегодня", money(stats.spentToday), R.color.raspberry));
            rows.add(new StatRow("Потрачено за неделю", money(stats.spentWeek), R.color.raspberry));
            rows.add(new StatRow("Потрачено за месяц", money(stats.spentMonth), R.color.raspberry));
            rows.add(new StatRow("Сэкономлено с последней сигареты",
                money(stats.savedSinceLast), R.color.neon_green));
            rows.add(new StatRow("Прогноз расходов за год",
                money(stats.projectedYearCost), R.color.amber));
        } else {
            rows.add(new StatRow("Деньги",
                "Укажите цену пачки в настройках", R.color.text_tertiary));
        }

        if (!stats.hasData()) {
            rows.add(new StatRow("Расширенная статистика",
                "Появится после первых записей", R.color.text_tertiary));
            return rows;
        }

        int[] topHours = topHours(stats.byHour, 3);
        String[] hourTitles = {"Пиковый час", "Второй по активности час", "Третий по активности час"};
        for (int i = 0; i < topHours.length; i++) {
            int hour = topHours[i];
            if (hour < 0 || stats.byHour[hour] <= 0) continue;
            rows.add(new StatRow(hourTitles[i],
                hourRange(hour) + " · " + stats.byHour[hour] + " шт.", R.color.neon_green));
        }

        if (stats.peakWeekday >= 0) {
            rows.add(new StatRow("Активный день недели",
                weekdayName(stats.peakWeekday) + " · " + stats.peakWeekdayCount + " шт.",
                R.color.neon_green));
        }

        rows.add(new StatRow("Самый долгий перерыв",
            daysText(stats.longestStreakDays), R.color.neon_green));
        rows.add(new StatRow("Максимум за день", stats.maxPerDay + " шт.", R.color.text_primary));
        rows.add(new StatRow("Средняя запись",
            String.format(Locale.getDefault(), "%.1f шт.", stats.avgPerEntry),
            R.color.text_primary));
        rows.add(new StatRow("Период учёта", daysText(stats.trackedDays), R.color.text_primary));
        rows.add(new StatRow("Записей", String.valueOf(stats.entriesCount), R.color.text_primary));

        return rows;
    }

    private void bindFacts(SmokingStats stats) {
        factsContainer.removeAllViews();
        List<SmokingFacts.Fact> facts = SmokingFacts.build(stats);
        boolean empty = facts.isEmpty();
        factsEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        factsContainer.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) return;

        for (int i = 0; i < facts.size(); i++) {
            SmokingFacts.Fact fact = facts.get(i);
            View item = getLayoutInflater()
                .inflate(R.layout.item_smoking_fact, factsContainer, false);
            TextView title = item.findViewById(R.id.fact_title);
            TextView body = item.findViewById(R.id.fact_body);
            title.setText(fact.title());
            body.setText(fact.body());
            factsContainer.addView(item);

            if (i < facts.size() - 1) {
                View divider = new View(this);
                divider.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp()));
                divider.setBackgroundColor(getColor(R.color.divider));
                factsContainer.addView(divider);
            }
        }
    }

    private void bindHistory(List<SmokingEntry> entries) {
        historyContainer.removeAllViews();
        boolean empty = entries == null || entries.isEmpty();
        historyEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        historyContainer.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) return;

        for (SmokingEntry entry : entries) {
            View item = getLayoutInflater()
                .inflate(R.layout.item_smoking_history, historyContainer, false);
            TextView when = item.findViewById(R.id.history_when);
            TextView note = item.findViewById(R.id.history_note);
            TextView count = item.findViewById(R.id.history_count);

            when.setText(dateTimeFormat.format(new Date(entry.smokedAt)));
            if (entry.note != null && !entry.note.isEmpty()) {
                note.setText(entry.note);
                note.setVisibility(View.VISIBLE);
            } else {
                note.setVisibility(View.GONE);
            }
            String countText = entry.count + " шт.";
            count.setText(countText);

            item.setOnLongClickListener(v -> {
                confirmDelete(entry);
                return true;
            });
            historyContainer.addView(item);
        }
    }

    private void addEntry(int count, long at) {
        DbExecutor.runVoid(() -> dao.insert(new SmokingEntry(at, count)), this::load);
    }

    private void showAddDialog() {
        View view = getLayoutInflater().inflate(R.layout.dialog_add_smoking, null);
        EditText inputCount = view.findViewById(R.id.input_smoke_count);
        com.google.android.material.button.MaterialButton btnWhen =
            view.findViewById(R.id.btn_smoke_when);

        final long[] selectedAt = {System.currentTimeMillis()};
        btnWhen.setText(dateTimeFormat.format(new Date(selectedAt[0])));
        btnWhen.setOnClickListener(v -> pickDateTime(selectedAt, btnWhen));

        new AlertDialog.Builder(this)
            .setTitle("Добавить запись")
            .setView(view)
            .setPositiveButton("Добавить", (d, w) -> {
                int count;
                try {
                    count = Integer.parseInt(inputCount.getText().toString().trim());
                    if (count <= 0) throw new NumberFormatException();
                } catch (NumberFormatException e) {
                    Toast.makeText(this, "Введите количество сигарет", Toast.LENGTH_SHORT).show();
                    return;
                }
                addEntry(count, selectedAt[0]);
            })
            .setNegativeButton("Отмена", null)
            .show();
    }

    private void pickDateTime(long[] selectedAt,
                              com.google.android.material.button.MaterialButton btnWhen) {
        Calendar initial = Calendar.getInstance();
        initial.setTimeInMillis(selectedAt[0]);

        new DatePickerDialog(this, (dateView, year, month, day) -> {
            Calendar picked = Calendar.getInstance();
            picked.setTimeInMillis(selectedAt[0]);
            picked.set(Calendar.YEAR, year);
            picked.set(Calendar.MONTH, month);
            picked.set(Calendar.DAY_OF_MONTH, day);

            new TimePickerDialog(this, (timeView, hour, minute) -> {
                picked.set(Calendar.HOUR_OF_DAY, hour);
                picked.set(Calendar.MINUTE, minute);
                picked.set(Calendar.SECOND, 0);
                picked.set(Calendar.MILLISECOND, 0);
                selectedAt[0] = picked.getTimeInMillis();
                btnWhen.setText(dateTimeFormat.format(new Date(selectedAt[0])));
            }, picked.get(Calendar.HOUR_OF_DAY), picked.get(Calendar.MINUTE), true).show();
        }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH),
            initial.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void confirmDelete(SmokingEntry entry) {
        new AlertDialog.Builder(this)
            .setTitle("Удалить запись?")
            .setMessage(dateTimeFormat.format(new Date(entry.smokedAt))
                + " · " + entry.count + " шт.")
            .setPositiveButton("Удалить", (d, w) ->
                DbExecutor.runVoid(() -> dao.delete(entry.id), this::load))
            .setNegativeButton("Отмена", null)
            .show();
    }

    private void confirmClearAll() {
        new AlertDialog.Builder(this)
            .setTitle("Очистить историю курения?")
            .setMessage("Все записи будут удалены без возможности восстановления.")
            .setPositiveButton("Очистить", (d, w) ->
                DbExecutor.runVoid(() -> dao.deleteAll(), this::load))
            .setNegativeButton("Отмена", null)
            .show();
    }

    private void showSettingsDialog() {
        View view = getLayoutInflater().inflate(R.layout.dialog_smoking_settings, null);
        EditText inputPrice = view.findViewById(R.id.input_pack_price);
        EditText inputSize = view.findViewById(R.id.input_pack_size);

        double price = lastStats != null ? lastStats.packPrice : 0;
        int size = lastStats != null ? lastStats.packSize : 20;
        if (price > 0) inputPrice.setText(trimNumber(price));
        inputSize.setText(String.valueOf(size));

        new AlertDialog.Builder(this)
            .setTitle("Параметры пачки")
            .setView(view)
            .setPositiveButton("Сохранить", (d, w) -> {
                double newPrice = Math.max(0, parseDouble(inputPrice.getText().toString(), 0));
                int newSize = (int) parseDouble(inputSize.getText().toString(), 20);
                if (newSize <= 0) newSize = 20;
                final int finalSize = newSize;
                DbExecutor.runVoid(() -> dao.setPackSettings(newPrice, finalSize), this::load);
            })
            .setNegativeButton("Отмена", null)
            .show();
    }

    private double parseDouble(String raw, double fallback) {
        if (raw == null) return fallback;
        String text = raw.trim().replace(',', '.');
        if (text.isEmpty()) return fallback;
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String trimNumber(double value) {
        if (value == Math.rint(value)) return String.valueOf((long) value);
        return String.format(Locale.getDefault(), "%.2f", value);
    }

    private String money(double value) {
        if (Math.abs(value) >= 100) {
            return String.format(Locale.getDefault(), "%,.0f ₽", value);
        }
        return String.format(Locale.getDefault(), "%.2f ₽", value);
    }

    private String hourRange(int hour) {
        return String.format(Locale.getDefault(), "%02d:00–%02d:00", hour, (hour + 1) % 24);
    }

    private String weekdayName(int index) {
        String[] names = {"Понедельник", "Вторник", "Среда", "Четверг",
            "Пятница", "Суббота", "Воскресенье"};
        return index >= 0 && index < names.length ? names[index] : "—";
    }

    private String daysText(int days) {
        return days + " " + daysWord(days);
    }

    private String daysWord(int days) {
        int mod100 = days % 100;
        int mod10 = days % 10;
        if (mod100 >= 11 && mod100 <= 14) return "дней";
        if (mod10 == 1) return "день";
        if (mod10 >= 2 && mod10 <= 4) return "дня";
        return "дней";
    }

    private int[] topHours(int[] byHour, int count) {
        int[] result = new int[count];
        boolean[] used = new boolean[24];
        for (int k = 0; k < count; k++) {
            int best = -1;
            int bestValue = 0;
            for (int h = 0; h < 24; h++) {
                if (used[h]) continue;
                if (byHour[h] > bestValue) {
                    bestValue = byHour[h];
                    best = h;
                }
            }
            result[k] = best;
            if (best >= 0) used[best] = true;
        }
        return result;
    }

    private String daysLabel(int days) {
        int mod100 = days % 100;
        int mod10 = days % 10;
        if (mod100 >= 11 && mod100 <= 14) return "дней без сигарет";
        if (mod10 == 1) return "день без сигарет";
        if (mod10 >= 2 && mod10 <= 4) return "дня без сигарет";
        return "дней без сигарет";
    }

    private int dp() {
        return (int) getResources().getDisplayMetrics().density;
    }

    private record LoadData(SmokingStats stats, List<SmokingEntry> entries) {
    }

    private record StatRow(String label, String value, int colorRes) {
    }
}
