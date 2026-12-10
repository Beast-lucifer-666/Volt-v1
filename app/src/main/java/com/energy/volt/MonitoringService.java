package com.energy.volt;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import com.energy.volt.R;
import com.energy.volt.feature.dashboard.DashboardActivity;
import androidx.lifecycle.Observer;
import java.util.Locale;

public class MonitoringService extends Service {

    private static final String CHANNEL_ID = "MonitoringServiceChannel";
    private static final String CRITICAL_CHANNEL_ID = "CriticalAlertsChannel";
    private EnergyRepository repository;
    private final Observer<Double> voltageObserver = this::checkVoltage;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannels();
        repository = EnergyRepository.getInstance(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!isUserLoggedIn()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        Intent notificationIntent = new Intent(this, DashboardActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Volt Home Energy Guard")
                .setContentText("Monitoring power safety & voltage in background")
                .setSmallIcon(R.drawable.ic_bolt)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();

        startForeground(1, notification);
        
        // Use EnergyRepository as the source of truth for voltage
        if (repository != null) {
            repository.voltage.removeObserver(voltageObserver);
            repository.voltage.observeForever(voltageObserver);
        }

        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        if (isUserLoggedIn()) {
            Intent restartServiceIntent = new Intent(getApplicationContext(), this.getClass());
            restartServiceIntent.setPackage(getPackageName());
            PendingIntent restartServicePendingIntent = PendingIntent.getService(
                    getApplicationContext(), 1, restartServiceIntent,
                    PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE
            );
            AlarmManager alarmService = (AlarmManager) getApplicationContext().getSystemService(Context.ALARM_SERVICE);
            if (alarmService != null) {
                alarmService.set(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        SystemClock.elapsedRealtime() + 1500,
                        restartServicePendingIntent
                );
            }
        }
    }

    private boolean isUserLoggedIn() {
        SharedPreferences prefs = getSharedPreferences("UserPrefs", MODE_PRIVATE);
        return prefs.getBoolean("isLoggedIn", false);
    }

    private void checkVoltage(Double currentVoltage) {
        if (currentVoltage == null) return;

        SharedPreferences prefs = getSharedPreferences("VoltageAlertPrefs", MODE_PRIVATE);
        String lastState = prefs.getString("alert_state", "NORMAL");

        if (currentVoltage <= 5.0) {
            // 0V / No connection / offline
            prefs.edit().putString("alert_state", "NORMAL").apply();
        } else if (currentVoltage <= 185.0) {
            // Critical Low Voltage (<= 185V): Scream error, shut off devices, lock out
            if (!"CRITICAL".equals(lastState)) {
                prefs.edit().putString("alert_state", "CRITICAL").apply();
                showCriticalNotification("CRITICAL LOW VOLTAGE",
                        "Voltage dropped to " + String.format(Locale.getDefault(), "%.1fV", currentVoltage) + "! Shutting down all devices for protection.");
                if (repository != null) {
                    repository.killAll();
                }
            }
        } else if (currentVoltage <= 190.0) {
            // Low Voltage Warning (<= 190V)
            if (!"WARNING".equals(lastState) && !"CRITICAL".equals(lastState)) {
                prefs.edit().putString("alert_state", "WARNING").apply();
                showCriticalNotification("Low Voltage Warning",
                        "Voltage is low at " + String.format(Locale.getDefault(), "%.1fV", currentVoltage) + ". Monitor closely.");
            }
        } else {
            // Normal voltage (> 190V)
            prefs.edit().putString("alert_state", "NORMAL").apply();
        }
    }

    private void showCriticalNotification(String title, String message) {
        if (!isUserLoggedIn()) return;

        Intent intent = new Intent(this, DashboardActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, intent, 
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notification = new NotificationCompat.Builder(this, CRITICAL_CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(message)
                .setSmallIcon(R.drawable.ic_bolt)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setFullScreenIntent(pendingIntent, true)
                .setAutoCancel(true)
                .build();

        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(2, notification);
        }
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID,
                    "Monitoring Service",
                    NotificationManager.IMPORTANCE_LOW
            );
            
            NotificationChannel criticalChannel = new NotificationChannel(
                    CRITICAL_CHANNEL_ID,
                    "Critical Alerts",
                    NotificationManager.IMPORTANCE_HIGH
            );
            criticalChannel.setDescription("Important alerts regarding voltage and power safety");

            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(serviceChannel);
                manager.createNotificationChannel(criticalChannel);
            }
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (repository != null) {
            repository.voltage.removeObserver(voltageObserver);
        }
    }
}
