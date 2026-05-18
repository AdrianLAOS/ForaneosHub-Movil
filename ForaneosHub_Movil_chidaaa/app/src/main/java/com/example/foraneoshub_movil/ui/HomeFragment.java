package com.example.foraneoshub_movil.ui;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.example.foraneoshub_movil.R;
import com.example.foraneoshub_movil.config.Config;
import com.example.foraneoshub_movil.databinding.FragmentHomeBinding;
import com.example.foraneoshub_movil.databinding.FragmentHomeLandlordBinding;
import com.example.foraneoshub_movil.databinding.DialogCreateNoticeBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

public class HomeFragment extends Fragment {

    private FragmentHomeBinding studentBinding;
    private FragmentHomeLandlordBinding landlordBinding;
    private DialogCreateNoticeBinding dialogNoticeBinding;
    private String userRole;
    private String userEmail; 
    private String userId;
    private String encodedImage = ""; 
    private ActivityResultLauncher<String> galleryLauncher;
    private static final String PREFS_NAME = "ForaneosPrefs";
    private static final String TAG = "HomeFragment";

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        galleryLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null && dialogNoticeBinding != null) {
                dialogNoticeBinding.ivNoticePreview.setVisibility(View.VISIBLE);
                dialogNoticeBinding.ivNoticePreview.setImageURI(uri);
                dialogNoticeBinding.layoutNoticeImageDesc.setVisibility(View.VISIBLE);
                encodedImage = encodeImage(uri);
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        userRole = prefs.getString("user_role", "student");
        userEmail = prefs.getString("user_email", "");
        userId = prefs.getString("user_id", "0");

        if ("landlord".equals(userRole)) {
            landlordBinding = FragmentHomeLandlordBinding.inflate(inflater, container, false);
            return landlordBinding.getRoot();
        } else {
            studentBinding = FragmentHomeBinding.inflate(inflater, container, false);
            return studentBinding.getRoot();
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String userName = prefs.getString("user_name", "Usuario");

        if ("landlord".equals(userRole)) setupLandlordUI(userName);
        else setupStudentUI(userName);
    }

    @Override
    public void onResume() {
        super.onResume();
        if ("student".equals(userRole) && studentBinding != null) {
            fetchStudentNotifications();
            fetchHouseNotices();
        }
    }

    private void setupStudentUI(String name) {
        studentBinding.tvAppTitle.setText("¡Hola, " + name.split(" ")[0] + "!");
        View.OnClickListener toPayments = v -> NavHostFragment.findNavController(this).navigate(R.id.nav_payments);
        studentBinding.cardUploadPayment.setOnClickListener(toPayments);
        studentBinding.cardAnonymousComplaint.setOnClickListener(v -> {
            Bundle b = new Bundle(); b.putBoolean("open_complaint", true);
            NavHostFragment.findNavController(this).navigate(R.id.nav_community, b);
        });
        
        fetchStudentNotifications();
        fetchHouseNotices();
    }

    private void fetchStudentNotifications() {
        if (studentBinding == null) return;
        studentBinding.layoutRecentNotificationsStudent.removeAllViews();
        studentBinding.tvEmptyNotificationsStudent.setVisibility(View.VISIBLE);
        studentBinding.layoutRecentNotificationsStudent.setVisibility(View.GONE);

        checkPendingPaymentNotification();
        checkNewNoticesNotification();
        checkReportsStatusNotification();
    }

    private void checkPendingPaymentNotification() {
        if (userEmail.isEmpty()) return;
        String url = Config.BASE_URL + "obtener_pago_estudiante.php?email=" + userEmail.trim();
        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                String cleaned = cleanJsonResponse(response);
                JSONObject obj = null;
                if (cleaned.startsWith("{")) {
                    obj = new JSONObject(cleaned);
                } else if (cleaned.startsWith("[")) {
                    JSONArray arr = new JSONArray(cleaned);
                    if (arr.length() > 0) obj = arr.getJSONObject(0);
                }

                if (obj != null) {
                    String status = obj.optString("status", obj.optString("estado", "pendiente"));
                    String monto = obj.optString("monto", "0");
                    if (!status.equalsIgnoreCase("aceptado") && !status.equalsIgnoreCase("approved") && !monto.equals("0")) {
                        addNotificationItemStudent("💰 Tienes un pago pendiente de $" + monto, R.id.nav_payments);
                    }
                }
            } catch (Exception e) {}
        }, null);
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void checkNewNoticesNotification() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String propertyId = prefs.getString("selected_property_id", "11");
        if (propertyId.equals("CASA_01")) propertyId = "11";
        else if (propertyId.equals("HAB_01")) propertyId = "12";

        String url = Config.BASE_URL + "obtener_avisos.php?id_propiedad=" + propertyId + "&id_usuario=" + userId;
        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                int unseen = 0;
                for (int i = 0; i < array.length(); i++) {
                    if (!isNoticeSeen(array.getJSONObject(i).optString("id"))) unseen++;
                }
                if (unseen > 0) addNotificationItemStudent("📢 Hay " + unseen + " aviso(s) nuevo(s) de la casa", R.id.nav_community);
            } catch (Exception e) {}
        }, null);
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void checkReportsStatusNotification() {
        String url = Config.BASE_URL + "obtener_reportes.php?id_usuario=" + userId + "&rol=student";
        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                int updates = 0;
                for (int i = 0; i < array.length(); i++) {
                    String status = array.getJSONObject(i).optString("estado", "");
                    if (status.equalsIgnoreCase("en_proceso") || status.equalsIgnoreCase("resuelto")) updates++;
                }
                if (updates > 0) addNotificationItemStudent("🛠️ " + updates + " de tus reportes tienen actualizaciones", R.id.nav_reports);
            } catch (Exception e) {}
        }, null);
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void addNotificationItemStudent(String text, int destinationId) {
        if (studentBinding == null) return;
        studentBinding.tvEmptyNotificationsStudent.setVisibility(View.GONE);
        studentBinding.layoutRecentNotificationsStudent.setVisibility(View.VISIBLE);
        MaterialCardView card = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 16);
        card.setLayoutParams(lp); card.setRadius(24); card.setCardElevation(2);
        card.setCardBackgroundColor(Color.parseColor("#F0FFF4")); card.setStrokeWidth(2); card.setStrokeColor(Color.parseColor("#10B981"));
        TextView tv = new TextView(requireContext()); tv.setText(text); tv.setPadding(32, 24, 32, 24); tv.setTextColor(Color.BLACK); tv.setTextSize(14); tv.setTypeface(null, Typeface.BOLD);
        card.addView(tv); card.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(destinationId));
        studentBinding.layoutRecentNotificationsStudent.addView(card);
    }

    private void fetchHouseNotices() {
        if (studentBinding == null) return;
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String propertyId = prefs.getString("selected_property_id", "11");
        if (propertyId.equals("CASA_01")) propertyId = "11";
        else if (propertyId.equals("HAB_01")) propertyId = "12";

        String url = Config.BASE_URL + "obtener_avisos.php?id_propiedad=" + propertyId + "&id_usuario=" + userId;

        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                if (studentBinding == null) return;
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                studentBinding.layoutHouseNotices.removeAllViews();
                
                int count = 0;
                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj = array.getJSONObject(i);
                    String id = obj.optString("id");
                    if (!isNoticeSeen(id)) {
                        addNoticeToStudentHome(obj);
                        count++;
                    }
                }
                
                if (count > 0) {
                    studentBinding.tvEmptyNotices.setVisibility(View.GONE);
                    studentBinding.layoutHouseNotices.setVisibility(View.VISIBLE);
                } else {
                    studentBinding.tvEmptyNotices.setVisibility(View.VISIBLE);
                    studentBinding.layoutHouseNotices.setVisibility(View.GONE);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error notices: " + e.getMessage());
            }
        }, error -> Log.e(TAG, "Error fetching notices"));
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private boolean isNoticeSeen(String id) {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String seen = prefs.getString("seen_notices_local_" + userId, "");
        return seen.contains("[" + id + "]");
    }

    private void markAsSeenLocally(String id) {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String seen = prefs.getString("seen_notices_local_" + userId, "");
        prefs.edit().putString("seen_notices_local_" + userId, seen + "[" + id + "]").apply();
    }

    private void addNoticeToStudentHome(JSONObject notice) throws JSONException {
        MaterialCardView card = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, 24);
        card.setLayoutParams(lp);
        card.setRadius(32);
        card.setCardElevation(4);
        card.setStrokeWidth(4);
        
        String urgency = notice.optString("urgencia", "baja").toLowerCase();
        int backgroundColor, strokeColor;
        
        if (urgency.equals("alta")) { backgroundColor = Color.parseColor("#FEE2E2"); strokeColor = Color.parseColor("#EF4444"); }
        else if (urgency.equals("media")) { backgroundColor = Color.parseColor("#FFedd5"); strokeColor = Color.parseColor("#F59E0B"); }
        else { backgroundColor = Color.parseColor("#F0FFF4"); strokeColor = Color.parseColor("#10B981"); }
        
        card.setCardBackgroundColor(ColorStateList.valueOf(backgroundColor));
        card.setStrokeColor(strokeColor);

        LinearLayout lay = new LinearLayout(requireContext());
        lay.setOrientation(LinearLayout.VERTICAL);
        lay.setPadding(40, 40, 40, 40);

        TextView title = new TextView(requireContext());
        title.setText(notice.optString("titulo", "Aviso"));
        title.setTextColor(Color.BLACK);
        title.setTextSize(16);
        title.setTypeface(null, Typeface.BOLD);

        TextView body = new TextView(requireContext());
        body.setText(notice.optString("contenido", ""));
        body.setPadding(0, 8, 0, 8);
        body.setTextColor(Color.parseColor("#4B5563"));

        lay.addView(title);
        lay.addView(body);

        String imgData = notice.optString("imagen", "");
        if (!imgData.isEmpty() && !imgData.equals("null")) {
            MaterialButton btnViewImage = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnViewImage.setText("Ver imagen");
            btnViewImage.setPadding(8, 0, 8, 0);
            btnViewImage.setOnClickListener(v -> showImageDialog(imgData, notice.optString("imagen_desc", "")));
            lay.addView(btnViewImage);
        }

        LinearLayout rowActions = new LinearLayout(requireContext());
        rowActions.setOrientation(LinearLayout.HORIZONTAL);
        rowActions.setPadding(0, 16, 0, 0);

        MaterialButton btnSeen = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonTonalStyle);
        btnSeen.setText("Visto"); btnSeen.setTextSize(10);
        btnSeen.setOnClickListener(v -> markAsSeen(notice.optString("id"), card));
        rowActions.addView(btnSeen);

        MaterialButton btnReply = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnReply.setText("Responder"); btnReply.setTextSize(10);
        LinearLayout.LayoutParams replyLp = new LinearLayout.LayoutParams(-2, -2);
        replyLp.setMarginStart(16);
        btnReply.setLayoutParams(replyLp);
        btnReply.setOnClickListener(v -> showReplyDialog(notice.optString("id")));
        rowActions.addView(btnReply);

        lay.addView(rowActions);

        TextView date = new TextView(requireContext());
        String d = notice.optString("fecha_evento", "");
        date.setText("📅 " + (d.isEmpty() || d.equals("null") ? notice.optString("fecha_creacion", "") : d));
        date.setTextSize(11); date.setPadding(0, 8, 0, 0); date.setTextColor(Color.GRAY);
        lay.addView(date);

        card.addView(lay);
        studentBinding.layoutHouseNotices.addView(card, 0); 
    }

    private void markAsSeen(String noticeId, View card) {
        markAsSeenLocally(noticeId);
        String url = Config.BASE_URL + "interactuar_aviso.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, response -> {
            card.setVisibility(View.GONE);
            Toast.makeText(getContext(), "Aviso archivado", Toast.LENGTH_SHORT).show();
        }, null) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>(); p.put("id_aviso", noticeId); p.put("id_usuario", userId); p.put("visto", "1"); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void showReplyDialog(String noticeId) {
        AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
        b.setTitle("Responder Aviso");
        final EditText input = new EditText(requireContext()); input.setHint("Escribe un comentario corto..."); b.setView(input);
        b.setPositiveButton("Enviar", (d, w) -> {
            String resp = input.getText().toString().trim();
            if (!resp.isEmpty()) sendReply(noticeId, resp);
        });
        b.setNegativeButton("Cancelar", null); b.show();
    }

    private void sendReply(String noticeId, String text) {
        String url = Config.BASE_URL + "interactuar_aviso.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, response -> Toast.makeText(getContext(), "Respuesta enviada", Toast.LENGTH_SHORT).show(), null) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>(); p.put("id_aviso", noticeId); p.put("id_usuario", userId); p.put("respuesta", text); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void showImageDialog(String base64, String desc) {
        try {
            byte[] bytes = Base64.decode(base64, Base64.NO_WRAP);
            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
            LinearLayout l = new LinearLayout(requireContext()); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(20, 20, 20, 20); l.setGravity(Gravity.CENTER);
            ImageView iv = new ImageView(requireContext()); iv.setImageBitmap(bmp); iv.setAdjustViewBounds(true); l.addView(iv);
            if (!desc.isEmpty()) {
                TextView tvDesc = new TextView(requireContext()); tvDesc.setText(desc); tvDesc.setPadding(0, 20, 0, 0); tvDesc.setTextColor(Color.BLACK); tvDesc.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); l.addView(tvDesc);
            }
            b.setView(l); b.setPositiveButton("Cerrar", null); b.show();
        } catch (Exception e) { Toast.makeText(getContext(), "Error al abrir imagen", Toast.LENGTH_SHORT).show(); }
    }

    private void setupLandlordUI(String name) {
        landlordBinding.tvPanelTitle.setText("Panel de " + name.split(" ")[0]);
        landlordBinding.btnQuickNotice.setOnClickListener(v -> showCreateNoticeDialog());
        landlordBinding.btnQuickPayments.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(R.id.nav_payments));
        fetchRecentNotifications();
    }

    private void fetchRecentNotifications() {
        if (landlordBinding == null) return;
        landlordBinding.layoutRecentNotifications.removeAllViews();
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String propertyId = prefs.getString("selected_property_id", "11");
        if (propertyId.equals("CASA_01")) propertyId = "11";
        else if (propertyId.equals("HAB_01")) propertyId = "12";
        fetchAppointmentsCount(userEmail); 
        fetchPendingPaymentsCount(); 
        fetchComplaintsCount(propertyId);
    }

    private void fetchAppointmentsCount(String email) {
        String url = Config.BASE_URL + "obtener_citas.php?email=" + email;
        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                int pending = 0;
                for (int i = 0; i < array.length(); i++) {
                    if (array.getJSONObject(i).optString("estado").toLowerCase().contains("pendiente")) pending++;
                }
                if (pending > 0) addNotificationItem("📅 Tienes " + pending + " nueva(s) cita(s) pendiente(s)", R.id.nav_appointments);
            } catch (Exception e) {}
        }, null);
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void fetchPendingPaymentsCount() {
        String url = Config.BASE_URL + "obtener_pagos_pendientes.php?id_arrendador=" + userId;
        StringRequest req = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                if (array.length() > 0) {
                    addNotificationItem("💰 Hay " + array.length() + " pago(s) pendiente(s) por validar", R.id.nav_payments);
                }
            } catch (Exception e) { }
        }, null);
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void fetchComplaintsCount(String propertyId) {
        String url = Config.BASE_URL + "obtener_quejas.php?id_propiedad=" + propertyId;
        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                if (array.length() > 0) addNotificationItem("⚠️ Hay " + array.length() + " nueva(s) queja(s) en el buzón", R.id.nav_community);
            } catch (Exception e) {}
        }, null);
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void addNotificationItem(String text, int destinationId) {
        if (landlordBinding == null) return;
        landlordBinding.tvEmptyNotifications.setVisibility(View.GONE);
        landlordBinding.layoutRecentNotifications.setVisibility(View.VISIBLE);
        MaterialCardView card = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 16);
        card.setLayoutParams(lp); card.setRadius(24); card.setCardElevation(2);
        card.setCardBackgroundColor(Color.parseColor("#F9FAFB")); card.setStrokeWidth(2); card.setStrokeColor(Color.parseColor("#E5E7EB"));
        TextView tv = new TextView(requireContext()); tv.setText(text); tv.setPadding(32, 24, 32, 24); tv.setTextColor(Color.BLACK); tv.setTextSize(14); tv.setTypeface(null, Typeface.BOLD);
        card.addView(tv); card.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(destinationId));
        landlordBinding.layoutRecentNotifications.addView(card);
    }

    private void showCreateNoticeDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        dialogNoticeBinding = DialogCreateNoticeBinding.inflate(getLayoutInflater());
        builder.setView(dialogNoticeBinding.getRoot());
        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        encodedImage = "";
        String[] types = {"Aviso General", "Mantenimiento", "Seguridad", "Servicios"};
        dialogNoticeBinding.spinnerType.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, types));
        String[] priorities = {"Baja", "Media", "Alta"};
        dialogNoticeBinding.spinnerPriority.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, priorities));
        dialogNoticeBinding.etNoticeDate.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            DatePickerDialog dpd = new DatePickerDialog(requireContext(), (view, year, month, day) -> {
                dialogNoticeBinding.etNoticeDate.setText(day + "/" + (month + 1) + "/" + year);
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            dpd.getDatePicker().setMinDate(System.currentTimeMillis() - 1000); dpd.show();
        });
        dialogNoticeBinding.btnAttachImage.setOnClickListener(v -> galleryLauncher.launch("image/*"));
        dialogNoticeBinding.btnPublish.setOnClickListener(v -> {
            String title = dialogNoticeBinding.etNoticeTitle.getText().toString().trim();
            String content = dialogNoticeBinding.etNoticeBody.getText().toString().trim();
            String date = dialogNoticeBinding.etNoticeDate.getText().toString().trim();
            String urgency = dialogNoticeBinding.spinnerPriority.getText().toString().toLowerCase();
            String imgDesc = dialogNoticeBinding.etNoticeImageDesc.getText().toString().trim();
            if (title.isEmpty()) { dialogNoticeBinding.etNoticeTitle.setError("Requerido"); return; }
            publishNotice(title, content, date, urgency, imgDesc, dialog);
        });
        dialogNoticeBinding.btnCancelNotice.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void publishNotice(String title, String content, String date, String urgency, String imgDesc, AlertDialog dialog) {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String rawPropId = prefs.getString("selected_property_id", "11"); 
        String propertyId = rawPropId.equals("CASA_01") ? "11" : (rawPropId.equals("HAB_01") ? "12" : rawPropId);
        String url = Config.BASE_URL + "crear_aviso.php";
        StringRequest stringRequest = new StringRequest(Request.Method.POST, url,
                response -> {
                    if (response.toLowerCase().contains("success")) {
                        Toast.makeText(getContext(), "¡Aviso publicado!", Toast.LENGTH_SHORT).show();
                        if ("landlord".equals(userRole)) fetchRecentNotifications(); else fetchHouseNotices();
                        dialog.dismiss();
                    } else { Toast.makeText(getContext(), "Error: " + response, Toast.LENGTH_LONG).show(); }
                }, error -> Toast.makeText(getContext(), "Error de red", Toast.LENGTH_SHORT).show()) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("titulo", title); params.put("contenido", content); params.put("id_propiedad", propertyId);
                params.put("urgencia", urgency.isEmpty() ? "media" : urgency); params.put("fecha_evento", date);
                params.put("imagen", encodedImage); params.put("imagen_desc", imgDesc); return params;
            }
        };
        Volley.newRequestQueue(requireContext()).add(stringRequest);
    }

    private String encodeImage(Uri uri) {
        try {
            InputStream inputStream = requireContext().getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(inputStream);
            if (b == null) return "";
            int maxWidth = 1024, maxHeight = 1024;
            if (b.getWidth() > maxWidth || b.getHeight() > maxHeight) {
                float ratio = Math.min((float) maxWidth / b.getWidth(), (float) maxHeight / b.getHeight());
                b = Bitmap.createScaledBitmap(b, Math.round(ratio * b.getWidth()), Math.round(ratio * b.getHeight()), true);
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 70, baos);
            return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) { return ""; }
    }

    private String cleanJsonResponse(String response) {
        if (response == null) return "[]";
        String clean = response.trim();
        if (clean.startsWith("[")) return clean;
        int firstBracket = clean.indexOf("[");
        int lastBracket = clean.lastIndexOf("]");
        if (firstBracket >= 0 && lastBracket >= 0 && lastBracket > firstBracket) {
            return clean.substring(firstBracket, lastBracket + 1);
        }
        return "[]";
    }

    @Override public void onDestroyView() { super.onDestroyView(); studentBinding = null; landlordBinding = null; }
}
