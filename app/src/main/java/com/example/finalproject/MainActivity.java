package com.example.finalproject;

import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private DatabaseHelper helper;
    private SQLiteDatabase db;
    private TextView petName, petSubtitle, petInitial, currentWeight, targetWeight;
    private TextView feedingSummary, normSummary;
    private LinearLayout homeFoodContainer;

    private String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        helper = new DatabaseHelper(this);
        db = helper.getWritableDatabase();

        petName = findViewById(R.id.tvHomePetName);
        petSubtitle = findViewById(R.id.tvHomePetSubtitle);
        petInitial = findViewById(R.id.tvHomePetInitial);
        currentWeight = findViewById(R.id.tvHomeCurrentWeight);
        targetWeight = findViewById(R.id.tvHomeTargetWeight);
        feedingSummary = findViewById(R.id.tvHomeFeedingSummary);
        normSummary = findViewById(R.id.tvHomeNormSummary);
        homeFoodContainer = findViewById(R.id.homeFoodContainer);

        findViewById(R.id.homePetCard).setOnClickListener(v -> showPetPicker());
        findViewById(R.id.btnAddFeeding).setOnClickListener(v ->
                startActivity(new Intent(this, NutritionActivity.class)));
        findViewById(R.id.homeRemindersCard).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        Navigation.setup(this, 0);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        updateHome();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (db != null) updateHome();
    }

    private void showPetPicker() {
        ArrayList<Long> ids = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>();
        Cursor c = db.rawQuery("SELECT pet_id,name FROM pets ORDER BY name COLLATE NOCASE", null);
        while (c.moveToNext()) {
            ids.add(c.getLong(0));
            names.add(c.getString(1));
        }
        c.close();

        if (ids.isEmpty()) {
            startActivity(new Intent(this, PetsActivity.class));
            return;
        }

        String[] options = names.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Выбрать питомца")
                .setItems(options, (dialog, which) -> {
                    PetSelection.set(this, ids.get(which));
                    updateHome();
                })
                .setPositiveButton("Управление питомцами", (dialog, which) ->
                        startActivity(new Intent(this, PetsActivity.class)))
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void updateHome() {
        long petId = PetSelection.get(this);
        if (petId == -1) {
            Cursor first = db.rawQuery("SELECT pet_id FROM pets ORDER BY pet_id LIMIT 1", null);
            if (first.moveToFirst()) {
                petId = first.getLong(0);
                PetSelection.set(this, petId);
            }
            first.close();
        }

        if (petId == -1) {
            petName.setText("Питомцы не добавлены");
            petSubtitle.setText("Открыть список питомцев");
            petInitial.setText("–");
            currentWeight.setText("—");
            targetWeight.setText("—");
            feedingSummary.setText("Съедено: —");
            normSummary.setText("Дневная норма не задана");
            showEmptyFood("Добавьте питомца в разделе «Питомцы».");
            return;
        }

        Cursor pet = db.rawQuery("SELECT name,target_weight FROM pets WHERE pet_id=?",
                new String[]{String.valueOf(petId)});
        if (!pet.moveToFirst()) {
            pet.close();
            PetSelection.set(this, -1);
            updateHome();
            return;
        }

        String name = pet.getString(0);
        petName.setText(name);
        petSubtitle.setText("Сменить питомца");
        petInitial.setText(name.isEmpty() ? "–" : name.substring(0, 1).toUpperCase(Locale.getDefault()));
        targetWeight.setText(pet.isNull(1) ? "—" :
                String.format(Locale.getDefault(), "%.1f кг", pet.getDouble(1)));
        pet.close();

        Cursor weight = db.rawQuery(
                "SELECT weight FROM weight_history WHERE pet_id=? ORDER BY measured_at DESC LIMIT 1",
                new String[]{String.valueOf(petId)});
        currentWeight.setText(weight.moveToFirst()
                ? String.format(Locale.getDefault(), "%.1f кг", weight.getDouble(0)) : "—");
        weight.close();

        updateFoodSummary(petId);
        loadHomeFood(petId);
    }

    private void updateFoodSummary(long petId) {
        double[] planned = getNormTotals(petId);
        boolean hasNorm = planned[0] > 0.0001 || planned[1] > 0.0001;
        double[] eaten = getEatenTotals(petId);
        boolean showGrams = (hasNorm && planned[0] > 0.0001) || eaten[0] > 0.0001;
        boolean showPieces = (hasNorm && planned[1] > 0.0001) || eaten[1] > 0.0001;

        if (!hasNorm && eaten[0] < 0.0001 && eaten[1] < 0.0001) {
            feedingSummary.setText("Съедено: —");
        } else {
            feedingSummary.setText("Съедено: " +
                    quantity(eaten[0], eaten[1], showGrams, showPieces));
        }

        if (!hasNorm) {
            normSummary.setText("Дневная норма не задана");
            normSummary.setTextColor(getColor(R.color.cf_brown));
            return;
        }

        double remainingG = Math.max(0, planned[0] - eaten[0]);
        double remainingP = Math.max(0, planned[1] - eaten[1]);
        double excessG = Math.max(0, eaten[0] - planned[0]);
        double excessP = Math.max(0, eaten[1] - planned[1]);

        boolean hasRemaining = remainingG > 0.0001 || remainingP > 0.0001;
        boolean hasExcess = excessG > 0.0001 || excessP > 0.0001;

        if (hasExcess) {
            String status = "Перебор: " +
                    quantity(excessG, excessP, excessG > 0.0001, excessP > 0.0001);
            if (hasRemaining) {
                status += " · Осталось: " +
                        quantity(remainingG, remainingP, remainingG > 0.0001, remainingP > 0.0001);
            }
            normSummary.setText(status);
            normSummary.setTextColor(0xFF9A5147);
        } else if (hasRemaining) {
            normSummary.setText("Осталось: " +
                    quantity(remainingG, remainingP, remainingG > 0.0001, remainingP > 0.0001));
            normSummary.setTextColor(getColor(R.color.cf_brown));
        } else {
            normSummary.setText("Дневная норма выполнена");
            normSummary.setTextColor(getColor(R.color.cf_olive));
        }
    }

    private double[] getEatenTotals(long petId) {
        double grams = 0;
        double pieces = 0;
        Cursor c = db.rawQuery(
                "SELECT f.unit,COALESCE(SUM(g.amount),0) FROM feedings g " +
                        "JOIN foods f ON f.food_id=g.food_id " +
                        "WHERE g.pet_id=? AND substr(g.feeding_datetime,1,10)=? GROUP BY f.unit",
                new String[]{String.valueOf(petId), today()});
        while (c.moveToNext()) {
            if ("g".equals(c.getString(0))) grams = c.getDouble(1);
            else pieces = c.getDouble(1);
        }
        c.close();
        return new double[]{grams, pieces};
    }

    private double[] getNormTotals(long petId) {
        double grams = 0;
        double pieces = 0;
        Cursor c = db.rawQuery(
                "SELECT f.unit,COALESCE(SUM(ni.amount),0) FROM daily_norm_items ni " +
                        "JOIN daily_norms n ON n.norm_id=ni.norm_id " +
                        "JOIN foods f ON f.food_id=ni.food_id " +
                        "WHERE n.pet_id=? AND n.norm_date=? GROUP BY f.unit",
                new String[]{String.valueOf(petId), today()});
        while (c.moveToNext()) {
            if ("g".equals(c.getString(0))) grams = c.getDouble(1);
            else pieces = c.getDouble(1);
        }
        c.close();
        return new double[]{grams, pieces};
    }

    private void loadHomeFood(long petId) {
        homeFoodContainer.removeAllViews();
        Cursor c = db.rawQuery(
                "SELECT f.name,f.unit,ni.food_id,ni.amount FROM daily_norm_items ni " +
                        "JOIN daily_norms n ON n.norm_id=ni.norm_id " +
                        "JOIN foods f ON f.food_id=ni.food_id " +
                        "WHERE n.pet_id=? AND n.norm_date=? ORDER BY f.name",
                new String[]{String.valueOf(petId), today()});

        boolean any = false;
        while (c.moveToNext()) {
            any = true;
            String name = c.getString(0);
            String unit = c.getString(1);
            long foodId = c.getLong(2);
            double planned = c.getDouble(3);

            Cursor eatenCursor = db.rawQuery(
                    "SELECT COALESCE(SUM(amount),0) FROM feedings " +
                            "WHERE pet_id=? AND food_id=? AND substr(feeding_datetime,1,10)=?",
                    new String[]{String.valueOf(petId), String.valueOf(foodId), today()});
            double eaten = eatenCursor.moveToFirst() ? eatenCursor.getDouble(0) : 0;
            eatenCursor.close();

            String unitText = "g".equals(unit) ? "г" : "шт.";
            double difference = planned - eaten;
            String status;
            if (difference > 0.0001) {
                status = "Осталось: " + fmt(difference) + " " + unitText;
            } else if (difference < -0.0001) {
                status = "Перебор: " + fmt(-difference) + " " + unitText;
            } else {
                status = "Норма выполнена";
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, dp(7), 0, dp(9));

            TextView title = new TextView(this);
            title.setText(name + " · " + fmt(eaten) + " / " + fmt(planned) + " " + unitText);
            title.setTextColor(getColor(R.color.cf_text));
            title.setTextSize(14);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            row.addView(title);

            TextView detail = new TextView(this);
            detail.setText(status);
            detail.setTextColor(difference < -0.0001 ? 0xFF9A5147 : getColor(R.color.cf_muted));
            detail.setTextSize(13);
            detail.setPadding(0, dp(3), 0, 0);
            row.addView(detail);

            homeFoodContainer.addView(row);
            View divider = new View(this);
            divider.setBackgroundColor(getColor(R.color.cf_border));
            homeFoodContainer.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        c.close();

        if (!any) {
            showEmptyFood("Норма на сегодня не задана. Добавьте продукты в разделе «Питание».");
        }
    }

    private String quantity(double grams, double pieces, boolean showGrams, boolean showPieces) {
        ArrayList<String> parts = new ArrayList<>();
        if (showGrams) parts.add(fmt(grams) + " г");
        if (showPieces) parts.add(fmt(pieces) + " шт.");
        if (parts.isEmpty()) return "0";
        return android.text.TextUtils.join(" · ", parts);
    }

    private void showEmptyFood(String text) {
        homeFoodContainer.removeAllViews();
        TextView empty = new TextView(this);
        empty.setText(text);
        empty.setTextColor(getColor(R.color.cf_muted));
        empty.setTextSize(14);
        empty.setPadding(0, dp(6), 0, dp(6));
        homeFoodContainer.addView(empty);
    }

    private String fmt(double value) {
        return value == (long) value ? String.valueOf((long) value) :
                String.format(Locale.getDefault(), "%.1f", value);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
