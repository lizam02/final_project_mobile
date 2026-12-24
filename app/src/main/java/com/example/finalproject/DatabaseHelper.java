package com.example.finalproject; // Замени на пакет из своего MainActivity

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "catfit.db";

    private static final int DATABASE_VERSION = 1;


    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }



    @Override
    public void onCreate(SQLiteDatabase db) {

        // 1. Пользователи
        db.execSQL(
                "CREATE TABLE app_users (" +
                        "user_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "name TEXT NOT NULL" +
                        ")"
        );


        // 2. Питомцы
        db.execSQL(
                "CREATE TABLE pets (" +
                        "pet_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "user_id INTEGER NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "species TEXT NOT NULL DEFAULT 'Кошка', " +
                        "birth_date TEXT, " +
                        "target_weight REAL CHECK(target_weight IS NULL OR target_weight > 0), " +

                        "FOREIGN KEY(user_id) REFERENCES app_users(user_id) " +
                        "ON DELETE CASCADE" +
                        ")"
        );


        // 3. Типы корма
        db.execSQL(
                "CREATE TABLE food_types (" +
                        "type_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "name TEXT NOT NULL UNIQUE" +
                        ")"
        );


        // 4. Конкретные продукты
        db.execSQL(
                "CREATE TABLE foods (" +
                        "food_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "type_id INTEGER NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "unit TEXT NOT NULL CHECK(unit IN ('g', 'piece')), " +
                        "dry_equivalent_g_per_unit REAL NOT NULL DEFAULT 1 " +
                        "CHECK(dry_equivalent_g_per_unit > 0), " +

                        "FOREIGN KEY(type_id) REFERENCES food_types(type_id) " +
                        "ON DELETE RESTRICT" +
                        ")"
        );


        // 5. Суточные нормы
        db.execSQL(
                "CREATE TABLE daily_norms (" +
                        "norm_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "pet_id INTEGER NOT NULL, " +
                        "norm_date TEXT NOT NULL, " +
                        "UNIQUE(pet_id, norm_date), " +

                        "FOREIGN KEY(pet_id) REFERENCES pets(pet_id) " +
                        "ON DELETE CASCADE" +
                        ")"
        );


        // 6. Состав суточной нормы
        db.execSQL(
                "CREATE TABLE daily_norm_items (" +
                        "item_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "norm_id INTEGER NOT NULL, " +
                        "food_id INTEGER NOT NULL, " +
                        "amount REAL NOT NULL CHECK(amount > 0), " +
                        "UNIQUE(norm_id, food_id), " +

                        "FOREIGN KEY(norm_id) REFERENCES daily_norms(norm_id) " +
                        "ON DELETE CASCADE, " +

                        "FOREIGN KEY(food_id) REFERENCES foods(food_id) " +
                        "ON DELETE RESTRICT" +
                        ")"
        );


        // 7. История кормлений
        db.execSQL(
                "CREATE TABLE feedings (" +
                        "feeding_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "pet_id INTEGER NOT NULL, " +
                        "food_id INTEGER NOT NULL, " +
                        "feeding_datetime TEXT NOT NULL, " +
                        "amount REAL NOT NULL CHECK(amount > 0), " +
                        "note TEXT, " +

                        "FOREIGN KEY(pet_id) REFERENCES pets(pet_id) " +
                        "ON DELETE CASCADE, " +

                        "FOREIGN KEY(food_id) REFERENCES foods(food_id) " +
                        "ON DELETE RESTRICT" +
                        ")"
        );


        // 8. История веса
        db.execSQL(
                "CREATE TABLE weight_history (" +
                        "weight_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "pet_id INTEGER NOT NULL, " +
                        "measured_at TEXT NOT NULL, " +
                        "weight REAL NOT NULL CHECK(weight > 0), " +
                        "note TEXT, " +

                        "FOREIGN KEY(pet_id) REFERENCES pets(pet_id) " +
                        "ON DELETE CASCADE" +
                        ")"
        );


        // Индексы для ускорения поиска записей
        db.execSQL(
                "CREATE INDEX idx_feedings_pet_date " +
                        "ON feedings(pet_id, feeding_datetime)"
        );

        db.execSQL(
                "CREATE INDEX idx_weight_pet_date " +
                        "ON weight_history(pet_id, measured_at)"
        );


        // Добавляем стандартные категории корма
        insertDefaultFoodTypes(db);
    }


    // Заполнение таблицы категориями корма
    private void insertDefaultFoodTypes(SQLiteDatabase db) {

        String[] types = {
                "Сухой",
                "Влажный",
                "Лакомство",
                "Другое"
        };

        for (String type : types) {

            ContentValues values = new ContentValues();
            values.put("name", type);

            db.insert("food_types", null, values);
        }
    }


    // Обновление структуры базы данных
    @Override
    public void onUpgrade(SQLiteDatabase db,
                          int oldVersion,
                          int newVersion) {

        // При изменении структуры базы данных
        // здесь будут добавляться миграции.
        // Существующие данные удалять не будем.
    }
}