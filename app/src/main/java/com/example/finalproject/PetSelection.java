package com.example.finalproject;

import android.content.Context;

public final class PetSelection {
    private static final String PREFS = "catfit_settings";
    private static final String KEY = "selected_pet_id";

    private PetSelection() { }

    public static long get(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY, -1);
    }

    public static void set(Context context, long petId) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY, petId).apply();
    }
}
