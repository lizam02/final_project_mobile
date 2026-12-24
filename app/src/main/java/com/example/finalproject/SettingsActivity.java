package com.example.finalproject;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Locale;

public class SettingsActivity extends AppCompatActivity {
    private static final int REQUEST_NOTIFICATIONS = 51;

    private Switch notificationSwitch;
    private TextView info;
    private LinearLayout timesContainer;
    private boolean changing = false;
    private boolean waitingForPermission = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        notificationSwitch = findViewById(R.id.switchNotifications);
        info = findViewById(R.id.tvNotificationInfo);
        timesContainer = findViewById(R.id.reminderTimesContainer);

        SharedPreferences prefs = getSharedPreferences(
                NotificationScheduler.PREFS, MODE_PRIVATE);
        if (!prefs.contains(NotificationScheduler.KEY_ENABLED)) {
            boolean oldValue = getPreferences(MODE_PRIVATE)
                    .getBoolean("notifications_enabled", false);
            prefs.edit().putBoolean(NotificationScheduler.KEY_ENABLED, oldValue).apply();
        }

        notificationSwitch.setChecked(NotificationScheduler.isEnabled(this));
        renderTimes();
        updateInfo();

        notificationSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (changing) return;

            if (checked && Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) {
                waitingForPermission = true;
                changing = true;
                notificationSwitch.setChecked(false);
                changing = false;
                requestPermissions(
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        REQUEST_NOTIFICATIONS
                );
                return;
            }

            saveEnabled(checked);
        });

        findViewById(R.id.btnAddReminderTime).setOnClickListener(v -> {
            ArrayList<String> times = NotificationScheduler.getTimes(this);
            if (times.size() >= 6) {
                Toast.makeText(this, "Можно добавить не более 6 напоминаний",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            showTimePicker(-1);
        });

        if (NotificationScheduler.isEnabled(this)) {
            NotificationScheduler.schedule(this);
        } else {
            NotificationScheduler.cancel(this);
        }
        findViewById(R.id.btnTestNotification).setOnClickListener(v -> {

            if (!NotificationScheduler.isEnabled(this)) {
                Toast.makeText(this,
                        "Сначала включи напоминания",
                        Toast.LENGTH_SHORT).show();
                return;
            }

            if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this,
                        "Разреши уведомления",
                        Toast.LENGTH_SHORT).show();
                return;
            }

            new NotificationReceiver().onReceive(
                    this,
                    new android.content.Intent(this, NotificationReceiver.class)
                            .putExtra("reminder_id", 999)
            );
        });
        Navigation.setup(this, 4);
    }

    private void saveEnabled(boolean enabled) {
        getSharedPreferences(NotificationScheduler.PREFS, MODE_PRIVATE)
                .edit().putBoolean(NotificationScheduler.KEY_ENABLED, enabled).apply();

        if (enabled) {
            NotificationScheduler.schedule(this);
        } else {
            NotificationScheduler.cancel(this);
        }

        changing = true;
        notificationSwitch.setChecked(enabled);
        changing = false;
        updateInfo();
    }

    private void renderTimes() {
        timesContainer.removeAllViews();
        ArrayList<String> times = NotificationScheduler.getTimes(this);

        for (int i = 0; i < times.size(); i++) {
            final int index = i;
            String value = times.get(i);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout.LayoutParams rowParams =
                    new LinearLayout.LayoutParams(-1, dp(44));
            rowParams.bottomMargin = dp(7);
            timesContainer.addView(row, rowParams);

            TextView time = new TextView(this);
            time.setText(value);
            time.setTextColor(getColor(R.color.cf_text));
            time.setTextSize(16);
            time.setGravity(Gravity.CENTER);
            time.setBackgroundResource(R.drawable.bg_action);
            time.setClickable(true);
            time.setFocusable(true);
            row.addView(time, new LinearLayout.LayoutParams(0, -1, 1f));
            time.setOnClickListener(v -> showTimePicker(index));

            TextView remove = new TextView(this);
            remove.setText("Убрать");
            remove.setTextColor(getColor(R.color.cf_muted));
            remove.setTextSize(12);
            remove.setGravity(Gravity.CENTER);
            remove.setPadding(dp(10), 0, dp(4), 0);
            row.addView(remove, new LinearLayout.LayoutParams(-2, -1));

            remove.setOnClickListener(v -> removeTime(value));
        }

        updateInfo();
    }

    private void showTimePicker(int editIndex) {
        ArrayList<String> times = NotificationScheduler.getTimes(this);
        int hour;
        int minute;

        if (editIndex >= 0 && editIndex < times.size()) {
            String[] parts = times.get(editIndex).split(":");
            hour = Integer.parseInt(parts[0]);
            minute = Integer.parseInt(parts[1]);
        } else {
            Calendar now = Calendar.getInstance();
            hour = now.get(Calendar.HOUR_OF_DAY);
            minute = now.get(Calendar.MINUTE);
        }

        new TimePickerDialog(
                this,
                (picker, selectedHour, selectedMinute) -> {
                    String selected = String.format(Locale.US, "%02d:%02d",
                            selectedHour, selectedMinute);
                    ArrayList<String> updated = NotificationScheduler.getTimes(this);

                    if (updated.contains(selected) &&
                            (editIndex < 0 || !updated.get(editIndex).equals(selected))) {
                        Toast.makeText(this, "Это время уже добавлено", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (editIndex >= 0 && editIndex < updated.size()) {
                        updated.set(editIndex, selected);
                    } else {
                        updated.add(selected);
                    }

                    Collections.sort(updated);
                    NotificationScheduler.saveTimes(this, updated);
                    renderTimes();
                },
                hour, minute, DateFormat.is24HourFormat(this)
        ).show();
    }

    private void removeTime(String time) {
        ArrayList<String> updated = NotificationScheduler.getTimes(this);
        if (updated.size() <= 1) {
            Toast.makeText(this, "Оставьте хотя бы одно время", Toast.LENGTH_SHORT).show();
            return;
        }

        updated.remove(time);
        NotificationScheduler.saveTimes(this, updated);
        renderTimes();
    }

    private void updateInfo() {
        int count = NotificationScheduler.getTimes(this).size();
        String frequency;
        if (count == 1) frequency = "1 раз в день";
        else if (count >= 2 && count <= 4) frequency = count + " раза в день";
        else frequency = count + " раз в день";

        info.setText((NotificationScheduler.isEnabled(this) ? "Включено" : "Выключено")
                + " · " + frequency);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQUEST_NOTIFICATIONS && waitingForPermission) {
            waitingForPermission = false;
            boolean granted = grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED;
            saveEnabled(granted);

            if (!granted) {
                Toast.makeText(this, "Разрешите уведомления в настройках устройства",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
