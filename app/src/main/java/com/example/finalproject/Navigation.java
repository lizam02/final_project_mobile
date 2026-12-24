package com.example.finalproject;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.PorterDuff;
import android.widget.ImageView;
import android.widget.TextView;

public final class Navigation {
    private Navigation() { }

    public static void setup(Activity activity, int selected) {
        int[] ids = {R.id.navHome, R.id.navFood, R.id.navStats, R.id.navPets, R.id.navSettings};
        Class<?>[] pages = {MainActivity.class, NutritionActivity.class, StatisticsActivity.class,
                PetsActivity.class, SettingsActivity.class};

        for (int i = 0; i < ids.length; i++) {
            View item = activity.findViewById(ids[i]);
            if (item == null) continue;
            applyColor(item, activity.getColor(
                    i == selected ? R.color.cf_olive : R.color.cf_muted));
            final int destination = i;
            item.setOnClickListener(v -> {
                if (destination == selected) return;
                Intent intent = new Intent(activity, pages[destination]);
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                activity.startActivity(intent);
            });
        }
    }

    private static void applyColor(View view, int color) {
        if (view instanceof TextView) ((TextView) view).setTextColor(color);
        if (view instanceof ImageView) ((ImageView) view).setColorFilter(color, PorterDuff.Mode.SRC_IN);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) applyColor(group.getChildAt(i), color);
        }
    }
}
