package com.example.finalproject;

import android.app.DatePickerDialog;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class AddPetActivity extends AppCompatActivity {

    private EditText etName, etBirthDate, etCurrentWeight, etTargetWeight;
    private DatabaseHelper helper;
    private SQLiteDatabase db;
    private long petId = -1;
    private double oldWeight = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_pet);

        helper = new DatabaseHelper(this);
        db = helper.getWritableDatabase();

        etName = findViewById(R.id.etName);
        etBirthDate = findViewById(R.id.etBirthDate);
        etCurrentWeight = findViewById(R.id.etCurrentWeight);
        etTargetWeight = findViewById(R.id.etTargetWeight);

        petId = getIntent().getLongExtra("pet_id", -1);
        TextView title = findViewById(R.id.tvTitle);
        if (petId != -1) {
            title.setText("Редактирование питомца");
            loadPet();
        }

        etBirthDate.setOnClickListener(v -> showDatePicker());
        findViewById(R.id.btnSavePet).setOnClickListener(v -> savePet());
    }

    private void showDatePicker() {
        Calendar calendar = Calendar.getInstance();
        String existing = etBirthDate.getText().toString().trim();
        try {
            if (existing.matches("\\d{4}-\\d{2}-\\d{2}")) {
                calendar.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(existing));
            }
        } catch (Exception ignored) { }

        new DatePickerDialog(this, (view, year, month, day) ->
                etBirthDate.setText(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)),
                calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadPet() {
        Cursor c = db.query("pets", new String[]{"name", "birth_date", "target_weight"},
                "pet_id=?", new String[]{String.valueOf(petId)}, null, null, null);
        if (c.moveToFirst()) {
            etName.setText(c.getString(0));
            if (!c.isNull(1)) etBirthDate.setText(c.getString(1));
            if (!c.isNull(2)) etTargetWeight.setText(String.valueOf(c.getDouble(2)));
        }
        c.close();

        Cursor w = db.rawQuery("SELECT weight FROM weight_history WHERE pet_id=? ORDER BY measured_at DESC LIMIT 1",
                new String[]{String.valueOf(petId)});
        if (w.moveToFirst()) {
            oldWeight = w.getDouble(0);
            etCurrentWeight.setText(String.valueOf(oldWeight));
        }
        w.close();
    }

    private void savePet() {
        String name = etName.getText().toString().trim();
        String birth = etBirthDate.getText().toString().trim();
        String weightText = etCurrentWeight.getText().toString().trim();
        String targetText = etTargetWeight.getText().toString().trim();

        if (name.isEmpty()) {
            etName.setError("Укажи имя питомца");
            return;
        }

        Double currentWeight = null;
        Double targetWeight = null;
        try {
            if (!weightText.isEmpty()) {
                currentWeight = Double.parseDouble(weightText.replace(',', '.'));
                if (currentWeight <= 0) throw new NumberFormatException();
            } else if (petId == -1) {
                etCurrentWeight.setError("Укажи текущий вес");
                return;
            }
            if (!targetText.isEmpty()) {
                targetWeight = Double.parseDouble(targetText.replace(',', '.'));
                if (targetWeight <= 0) throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Проверь значение веса", Toast.LENGTH_SHORT).show();
            return;
        }

        ContentValues pet = new ContentValues();
        pet.put("name", name);
        pet.put("species", "Кошка");
        if (birth.isEmpty()) pet.putNull("birth_date"); else pet.put("birth_date", birth);
        if (targetWeight == null) pet.putNull("target_weight"); else pet.put("target_weight", targetWeight);

        db.beginTransaction();
        try {
            if (petId == -1) {
                long userId = getOrCreateUserId();
                pet.put("user_id", userId);
                petId = db.insertOrThrow("pets", null, pet);
            } else {
                db.update("pets", pet, "pet_id=?", new String[]{String.valueOf(petId)});
            }

            if (currentWeight != null && (oldWeight < 0 || Math.abs(currentWeight - oldWeight) > 0.001)) {
                ContentValues w = new ContentValues();
                w.put("pet_id", petId);
                w.put("measured_at", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
                w.put("weight", currentWeight);
                w.put("note", "Из профиля питомца");
                db.insertOrThrow("weight_history", null, w);
            }
            db.setTransactionSuccessful();
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось сохранить: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        } finally {
            db.endTransaction();
        }

        if (PetSelection.get(this) == -1) PetSelection.set(this, petId);
        Toast.makeText(this, "Питомец сохранён", Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    private long getOrCreateUserId() {
        Cursor c = db.rawQuery("SELECT user_id FROM app_users LIMIT 1", null);
        if (c.moveToFirst()) {
            long id = c.getLong(0);
            c.close();
            return id;
        }
        c.close();
        ContentValues user = new ContentValues();
        user.put("name", "Пользователь");
        return db.insertOrThrow("app_users", null, user);
    }
}
