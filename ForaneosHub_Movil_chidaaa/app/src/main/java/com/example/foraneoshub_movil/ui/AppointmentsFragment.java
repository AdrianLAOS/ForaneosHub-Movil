package com.example.foraneoshub_movil.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.example.foraneoshub_movil.R;
import com.example.foraneoshub_movil.config.Config;
import com.example.foraneoshub_movil.databinding.FragmentAppointmentsLandlordBinding;
import com.example.foraneoshub_movil.databinding.FragmentAppointmentsStudentBinding;
import com.example.foraneoshub_movil.databinding.DialogAppointmentDetailsBinding;
import com.example.foraneoshub_movil.databinding.DialogRejectionReasonBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

public class AppointmentsFragment extends Fragment {

    private FragmentAppointmentsLandlordBinding landlordBinding;
    private FragmentAppointmentsStudentBinding studentBinding;
    private String userRole, userId;
    private SharedPreferences prefs;
    private static final String PREFS_NAME = "ForaneosPrefs";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        userRole = prefs.getString("user_role", "student");
        userId = prefs.getString("user_id", "");

        String email = prefs.getString("user_email", "");
        if (email.contains("prueba2")) userId = "8";
        else if (email.contains("prueba1")) userId = "1";

        if ("landlord".equals(userRole)) {
            landlordBinding = FragmentAppointmentsLandlordBinding.inflate(inflater, container, false);
            return landlordBinding.getRoot();
        } else {
            studentBinding = FragmentAppointmentsStudentBinding.inflate(inflater, container, false);
            return studentBinding.getRoot();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshData();
    }

    private void refreshData() {
        if (!isAdded()) return;
        if ("landlord".equals(userRole)) refreshLandlordCitas();
        else refreshStudentCitas();
    }

    private void refreshStudentCitas() {
        String url = Config.BASE_URL + "obtener_citas.php?estudiante_id=" + userId + "&t=" + System.currentTimeMillis();
        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                if (studentBinding == null) return;
                JSONArray array = new JSONArray(response);
                int p = 0, a = 0, r = 0;
                studentBinding.layoutRecentAppointments.removeAllViews();
                int visibleCount = 0;
                for (int i = 0; i < array.length(); i++) {
                    JSONObject cita = array.getJSONObject(i);
                    String citaId = cita.optString("id");
                    
                    if (isAppointmentDeleted(citaId)) continue;

                    String st = cita.optString("estado", "pendiente").toLowerCase().trim();
                    if (st.contains("acept") || st.contains("confirm")) a++;
                    else if (st.contains("rechaz") || st.contains("cancel")) r++;
                    else p++;
                    
                    addStudentCard(cita);
                    visibleCount++;
                }
                studentBinding.tvStudentPendingCount.setText(String.valueOf(p));
                studentBinding.tvStudentAcceptedCount.setText(String.valueOf(a));
                studentBinding.tvStudentCancelledCount.setText(String.valueOf(r));
                studentBinding.tvEmptyAppointments.setVisibility(visibleCount == 0 ? View.VISIBLE : View.GONE);
                studentBinding.layoutRecentAppointments.setVisibility(visibleCount > 0 ? View.VISIBLE : View.GONE);
            } catch (Exception e) { Log.e("API", "Error refresh student"); }
        }, error -> Log.e("API", "Error red"));
        request.setShouldCache(false);
        Volley.newRequestQueue(requireContext()).add(request);
        
        studentBinding.btnScheduleVisit.setOnClickListener(v -> {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Config.DOMAIN_URL + "/ForaneosHubFi/Interfaces%20y%20Estilos/Index.html")));
        });
    }

    private void addStudentCard(JSONObject cita) throws JSONException {
        String citaId = cita.optString("id");
        MaterialCardView card = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 32);
        card.setLayoutParams(lp); card.setCardBackgroundColor(Color.WHITE); card.setRadius(32); card.setStrokeWidth(8);
        card.setCardElevation(6);
        
        String st = cita.optString("estado", "pendiente").toLowerCase().trim();
        int color = Color.parseColor("#FFB300"); String txt = "PENDIENTE";
        
        boolean isRechazada = st.contains("rechaz") || st.contains("cancel");
        boolean isAceptada = st.contains("acept") || st.contains("confirm");

        if (isAceptada) { color = Color.parseColor("#2E7D32"); txt = "ACEPTADA ✅"; }
        else if (isRechazada) { color = Color.parseColor("#D32F2F"); txt = "RECHAZADA ❌"; }
        
        card.setStrokeColor(color);
        LinearLayout lay = new LinearLayout(requireContext()); lay.setOrientation(LinearLayout.VERTICAL); lay.setPadding(48, 40, 48, 40);
        
        TextView t1 = new TextView(requireContext()); t1.setText("Propiedad ID: " + cita.optString("propiedad_id"));
        t1.setTextColor(Color.BLACK); t1.setTextSize(18); t1.setTypeface(null, Typeface.BOLD);
        
        TextView t2 = new TextView(requireContext()); 
        t2.setText("Fecha: " + cita.optString("fecha_visita", cita.optString("fecha_visit", "Pendiente")));
        t2.setTextColor(Color.GRAY);
        t2.setTextSize(14);
        
        lay.addView(t1); lay.addView(t2);
        
        if (isRechazada) {
            String motivo = cita.optString("motivo_rechazo", "").trim();
            if (motivo.isEmpty() || motivo.equalsIgnoreCase("null")) motivo = "No especificado";
            
            TextView t4 = new TextView(requireContext());
            t4.setText("Motivo: " + motivo);
            t4.setTextColor(Color.parseColor("#C62828")); 
            t4.setTextSize(14); 
            t4.setPadding(0, 16, 0, 8);
            t4.setTypeface(null, Typeface.ITALIC);
            lay.addView(t4);
        }
        
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, 12, 0, 0);

        MaterialButton btnDelete = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnDelete.setIcon(ContextCompat.getDrawable(requireContext(), android.R.drawable.ic_menu_delete));
        btnDelete.setIconTint(android.content.res.ColorStateList.valueOf(Color.RED));
        btnDelete.setPadding(0,0,0,0);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(dpToPx(40), dpToPx(40));
        btnDelete.setLayoutParams(btnLp);
        btnDelete.setOnClickListener(v -> {
            markAppointmentAsDeleted(citaId);
            card.setVisibility(View.GONE);
            refreshData();
        });
        row.addView(btnDelete);

        TextView t3 = new TextView(requireContext()); t3.setText(txt); t3.setTextColor(color); 
        t3.setTypeface(null, Typeface.BOLD);
        t3.setTextSize(16);
        LinearLayout.LayoutParams t3lp = new LinearLayout.LayoutParams(0, -2, 1);
        t3.setLayoutParams(t3lp);
        t3.setGravity(Gravity.END);
        row.addView(t3);
        
        lay.addView(row); card.addView(lay);
        studentBinding.layoutRecentAppointments.addView(card);
    }

    private void refreshLandlordCitas() {
        String url = Config.BASE_URL + "obtener_citas.php?arrendador_id=" + userId + "&t=" + System.currentTimeMillis();
        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                if (landlordBinding == null) return;
                landlordBinding.layoutAppointmentsList.removeAllViews();
                landlordBinding.layoutHistoryList.removeAllViews();
                JSONArray array = new JSONArray(response);
                int p = 0, a = 0;
                for (int i = 0; i < array.length(); i++) {
                    JSONObject cita = array.getJSONObject(i);
                    String citaId = cita.optString("id");
                    if (isAppointmentDeleted(citaId)) continue;

                    String st = cita.optString("estado", "pendiente").toLowerCase().trim();
                    if (st.contains("pendiente")) { 
                        p++; addLandlordCard(cita, landlordBinding.layoutAppointmentsList, true); 
                    } else {
                        if (st.contains("acept") || st.contains("confirm")) a++;
                        addLandlordCard(cita, landlordBinding.layoutHistoryList, false);
                    }
                }
                landlordBinding.tvPendingAppointmentsCount.setText(String.valueOf(p));
                landlordBinding.tvAcceptedAppointmentsCount.setText(String.valueOf(a));
                landlordBinding.tvEmptyAppointments.setVisibility(p == 0 ? View.VISIBLE : View.GONE);
            } catch (Exception e) {}
        }, error -> {});
        request.setShouldCache(false);
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void addLandlordCard(JSONObject cita, LinearLayout container, boolean isActionable) {
        String citaId = cita.optString("id");
        MaterialCardView card = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 24);
        card.setLayoutParams(lp); card.setCardBackgroundColor(Color.WHITE); card.setRadius(24); card.setStrokeWidth(4);
        
        String st = cita.optString("estado", "pendiente").toLowerCase().trim();
        int color = Color.parseColor("#1B5E20");
        if (st.contains("rechaz") || st.contains("cancel")) color = Color.RED;
        else if (st.contains("pendiente")) color = Color.parseColor("#FFB300");
        
        card.setStrokeColor(color);
        
        LinearLayout lay = new LinearLayout(requireContext()); lay.setOrientation(LinearLayout.VERTICAL); lay.setPadding(40, 40, 40, 40);
        TextView t = new TextView(requireContext()); t.setText("Estudiante: " + cita.optString("nombre_estudiante"));
        t.setTextColor(Color.BLACK); t.setTypeface(null, Typeface.BOLD);
        
        TextView t2 = new TextView(requireContext());
        t2.setText("Fecha: " + cita.optString("fecha_visita") + "\nEstado: " + st.toUpperCase());
        t2.setTextSize(12);
        
        lay.addView(t); lay.addView(t2);

        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        
        MaterialButton btnDelete = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnDelete.setIcon(ContextCompat.getDrawable(requireContext(), android.R.drawable.ic_menu_delete));
        btnDelete.setIconTint(android.content.res.ColorStateList.valueOf(Color.RED));
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(dpToPx(40), dpToPx(40));
        btnDelete.setLayoutParams(btnLp);
        btnDelete.setOnClickListener(v -> {
            markAppointmentAsDeleted(citaId);
            card.setVisibility(View.GONE);
            refreshData();
        });
        row.addView(btnDelete);
        lay.addView(row);

        card.addView(lay);
        if (isActionable) card.setOnClickListener(v -> showDetails(cita));
        container.addView(card);
    }

    private boolean isAppointmentDeleted(String id) {
        String userUniqueKey = prefs.getString("user_id", "0");
        String deleted = prefs.getString("deleted_appointments_local_" + userUniqueKey, "");
        return deleted.contains("[" + id + "]");
    }

    private void markAppointmentAsDeleted(String id) {
        String userUniqueKey = prefs.getString("user_id", "0");
        String deleted = prefs.getString("deleted_appointments_local_" + userUniqueKey, "");
        prefs.edit().putString("deleted_appointments_local_" + userUniqueKey, deleted + "[" + id + "]").apply();
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density);
    }

    private void showDetails(JSONObject cita) {
        AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
        DialogAppointmentDetailsBinding db = DialogAppointmentDetailsBinding.inflate(getLayoutInflater());
        b.setView(db.getRoot());
        db.tvDetailsStudentName.setText(cita.optString("nombre_estudiante"));
        db.tvDetailsDateTime.setText(cita.optString("fecha_visita") + " " + cita.optString("horario"));
        db.tvDetailsNotes.setText(cita.optString("notas", cita.optString("notes", "Sin notas")));
        AlertDialog d = b.create();
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        
        db.btnAcceptAppoint.setOnClickListener(v -> { 
            updateStatus(cita.optString("id"), "confirmada", "");
            d.dismiss(); 
        });
        
        db.btnRejectAppoint.setOnClickListener(v -> { 
            d.dismiss();
            showRejectionReasonDialog(cita.optString("id"));
        });
        
        db.btnDetailsCloseAppoint.setOnClickListener(v -> d.dismiss());
        d.show();
    }

    private void showRejectionReasonDialog(String citaId) {
        AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
        DialogRejectionReasonBinding rb = DialogRejectionReasonBinding.inflate(getLayoutInflater());
        b.setView(rb.getRoot());
        AlertDialog d = b.create();
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        
        rb.btnSubmitRejection.setOnClickListener(v -> {
            String reason = rb.etRejectionReason.getText().toString().trim();
            if (reason.isEmpty()) { rb.etRejectionReason.setError("Escribe un motivo"); return; }
            updateStatus(citaId, "rechazada", reason);
            d.dismiss();
        });
        d.show();
    }

    private void updateStatus(final String id, final String st, final String msg) {
        String url = Config.BASE_URL + "actualizar_cita.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, 
            r -> {
                Toast.makeText(getContext(), "Cita actualizada correctamente", Toast.LENGTH_SHORT).show();
                refreshData();
            }, 
            e -> Toast.makeText(getContext(), "Error al actualizar", Toast.LENGTH_SHORT).show()
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("id", id);
                params.put("estado", st);
                params.put("motivo_rechazo", msg);
                return params;
            }
        };
        req.setShouldCache(false);
        Volley.newRequestQueue(requireContext()).add(req);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); landlordBinding = null; studentBinding = null; }
}
