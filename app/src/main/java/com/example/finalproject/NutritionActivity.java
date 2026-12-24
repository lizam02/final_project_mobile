package com.example.finalproject;

import android.app.AlertDialog;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class NutritionActivity extends AppCompatActivity {
    private DatabaseHelper helper;
    private SQLiteDatabase db;
    private Spinner petSpinner;
    private LinearLayout normContainer, feedingsContainer;
    private TextView normEmpty;
    private final ArrayList<Long> petIds = new ArrayList<>();
    private long selectedPetId = -1;
    private boolean spinnerReady = false;

    private String today() { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()); }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_nutrition);
        helper = new DatabaseHelper(this);
        db = helper.getWritableDatabase();
        petSpinner = findViewById(R.id.spinnerPets);
        normContainer = findViewById(R.id.normContainer);
        feedingsContainer = findViewById(R.id.feedingsContainer);
        normEmpty = findViewById(R.id.tvNormEmpty);

        petSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < petIds.size()) {
                    selectedPetId = petIds.get(position);
                    PetSelection.set(NutritionActivity.this, selectedPetId);
                    loadToday();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        findViewById(R.id.btnSetNorm).setOnClickListener(v -> showNormDialog());
        findViewById(R.id.btnAddFood).setOnClickListener(v -> showAddFoodDialog());
        findViewById(R.id.btnAddFeeding).setOnClickListener(v -> showFeedingDialog());
        Navigation.setup(this, 1);
        loadPets();
    }

    @Override protected void onResume() { super.onResume(); if (petSpinner != null) loadPets(); }

    private void loadPets() {
        long wanted = PetSelection.get(this);
        petIds.clear();
        ArrayList<String> names = new ArrayList<>();
        Cursor c = db.rawQuery("SELECT pet_id,name FROM pets ORDER BY name COLLATE NOCASE", null);
        while (c.moveToNext()) { petIds.add(c.getLong(0)); names.add(c.getString(1)); }
        c.close();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        petSpinner.setAdapter(adapter);
        if (petIds.isEmpty()) { selectedPetId = -1; clearData("Сначала добавь питомца в разделе «Питомцы»"); return; }
        int pos = 0;
        for (int i = 0; i < petIds.size(); i++) if (petIds.get(i) == wanted) { pos = i; break; }
        if (wanted == -1 || !petIds.contains(wanted)) PetSelection.set(this, petIds.get(pos));
        petSpinner.setSelection(pos);
        selectedPetId = petIds.get(pos);
        loadToday();
    }

    private void clearData(String message) {
        normContainer.removeAllViews(); feedingsContainer.removeAllViews();
        normEmpty.setText(message); normEmpty.setVisibility(View.VISIBLE);
    }

    private void loadToday() {
        if (selectedPetId == -1) return;
        normContainer.removeAllViews(); feedingsContainer.removeAllViews();
        Cursor c = db.rawQuery("SELECT f.name,f.unit,ni.food_id,ni.amount FROM daily_norm_items ni " +
                "JOIN daily_norms n ON n.norm_id=ni.norm_id JOIN foods f ON f.food_id=ni.food_id " +
                "WHERE n.pet_id=? AND n.norm_date=? ORDER BY f.name",
                new String[]{String.valueOf(selectedPetId), today()});
        boolean hasNorm = false;
        while (c.moveToNext()) {
            hasNorm = true;
            String name = c.getString(0), unit = c.getString(1);
            long foodId = c.getLong(2); double planned = c.getDouble(3);
            Cursor eatenCursor = db.rawQuery("SELECT COALESCE(SUM(amount),0) FROM feedings " +
                    "WHERE pet_id=? AND food_id=? AND substr(feeding_datetime,1,10)=?",
                    new String[]{String.valueOf(selectedPetId), String.valueOf(foodId), today()});
            double eaten = eatenCursor.moveToFirst() ? eatenCursor.getDouble(0) : 0;
            eatenCursor.close();
            String unitText = unit.equals("g") ? "г" : "шт.";
            double remaining = planned - eaten;
            TextView line = makeText(name + "\nСъедено: " + fmt(eaten) + " / " + fmt(planned) + " " + unitText +
                    "\nОсталось: " + fmt(remaining) + " " + unitText, 14, true);
            line.setPadding(0, dp(7), 0, dp(9));
            normContainer.addView(line);
        }
        c.close();
        normEmpty.setVisibility(hasNorm ? View.GONE : View.VISIBLE);

        Cursor feed = db.rawQuery("SELECT g.feeding_id,f.name,f.unit,g.amount,g.feeding_datetime FROM feedings g " +
                "JOIN foods f ON f.food_id=g.food_id WHERE g.pet_id=? AND substr(g.feeding_datetime,1,10)=? " +
                "ORDER BY g.feeding_datetime DESC",
                new String[]{String.valueOf(selectedPetId), today()});
        boolean hasFeedings = false;
        while (feed.moveToNext()) {
            hasFeedings = true;
            long feedingId = feed.getLong(0);
            String time = feed.getString(4).length() >= 16 ? feed.getString(4).substring(11,16) : "";
            String unit = feed.getString(2).equals("g") ? " г" : " шт.";
            TextView row = makeText(time + "  ·  " + feed.getString(1) + " — " + fmt(feed.getDouble(3)) + unit, 14, false);
            row.setPadding(0, dp(9), 0, dp(9));
            row.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this).setMessage("Удалить эту запись кормления?")
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Удалить", (d,w) -> { db.delete("feedings", "feeding_id=?", new String[]{String.valueOf(feedingId)}); loadToday(); })
                        .show();
                return true;
            });
            feedingsContainer.addView(row);
            View divider = new View(this); divider.setBackgroundColor(getColor(R.color.cf_border));
            feedingsContainer.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        feed.close();
        if (!hasFeedings) feedingsContainer.addView(makeText("Сегодня кормлений пока нет", 14, false));
    }

    private long getTodayNormId() {
        Cursor c = db.rawQuery("SELECT norm_id FROM daily_norms WHERE pet_id=? AND norm_date=?",
                new String[]{String.valueOf(selectedPetId), today()});
        if (c.moveToFirst()) { long id = c.getLong(0); c.close(); return id; }
        c.close();
        ContentValues values = new ContentValues(); values.put("pet_id", selectedPetId); values.put("norm_date", today());
        return db.insertOrThrow("daily_norms", null, values);
    }

    private void showNormDialog() {
        if (selectedPetId == -1) { toast("Сначала добавь питомца"); return; }
        ArrayList<Long> ids = new ArrayList<>(); ArrayList<String> labels = new ArrayList<>();
        Cursor c = db.rawQuery("SELECT food_id,name,unit FROM foods ORDER BY name", null);
        while (c.moveToNext()) { ids.add(c.getLong(0)); labels.add(c.getString(1) + (c.getString(2).equals("g") ? " (г)" : " (шт.)")); }
        c.close();
        if (ids.isEmpty()) { toast("Сначала добавь продукт"); return; }
        LinearLayout box = dialogBox();
        Spinner foods = new Spinner(this); foods.setAdapter(spinnerAdapter(labels)); box.addView(foods);
        EditText amount = numberInput("Количество на день"); box.addView(amount);
        new AlertDialog.Builder(this).setTitle("Добавить продукт в норму").setView(box)
                .setNegativeButton("Отмена", null).setPositiveButton("Сохранить", (d,w) -> {
                    Double value = parsePositive(amount.getText().toString());
                    if (value == null) { toast("Укажи корректное количество"); return; }
                    ContentValues item = new ContentValues(); item.put("norm_id", getTodayNormId());
                    item.put("food_id", ids.get(foods.getSelectedItemPosition())); item.put("amount", value);
                    db.insertWithOnConflict("daily_norm_items", null, item, SQLiteDatabase.CONFLICT_REPLACE);
                    loadToday();
                }).show();
    }

    private void showAddFoodDialog() {
        LinearLayout box = dialogBox();
        EditText name = new EditText(this); name.setSingleLine(true); name.setHint("Название продукта"); box.addView(name);
        ArrayList<Long> typeIds = new ArrayList<>(); ArrayList<String> typeNames = new ArrayList<>();
        Cursor c = db.rawQuery("SELECT type_id,name FROM food_types ORDER BY type_id", null);
        while (c.moveToNext()) { typeIds.add(c.getLong(0)); typeNames.add(c.getString(1)); } c.close();
        if (typeIds.isEmpty()) { toast("Категории продуктов не найдены"); return; }
        Spinner types = new Spinner(this); types.setAdapter(spinnerAdapter(typeNames)); box.addView(types);
        Spinner units = new Spinner(this); ArrayList<String> unitNames = new ArrayList<>();
        unitNames.add("Граммы (г)"); unitNames.add("Штуки (шт.)"); units.setAdapter(spinnerAdapter(unitNames)); box.addView(units);
        new AlertDialog.Builder(this).setTitle("Новый продукт").setView(box)
                .setNegativeButton("Отмена", null).setPositiveButton("Добавить", (d,w) -> {
                    String productName = name.getText().toString().trim();
                    if (productName.isEmpty()) { toast("Введи название продукта"); return; }
                    ContentValues food = new ContentValues();
                    food.put("type_id", typeIds.get(types.getSelectedItemPosition()));
                    food.put("name", productName);
                    food.put("unit", units.getSelectedItemPosition() == 0 ? "g" : "piece");
                    // В БД это поле обязано быть больше нуля. Здесь оно пока не используется в расчёте нормы.
                    food.put("dry_equivalent_g_per_unit", 1.0);
                    db.insertOrThrow("foods", null, food);
                    toast("Продукт добавлен"); loadToday();
                }).show();
    }

    private void showFeedingDialog() {
        if (selectedPetId == -1) { toast("Сначала добавь питомца"); return; }
        ArrayList<Long> ids = new ArrayList<>(); ArrayList<String> labels = new ArrayList<>();
        Cursor c = db.rawQuery("SELECT food_id,name,unit FROM foods ORDER BY name", null);
        while (c.moveToNext()) { ids.add(c.getLong(0)); labels.add(c.getString(1) + (c.getString(2).equals("g") ? " (г)" : " (шт.)")); }
        c.close();
        if (ids.isEmpty()) { toast("Сначала добавь продукт"); return; }
        LinearLayout box = dialogBox();
        Spinner foods = new Spinner(this); foods.setAdapter(spinnerAdapter(labels)); box.addView(foods);
        EditText amount = numberInput("Количество"); box.addView(amount);
        new AlertDialog.Builder(this).setTitle("Записать кормление").setView(box)
                .setNegativeButton("Отмена", null).setPositiveButton("Сохранить", (d,w) -> {
                    Double value = parsePositive(amount.getText().toString());
                    if (value == null) { toast("Укажи корректное количество"); return; }
                    ContentValues feeding = new ContentValues(); feeding.put("pet_id", selectedPetId);
                    feeding.put("food_id", ids.get(foods.getSelectedItemPosition()));
                    feeding.put("feeding_datetime", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
                    feeding.put("amount", value); feeding.put("note", "");
                    db.insertOrThrow("feedings", null, feeding); loadToday();
                }).show();
    }

    private ArrayAdapter<String> spinnerAdapter(ArrayList<String> items) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); return a;
    }
    private LinearLayout dialogBox() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(20),dp(8),dp(20),0); return l; }
    private EditText numberInput(String hint) { EditText e = new EditText(this); e.setSingleLine(true); e.setHint(hint); e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL); return e; }
    private Double parsePositive(String raw) { try { double d = Double.parseDouble(raw.trim().replace(',','.')); return d > 0 ? d : null; } catch (Exception e) { return null; } }
    private TextView makeText(String value, int size, boolean bold) { TextView t = new TextView(this); t.setText(value); t.setTextColor(getColor(R.color.cf_text)); t.setTextSize(size); if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD); return t; }
    private String fmt(double value) { return value == (long)value ? String.valueOf((long)value) : String.format(Locale.getDefault(), "%.1f", value); }
    private int dp(int value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }
}
