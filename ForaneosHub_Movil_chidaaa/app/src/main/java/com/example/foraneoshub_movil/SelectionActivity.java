package com.example.foraneoshub_movil;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.example.foraneoshub_movil.databinding.ActivitySelectionBinding;

public class SelectionActivity extends AppCompatActivity {

    private ActivitySelectionBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // Check if user is already logged in
        SharedPreferences prefs = getSharedPreferences("ForaneosPrefs", MODE_PRIVATE);
        if (prefs.contains("is_logged_in") && prefs.getBoolean("is_logged_in", false)) {
            startMainActivity();
            return;
        }

        binding = ActivitySelectionBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnLandlord.setOnClickListener(v -> goToLogin("landlord"));
        binding.btnStudent.setOnClickListener(v -> goToLogin("student"));
    }

    private void goToLogin(String role) {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.putExtra("selected_role", role);
        startActivity(intent);
    }

    private void startMainActivity() {
        Intent intent = new Intent(this, MainActivity.class);
        startActivity(intent);
        finish();
    }
}