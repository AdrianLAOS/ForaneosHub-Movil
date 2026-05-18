package com.example.foraneoshub_movil;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import com.example.foraneoshub_movil.databinding.ActivityMainBinding;
import com.example.foraneoshub_movil.databinding.DialogNotificationsHistoryBinding;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private NavController navController;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment);
        
        if (navHostFragment != null) {
            navController = navHostFragment.getNavController();
            setupCustomBottomNav();
        }

        checkUserRole();
    }

    private void checkUserRole() {
        SharedPreferences prefs = getSharedPreferences("ForaneosPrefs", Context.MODE_PRIVATE);
        String userRole = prefs.getString("user_role", "student");

        if ("student".equals(userRole)) {
            binding.navTenantsBtn.setVisibility(View.GONE);
        } else {
            binding.navTenantsBtn.setVisibility(View.VISIBLE);
        }
    }

    private void setupCustomBottomNav() {
        // Safe navigation options to prevent crashes and backstack mess
        NavOptions navOptions = new NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setPopUpTo(R.id.nav_home, false)
                .build();

        binding.navHomeBtn.setOnClickListener(v -> navController.navigate(R.id.nav_home, null, navOptions));
        binding.navTenantsBtn.setOnClickListener(v -> navController.navigate(R.id.nav_tenants, null, navOptions));
        binding.navAppointmentsBtn.setOnClickListener(v -> navController.navigate(R.id.nav_appointments, null, navOptions));
        binding.navPaymentsBtn.setOnClickListener(v -> navController.navigate(R.id.nav_payments, null, navOptions));
        binding.navMaintenanceBtn.setOnClickListener(v -> navController.navigate(R.id.nav_reports, null, navOptions));
        binding.navCommunityBtn.setOnClickListener(v -> navController.navigate(R.id.nav_community, null, navOptions));
        binding.navProfileBtn.setOnClickListener(v -> navController.navigate(R.id.nav_profile, null, navOptions));
    }

    public void showNotificationsDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        DialogNotificationsHistoryBinding notifBinding = DialogNotificationsHistoryBinding.inflate(getLayoutInflater());
        builder.setView(notifBinding.getRoot());

        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        notifBinding.btnCloseNotifications.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }
}