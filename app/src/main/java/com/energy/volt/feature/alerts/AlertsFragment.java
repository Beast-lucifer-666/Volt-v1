package com.energy.volt.feature.alerts;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.energy.volt.R;
import com.energy.volt.feature.dashboard.CustomFloatingNavBar;
import com.energy.volt.feature.dashboard.DashboardActivity;
import java.util.List;
import java.util.Locale;

public class AlertsFragment extends Fragment {

    private AlertsViewModel viewModel;
    private TextView tvAlertsSummary, tvActiveBadge, tvAlertTemp, tvAlertHumidity, tvAlertVoltage, tvAlertCurrent, tvVoltageStatus, tvCurrentStatus;
    private LinearLayout llCriticalAlerts, llWarningAlerts, llInfoAlerts;
    private View tvCriticalLabel, tvWarningLabel;

    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                // Permission handled
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_alerts, container, false);
        viewModel = new ViewModelProvider(this).get(AlertsViewModel.class);

        createNotificationChannel();
        checkNotificationPermission();

        tvAlertsSummary = view.findViewById(R.id.tvAlertsSummary);
        tvActiveBadge = view.findViewById(R.id.tvActiveBadge);
        tvAlertTemp = view.findViewById(R.id.tvAlertTemp);
        tvAlertHumidity = view.findViewById(R.id.tvAlertHumidity);
        tvAlertVoltage = view.findViewById(R.id.tvAlertVoltage);
        tvAlertCurrent = view.findViewById(R.id.tvAlertCurrent);
        tvVoltageStatus = view.findViewById(R.id.tvVoltageStatus);
        tvCurrentStatus = view.findViewById(R.id.tvCurrentStatus);
        
        llCriticalAlerts = view.findViewById(R.id.llCriticalAlerts);
        llWarningAlerts = view.findViewById(R.id.llWarningAlerts);
        llInfoAlerts = view.findViewById(R.id.llInfoAlerts);
        
        tvCriticalLabel = view.findViewById(R.id.tvCriticalLabel);
        tvWarningLabel = view.findViewById(R.id.tvWarningLabel);

        observeViewModel();

        return view;
    }

    private void observeViewModel() {
        viewModel.getTemperature().observe(getViewLifecycleOwner(), t -> 
            tvAlertTemp.setText(String.format(Locale.getDefault(), "%.1f°C", t)));
            
        viewModel.getHumidity().observe(getViewLifecycleOwner(), h -> 
            tvAlertHumidity.setText(String.format(Locale.getDefault(), "%d%%", h)));

        viewModel.getVoltage().observe(getViewLifecycleOwner(), v -> {
            tvAlertVoltage.setText(String.format(Locale.getDefault(), "%.1f V", v));
            if (v <= 5.0) {
                tvVoltageStatus.setText("OFFLINE");
                tvVoltageStatus.setTextColor(0xFF9E9E9E);
                tvVoltageStatus.setBackgroundColor(0x1A9E9E9E);
            } else if (v <= 185.0) {
                tvVoltageStatus.setText("CRITICAL");
                tvVoltageStatus.setTextColor(0xFFFF5252);
                tvVoltageStatus.setBackgroundColor(0x1AFF5252);
            } else if (v <= 190.0) {
                tvVoltageStatus.setText("WARNING");
                tvVoltageStatus.setTextColor(0xFFFFA726);
                tvVoltageStatus.setBackgroundColor(0x1AFFA726);
            } else {
                tvVoltageStatus.setText("SAFE");
                tvVoltageStatus.setTextColor(0xFF00E5CC);
                tvVoltageStatus.setBackgroundColor(0x1A00E5CC);
            }
        });

        viewModel.getCurrentAmps().observe(getViewLifecycleOwner(), a -> {
            tvAlertCurrent.setText(String.format(Locale.getDefault(), "%.2f A", a));
            if (a <= 0.05) {
                tvCurrentStatus.setText("OFFLINE");
                tvCurrentStatus.setTextColor(0xFF9E9E9E);
                tvCurrentStatus.setBackgroundColor(0x1A9E9E9E);
            } else if (a > 15.0) {
                tvCurrentStatus.setText("HIGH");
                tvCurrentStatus.setTextColor(0xFFFF5252);
                tvCurrentStatus.setBackgroundColor(0x1AFF5252);
            } else {
                tvCurrentStatus.setText("STABLE");
                tvCurrentStatus.setTextColor(0xFF00E5CC);
                tvCurrentStatus.setBackgroundColor(0x1A00E5CC);
            }
        });

        viewModel.getActiveAlerts().observe(getViewLifecycleOwner(), this::updateAlertsUI);
        
        viewModel.getCriticalNotification().observe(getViewLifecycleOwner(), alert -> {
            if (alert != null) {
                showNotification(alert);
            }
        });
    }

    private void updateAlertsUI(List<Alert> alerts) {
        llCriticalAlerts.removeAllViews();
        llWarningAlerts.removeAllViews();
        llInfoAlerts.removeAllViews();

        // Add Current System Electrical Conditions card to INFO section
        View conditionsView = LayoutInflater.from(getContext()).inflate(R.layout.item_alert, null);
        TextView tvTitle = conditionsView.findViewById(R.id.tvAlertTitle);
        TextView tvMsg = conditionsView.findViewById(R.id.tvAlertMessage);
        TextView tvTime = conditionsView.findViewById(R.id.tvAlertTime);
        TextView btnAction = conditionsView.findViewById(R.id.btnAlertAction);
        View indicator = conditionsView.findViewById(R.id.viewIndicator);
        ImageView ivIcon = conditionsView.findViewById(R.id.ivAlertIcon);

        tvTitle.setText("System Electrical Status");
        Double v = viewModel.getVoltage().getValue();
        Double a = viewModel.getCurrentAmps().getValue();
        Double t = viewModel.getTemperature().getValue();
        Integer h = viewModel.getHumidity().getValue();

        String voltageState = (v == null || v <= 5) ? "Offline" : (v <= 185 ? "Critical Low (<185V)" : (v <= 190 ? "Low Voltage Warning" : "Safe"));
        String currentStr = String.format(Locale.getDefault(), "%.2f A", (a != null ? a : 0.0));
        String tempStr = String.format(Locale.getDefault(), "%.1f°C", (t != null ? t : 0.0));
        int humVal = (h != null ? h : 0);

        tvMsg.setText(String.format(Locale.getDefault(), "Voltage: %.1fV (%s) | Current: %s | Temp: %s, Humidity: %d%%", 
                (v != null ? v : 0.0), voltageState, currentStr, tempStr, humVal));
        tvTime.setText("Live Monitoring Active");
        btnAction.setText("View Details");
        indicator.setBackgroundColor(0xFF00E5CC);
        if (ivIcon != null) ivIcon.setImageResource(R.drawable.ic_bolt);

        btnAction.setOnClickListener(view -> {
            CustomFloatingNavBar nav = getActivity() != null ? getActivity().findViewById(R.id.bottom_navigation) : null;
            if (nav != null) nav.setSelectedItemId(R.id.nav_analytics);
        });

        llInfoAlerts.addView(conditionsView);

        int criticalCount = 0;
        int warningCount = 0;

        for (Alert alert : alerts) {
            View alertView = LayoutInflater.from(getContext()).inflate(R.layout.item_alert, null);
            TextView tTitle = alertView.findViewById(R.id.tvAlertTitle);
            TextView tMsg = alertView.findViewById(R.id.tvAlertMessage);
            TextView tTime = alertView.findViewById(R.id.tvAlertTime);
            TextView bAction = alertView.findViewById(R.id.btnAlertAction);
            View ind = alertView.findViewById(R.id.viewIndicator);

            tTitle.setText(alert.getTitle());
            tMsg.setText(alert.getMessage());
            tTime.setText(alert.getTime());
            bAction.setText(alert.getActionText());

            bAction.setOnClickListener(view -> {
                String action = alert.getActionText();
                CustomFloatingNavBar nav = getActivity() != null ? getActivity().findViewById(R.id.bottom_navigation) : null;
                if ("Kill All".equals(action)) {
                    viewModel.killAll();
                } else if ("Turn off AC".equals(action)) {
                    viewModel.setAcPower(false);
                } else if ("Go to Relays".equals(action) || "View".equals(action)) {
                    if (nav != null) nav.setSelectedItemId(R.id.nav_relays);
                } else if ("Details".equals(action)) {
                    if (nav != null) nav.setSelectedItemId(R.id.nav_analytics);
                }
            });

            if (alert.getType() == Alert.Type.CRITICAL) {
                ind.setBackgroundColor(0xFFFF5252);
                llCriticalAlerts.addView(alertView);
                criticalCount++;
            } else if (alert.getType() == Alert.Type.WARNING) {
                ind.setBackgroundColor(0xFFFFC107);
                llWarningAlerts.addView(alertView);
                warningCount++;
            } else {
                ind.setBackgroundColor(0xFF00E5CC);
                llInfoAlerts.addView(alertView);
            }
        }

        tvCriticalLabel.setVisibility(criticalCount > 0 ? View.VISIBLE : View.GONE);
        tvWarningLabel.setVisibility(warningCount > 0 ? View.VISIBLE : View.GONE);
        
        int totalActive = criticalCount + warningCount;
        tvAlertsSummary.setText(String.format(Locale.getDefault(), "%d need your attention", totalActive));
        if (totalActive > 0) {
            tvActiveBadge.setVisibility(View.VISIBLE);
            tvActiveBadge.setText(String.format(Locale.getDefault(), "%d Active", totalActive));
        } else {
            tvActiveBadge.setVisibility(View.GONE);
        }
    }

    private void checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel("alerts_channel", "System Alerts", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Critical system alerts and warnings");
            NotificationManager manager = requireContext().getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void showNotification(Alert alert) {
        Intent intent = new Intent(requireContext(), DashboardActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(requireContext(), 0, intent, PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(requireContext(), "alerts_channel")
                .setSmallIcon(R.drawable.ic_bolt)
                .setContentTitle(alert.getTitle())
                .setContentText(alert.getMessage())
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        NotificationManagerCompat notificationManager = NotificationManagerCompat.from(requireContext());
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            notificationManager.notify((int) System.currentTimeMillis(), builder.build());
        }
    }
}
