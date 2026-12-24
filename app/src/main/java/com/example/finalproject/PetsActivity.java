package com.example.finalproject;

import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

public class PetsActivity extends AppCompatActivity {
    private DatabaseHelper helper;
    private SQLiteDatabase db;
    private LinearLayout container;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pets);

        helper = new DatabaseHelper(this);
        db = helper.getWritableDatabase();
        container = findViewById(R.id.petsContainer);

        findViewById(R.id.btnAddPet).setOnClickListener(v ->
                startActivity(new Intent(this, AddPetActivity.class)));

        Navigation.setup(this, 3);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (container != null) loadPets();
    }

    private void loadPets() {
        container.removeAllViews();
        long selected = PetSelection.get(this);

        Cursor c = db.rawQuery(
                "SELECT p.pet_id,p.name,p.birth_date,p.target_weight," +
                        "(SELECT weight FROM weight_history w " +
                        "WHERE w.pet_id=p.pet_id ORDER BY measured_at DESC LIMIT 1) " +
                        "FROM pets p ORDER BY p.name COLLATE NOCASE",
                null);

        if (!c.moveToFirst()) {
            TextView empty = text("Питомцев пока нет. Добавьте первого питомца.", 14, false);
            empty.setPadding(dp(4), dp(20), dp(4), dp(20));
            container.addView(empty);
            c.close();
            return;
        }

        do {
            long id = c.getLong(0);
            String name = c.getString(1);
            String birth = c.isNull(2) || c.getString(2).isEmpty()
                    ? "Дата рождения не указана" : "Дата рождения: " + c.getString(2);
            String weight = c.isNull(4) ? "Вес не записан" :
                    String.format(Locale.getDefault(), "Последний вес: %.1f кг", c.getDouble(4));
            String target = c.isNull(3) ? "Целевой вес не задан" :
                    String.format(Locale.getDefault(), "Целевой вес: %.1f кг", c.getDouble(3));

            addPetCard(id, name, birth, weight, target, id == selected);
        } while (c.moveToNext());

        c.close();
    }

    private void addPetCard(long id, String name, String birth,
                            String weight, String target, boolean selected) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(17), dp(15), dp(17), dp(14));
        card.setBackgroundResource(R.drawable.bg_card);

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(-1, -2);
        cardParams.bottomMargin = dp(12);
        container.addView(card, cardParams);

        TextView title = text(name, 18, true);
        card.addView(title);

        card.addView(text(birth, 13, false));
        card.addView(text(weight, 13, false));
        card.addView(text(target, 13, false));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams =
                new LinearLayout.LayoutParams(-1, -2);
        actionsParams.topMargin = dp(12);
        card.addView(actions, actionsParams);

        TextView choose = actionText(selected ? "Выбрано" : "Выбрать", selected);
        TextView edit = actionText("Изменить", false);
        TextView delete = actionText("Удалить", false);
        delete.setTextColor(0xFF9A5147);

        addAction(actions, choose);
        addAction(actions, edit);
        addAction(actions, delete);

        choose.setOnClickListener(v -> {
            PetSelection.set(this, id);
            Toast.makeText(this, "Выбран питомец: " + name, Toast.LENGTH_SHORT).show();
            loadPets();
        });

        edit.setOnClickListener(v -> {
            Intent intent = new Intent(this, AddPetActivity.class);
            intent.putExtra("pet_id", id);
            startActivity(intent);
        });

        delete.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Удалить «" + name + "»?")
                .setMessage("Записи питания и веса этого питомца также будут удалены.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Удалить", (dialog, which) -> deletePet(id))
                .show());
    }

    private void addAction(LinearLayout row, TextView action) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, dp(40), 1f);
        params.setMargins(dp(3), 0, dp(3), 0);
        row.addView(action, params);
    }

    private TextView actionText(String label, boolean selected) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextColor(selected ? getColor(R.color.cf_olive) : getColor(R.color.cf_text));
        view.setTextSize(12);
        view.setTypeface(null, Typeface.BOLD);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(3), 0, dp(3), 0);
        view.setBackgroundResource(selected
                ? R.drawable.bg_action_selected : R.drawable.bg_action);
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    private void deletePet(long id) {
        try {
            db.delete("pets", "pet_id=?", new String[]{String.valueOf(id)});

            if (PetSelection.get(this) == id) {
                Cursor c = db.rawQuery(
                        "SELECT pet_id FROM pets ORDER BY pet_id LIMIT 1", null);
                PetSelection.set(this, c.moveToFirst() ? c.getLong(0) : -1);
                c.close();
            }

            Toast.makeText(this, "Питомец удалён", Toast.LENGTH_SHORT).show();
            loadPets();
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось удалить питомца", Toast.LENGTH_LONG).show();
        }
    }

    private TextView text(String value, int size, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextColor(getColor(R.color.cf_text));
        tv.setTextSize(size);
        tv.setPadding(0, dp(3), 0, dp(3));
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
