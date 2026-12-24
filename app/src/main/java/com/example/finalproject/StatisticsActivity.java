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
import android.widget.CalendarView;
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

public class StatisticsActivity extends AppCompatActivity {
    private DatabaseHelper helper;
    private SQLiteDatabase db;
    private Spinner petSpinner;
    private CalendarView calendar;
    private TextView overview, selectedDateView, normView, feedingsView, weightView;
    private final ArrayList<Long> petIds = new ArrayList<>();
    private long selectedPetId = -1;
    private boolean spinnerReady = false;
    private String selectedDate = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_statistics);
        helper = new DatabaseHelper(this); db = helper.getWritableDatabase();
        petSpinner = findViewById(R.id.spinnerStatsPets); calendar = findViewById(R.id.calendarView);
        overview = findViewById(R.id.tvPetOverview); selectedDateView = findViewById(R.id.tvSelectedDate);
        normView = findViewById(R.id.tvStatsNorm); feedingsView = findViewById(R.id.tvStatsFeedings);
        weightView = findViewById(R.id.tvStatsWeight);
        petSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos >= 0 && pos < petIds.size()) { selectedPetId = petIds.get(pos); PetSelection.set(StatisticsActivity.this, selectedPetId); loadData(); }
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        calendar.setOnDateChangeListener((view, year, month, day) -> {
            selectedDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day);
            loadData();
        });
        findViewById(R.id.btnAddWeight).setOnClickListener(v -> showWeightDialog());
        Navigation.setup(this, 2);
        loadPets();
    }

    @Override protected void onResume() { super.onResume(); if (petSpinner != null) loadPets(); }

    private void loadPets() {
        long wanted = PetSelection.get(this); petIds.clear(); ArrayList<String> names = new ArrayList<>();
        Cursor c = db.rawQuery("SELECT pet_id,name FROM pets ORDER BY name COLLATE NOCASE", null);
        while (c.moveToNext()) { petIds.add(c.getLong(0)); names.add(c.getString(1)); } c.close();
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); petSpinner.setAdapter(a);
        if (petIds.isEmpty()) { selectedPetId = -1; overview.setText("Сначала добавь питомца в разделе «Питомцы»"); normView.setText("Нет данных"); feedingsView.setText("Нет записей"); weightView.setText("Нет записей"); return; }
        int pos = 0; for (int i=0;i<petIds.size();i++) if (petIds.get(i)==wanted) { pos=i; break; }
        if (wanted == -1 || !petIds.contains(wanted)) PetSelection.set(this, petIds.get(pos));
        petSpinner.setSelection(pos); selectedPetId = petIds.get(pos); loadData();
    }

    private void loadData() {
        if (selectedPetId == -1) return;
        selectedDateView.setText("Записи за " + selectedDate);
        loadOverview(); loadNorm(); loadFeedings(); loadWeight();
    }

    private void loadOverview() {
        Cursor p = db.rawQuery("SELECT name,target_weight FROM pets WHERE pet_id=?", new String[]{String.valueOf(selectedPetId)});
        String name="Питомец", target="не задан";
        if (p.moveToFirst()) { name=p.getString(0); if (!p.isNull(1)) target=fmt(p.getDouble(1))+" кг"; } p.close();
        Cursor w = db.rawQuery("SELECT weight,measured_at FROM weight_history WHERE pet_id=? ORDER BY measured_at DESC LIMIT 1", new String[]{String.valueOf(selectedPetId)});
        String latest="нет записи";
        if (w.moveToFirst()) latest=fmt(w.getDouble(0))+" кг · "+w.getString(1).substring(0,10);
        w.close(); overview.setText(name+"\nПоследний вес: "+latest+"\nЦелевой вес: "+target);
    }

    private void loadNorm() {
        Cursor c = db.rawQuery(
                "SELECT f.name,f.unit,ni.food_id,ni.amount " +
                        "FROM daily_norm_items ni " +
                        "JOIN daily_norms n ON n.norm_id=ni.norm_id " +
                        "JOIN foods f ON f.food_id=ni.food_id " +
                        "WHERE n.pet_id=? AND n.norm_date=? ORDER BY f.name",
                new String[]{String.valueOf(selectedPetId), selectedDate});

        StringBuilder out = new StringBuilder();
        double eatenGrams = 0;
        double eatenPieces = 0;
        double plannedGrams = 0;
        double plannedPieces = 0;

        while (c.moveToNext()) {
            String name = c.getString(0);
            String unit = c.getString(1);
            long foodId = c.getLong(2);
            double planned = c.getDouble(3);

            Cursor eatenCursor = db.rawQuery(
                    "SELECT COALESCE(SUM(amount),0) FROM feedings " +
                            "WHERE pet_id=? AND food_id=? AND substr(feeding_datetime,1,10)=?",
                    new String[]{String.valueOf(selectedPetId),
                            String.valueOf(foodId), selectedDate});
            double eaten = eatenCursor.moveToFirst() ? eatenCursor.getDouble(0) : 0;
            eatenCursor.close();

            String unitLabel = "g".equals(unit) ? "г" : "шт.";
            if ("g".equals(unit)) {
                plannedGrams += planned;
                eatenGrams += eaten;
            } else {
                plannedPieces += planned;
                eatenPieces += eaten;
            }

            if (out.length() > 0) out.append("\n");
            out.append(name).append(": ")
                    .append(fmt(eaten)).append(" / ")
                    .append(fmt(planned)).append(" ").append(unitLabel);
        }
        c.close();

        if (out.length() == 0) {
            normView.setText("Норма на этот день не задана");
            return;
        }

        out.append("\n\nСъедено из нормы: ");
        boolean hasParts = false;
        if (plannedGrams > 0.0001 || eatenGrams > 0.0001) {
            out.append(fmt(eatenGrams)).append(" г");
            hasParts = true;
        }
        if (plannedPieces > 0.0001 || eatenPieces > 0.0001) {
            if (hasParts) out.append(" · ");
            out.append(fmt(eatenPieces)).append(" шт.");
        }

        normView.setText(out.toString());
    }

    private void loadFeedings() {
        Cursor c=db.rawQuery("SELECT f.name,f.unit,g.amount,g.feeding_datetime FROM feedings g JOIN foods f ON f.food_id=g.food_id " +
                "WHERE g.pet_id=? AND substr(g.feeding_datetime,1,10)=? ORDER BY g.feeding_datetime",
                new String[]{String.valueOf(selectedPetId),selectedDate});
        StringBuilder out=new StringBuilder();
        while(c.moveToNext()) { if(out.length()>0) out.append("\n"); String dateTime=c.getString(3); String time=dateTime.length()>=16?dateTime.substring(11,16):"";
            out.append(time).append(" · ").append(c.getString(0)).append(" — ").append(fmt(c.getDouble(2))).append(c.getString(1).equals("g")?" г":" шт."); }
        c.close(); feedingsView.setText(out.length()==0?"Кормлений за этот день нет":out.toString());
    }

    private void loadWeight() {
        Cursor c=db.rawQuery("SELECT weight,measured_at,note FROM weight_history WHERE pet_id=? AND substr(measured_at,1,10)=? ORDER BY measured_at",
                new String[]{String.valueOf(selectedPetId),selectedDate});
        StringBuilder out=new StringBuilder();
        while(c.moveToNext()) { if(out.length()>0) out.append("\n"); out.append(fmt(c.getDouble(0))).append(" кг");
            String dt=c.getString(1); if(dt.length()>=16) out.append(" · ").append(dt.substring(11,16));
            if(!c.isNull(2)&&!c.getString(2).isEmpty()) out.append("\n").append(c.getString(2)); }
        c.close(); weightView.setText(out.length()==0?"В этот день вес не записывали":out.toString());
    }

    private void showWeightDialog() {
        if(selectedPetId==-1) { toast("Сначала добавь питомца"); return; }
        EditText input=new EditText(this); input.setSingleLine(true); input.setHint("Вес в кг"); input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout box=new LinearLayout(this); box.setPadding(dp(20),dp(8),dp(20),0); box.addView(input);
        new AlertDialog.Builder(this).setTitle("Записать вес").setView(box).setNegativeButton("Отмена",null)
                .setPositiveButton("Сохранить",(d,w)->{ try { double value=Double.parseDouble(input.getText().toString().trim().replace(',','.')); if(value<=0) throw new NumberFormatException();
                    ContentValues values=new ContentValues(); values.put("pet_id",selectedPetId); values.put("measured_at",selectedDate+" 12:00:00"); values.put("weight",value); values.put("note","");
                    db.insertOrThrow("weight_history",null,values); loadData(); toast("Вес сохранён");
                } catch(Exception e) { toast("Введи корректный вес"); }}).show();
    }
    private String fmt(double v) { return v==(long)v?String.valueOf((long)v):String.format(Locale.getDefault(),"%.1f",v); }
    private int dp(int v) { return (int)(v*getResources().getDisplayMetrics().density+0.5f); }
    private void toast(String s) { Toast.makeText(this,s,Toast.LENGTH_SHORT).show(); }
}
