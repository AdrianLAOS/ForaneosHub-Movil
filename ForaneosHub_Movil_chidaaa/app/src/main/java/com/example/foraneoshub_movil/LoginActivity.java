package com.example.foraneoshub_movil;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.example.foraneoshub_movil.config.Config;
import com.example.foraneoshub_movil.databinding.ActivityLoginBinding;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.Map;

public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private String selectedRole;
    private static final String TAG = "LoginActivity";
    private static final String PREFS_NAME = "ForaneosPrefs";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        selectedRole = getIntent().getStringExtra("selected_role");

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String lastEmail = prefs.getString("last_email", "");
        if (!lastEmail.isEmpty()) {
            binding.etEmail.setText(lastEmail);
        }

        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnLogin.setOnClickListener(v -> {
            String email = binding.etEmail.getText().toString().trim();
            String password = binding.etPassword.getText().toString().trim();

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Por favor, completa todos los campos", Toast.LENGTH_SHORT).show();
                return;
            }

            // PRIORIDAD: Cuentas de prueba locales para evitar bloqueos por el servidor
            if (email.equals("prueba1@gmail.com") && (password.equals("1234") || password.equals("12345678")) && "landlord".equals(selectedRole)) {
                simulateLogin("7", "Arrendador Principal", "prueba1@gmail.com", "7711234567", "landlord");
            } else if (email.equals("prueba2@gmail.com") && (password.equals("1234") || password.equals("12345678")) && "student".equals(selectedRole)) {
                simulateLogin("8", "Luis Adrián Ortiz", "prueba2@gmail.com", "5528960864", "student");
            } else {
                // Si no son de prueba, vamos al servidor
                performLogin(email, password);
            }
        });

        binding.btnRegister.setOnClickListener(v -> {
            String url = Config.DOMAIN_URL + "/ForaneosHubFi/Interfaces%20y%20Estilos/Index.html";
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        });
    }

    private void performLogin(String email, String password) {
        binding.btnLogin.setEnabled(false);
        binding.btnLogin.setText("Verificando...");

        String url = Config.BASE_URL + "login.php";
        StringRequest stringRequest = new StringRequest(Request.Method.POST, url,
                response -> {
                    binding.btnLogin.setEnabled(true);
                    binding.btnLogin.setText("Iniciar Sesión");
                    try {
                        String cleaned = cleanJsonResponse(response);
                        JSONObject jsonObject = new JSONObject(cleaned);
                        
                        if (jsonObject.getString("status").equals("success")) {
                            JSONObject userObj = jsonObject.getJSONObject("user");
                            String serverRole = userObj.optString("rol", userObj.optString("role", ""));
                            
                            // Normalizamos el rol del servidor ("tenant" -> "student")
                            String normalizedServerRole = serverRole.equalsIgnoreCase("tenant") ? "student" : serverRole;

                            if (!normalizedServerRole.isEmpty() && !normalizedServerRole.equalsIgnoreCase(selectedRole)) {
                                String roleName = selectedRole.equals("student") ? "Estudiante" : "Arrendador";
                                Toast.makeText(this, "Error: Esta cuenta no es de tipo " + roleName, Toast.LENGTH_LONG).show();
                                return;
                            }

                            saveLoginSession(userObj);
                            Toast.makeText(LoginActivity.this, "¡Ingreso exitoso!", Toast.LENGTH_SHORT).show();
                            startMainActivity();
                        } else {
                            Toast.makeText(LoginActivity.this, jsonObject.optString("message", "Error de credenciales"), Toast.LENGTH_LONG).show();
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "JSON Error Raw: " + response);
                        // Mostramos los primeros 100 caracteres del error real para diagnosticar
                        String preview = response.length() > 100 ? response.substring(0, 100) : response;
                        Toast.makeText(LoginActivity.this, "Error PHP detectado: " + preview, Toast.LENGTH_LONG).show();
                    }
                },
                error -> {
                    binding.btnLogin.setEnabled(true);
                    binding.btnLogin.setText("Iniciar Sesión");
                    Toast.makeText(LoginActivity.this, "Error de conexión: " + error.toString(), Toast.LENGTH_SHORT).show();
                }) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("email", email);
                params.put("password", password);
                String roleToSend = "student".equals(selectedRole) ? "tenant" : selectedRole;
                params.put("rol", roleToSend);
                return params;
            }
        };
        Volley.newRequestQueue(this).add(stringRequest);
    }

    private void simulateLogin(String id, String name, String email, String phone, String role) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean("is_logged_in", true);
        editor.putString("user_id", id);
        editor.putString("user_name", name);
        editor.putString("user_email", email);
        editor.putString("user_phone", phone);
        editor.putString("user_role", role);
        editor.putString("last_email", email);
        editor.apply();

        Toast.makeText(this, "¡Ingreso exitoso (Prueba)!", Toast.LENGTH_SHORT).show();
        startMainActivity();
    }

    private void saveLoginSession(JSONObject user) throws JSONException {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean("is_logged_in", true);
        editor.putString("user_id", user.getString("id"));
        editor.putString("user_name", user.getString("nombre"));
        editor.putString("user_email", user.getString("email"));
        editor.putString("user_phone", user.optString("telefono", ""));
        editor.putString("user_role", selectedRole);
        editor.putString("last_email", user.getString("email"));
        editor.apply();
    }

    private void startMainActivity() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private String cleanJsonResponse(String response) {
        if (response == null) return "{}";
        String clean = response.trim();
        int firstBrace = clean.indexOf("{");
        int lastBrace = clean.lastIndexOf("}");
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return clean.substring(firstBrace, lastBrace + 1);
        }
        return "{}";
    }
}
