package com.example.finalproject;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Locale;

public final class NotificationScheduler {
    public static final String PREFS = "catfit_notification_settings";
    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_TIMES = "times";

    private static final int REQUEST_BASE = 4100;
    private static final int MAX_REMINDERS = 6;

    private NotificationScheduler() { }

    public static ArrayList<String> getTimes(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String stored = prefs.getString(KEY_TIMES, "09:00");

        ArrayList<String> times = new ArrayList<>();
        if (stored != null && !stored.trim().isEmpty()) {
            for (String value : stored.split(";")) {
                String time = value.trim();
                if (time.matches("([01]?[0-9]|2[0-3]):[0-5][0-9]") && !times.contains(time)) {
                    String[] parts = time.split(":");
                    times.add(String.format(Locale.US, "%02d:%02d",
                            Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
                }
            }
        }

        if (times.isEmpty()) times.add("09:00");
        Collections.sort(times);
        return times;
    }

    public static void saveTimes(Context context, ArrayList<String> times) {
        ArrayList<String> clean = new ArrayList<>();
        for (String time : times) {
            if (time != null && time.matches("([01][0-9]|2[0-3]):[0-5][0-9]") &&
                    !clean.contains(time)) {
                clean.add(time);
            }
        }
        Collections.sort(clean);
        if (clean.isEmpty()) clean.add("09:00");
        while (clean.size() > MAX_REMINDERS) clean.remove(clean.size() - 1);

        StringBuilder value = new StringBuilder();
        for (String time : clean) {
            if (value.length() > 0) value.append(';');
            value.append(time);
        }

        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_TIMES, value.toString()).apply();

        if (isEnabled(context)) schedule(context);
    }

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false);
    }

    public static void schedule(Context context) {
        cancel(context);

        if (!isEnabled(context)) return;

        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarm == null) return;

        ArrayList<String> times = getTimes(context);
        for (int i = 0; i < times.size(); i++) {
            String[] parts = times.get(i).split(":");
            int hour = Integer.parseInt(parts[0]);
            int minute = Integer.parseInt(parts[1]);

            Calendar next = Calendar.getInstance();
            next.set(Calendar.HOUR_OF_DAY, hour);
            next.set(Calendar.MINUTE, minute);
            next.set(Calendar.SECOND, 0);
            next.set(Calendar.MILLISECOND, 0);

            if (next.getTimeInMillis() <= System.currentTimeMillis()) {
                next.add(Calendar.DAY_OF_YEAR, 1);
            }

            alarm.setInexactRepeating(
                    AlarmManager.RTC_WAKEUP,
                    next.getTimeInMillis(),
                    AlarmManager.INTERVAL_DAY,
                    pendingIntent(context, i)
            );
        }
    }

    public static void cancel(Context context) {
        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarm == null) return;

        for (int i = 0; i < MAX_REMINDERS; i++) {
            PendingIntent pending = pendingIntent(context, i);
            alarm.cancel(pending);
            pending.cancel();
        }

        // Удаляем одноразовое ежедневное напоминание старой версии приложения.
        Intent legacyIntent = new Intent(context, NotificationReceiver.class);
        PendingIntent legacy = PendingIntent.getBroadcast(
                context, 100, legacyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        alarm.cancel(legacy);
        legacy.cancel();
    }

    private static PendingIntent pendingIntent(Context context, int index) {
        int requestCode = REQUEST_BASE + index;
        Intent intent = new Intent(context, NotificationReceiver.class);
        intent.putExtra("reminder_id", requestCode);

        return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
