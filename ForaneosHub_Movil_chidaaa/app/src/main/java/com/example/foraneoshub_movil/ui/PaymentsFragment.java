package com.example.foraneoshub_movil.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.foraneoshub_movil.R;
import com.example.foraneoshub_movil.config.Config;
import com.example.foraneoshub_movil.databinding.FragmentPaymentsBinding;
import com.example.foraneoshub_movil.databinding.FragmentPaymentsLandlordBinding;
import com.example.foraneoshub_movil.databinding.DialogUploadPaymentBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;

public class PaymentsFragment extends Fragment {

    private FragmentPaymentsBinding studentBinding;
    private FragmentPaymentsLandlordBinding landlordBinding;
    private DialogUploadPaymentBinding dialogBinding;
    private String userRole, userEmail, userId;
    private ActivityResultLauncher<String> galleryLauncher;
    private ActivityResultLauncher<Void> cameraLauncher;
    private Uri selectedUri;
    private Bitmap capturedBitmap;

    private static final String TAG = "PaymentsFragment";
    private static final String PREFS_NAME = "ForaneosPrefs";
    private static final String KEY_BANK = "manual_bank";
    private static final String KEY_ACCOUNT = "manual_account";
    private static final String KEY_CLABE = "manual_clabe";

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        galleryLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null) { selectedUri = uri; capturedBitmap = null; showUploadDialog(); }
        });
        cameraLauncher = registerForActivityResult(new ActivityResultContracts.TakePicturePreview(), bitmap -> {
            if (bitmap != null) { capturedBitmap = bitmap; selectedUri = null; showUploadDialog(); }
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
            landlordBinding = FragmentPaymentsLandlordBinding.inflate(inflater, container, false);
            return landlordBinding.getRoot();
        } else {
            studentBinding = FragmentPaymentsBinding.inflate(inflater, container, false);
            return studentBinding.getRoot();
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        refreshAllData();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshAllData();
    }

    private void refreshAllData() {
        if ("landlord".equals(userRole)) {
            setupLandlordUI();
        } else {
            setupStudentUI();
        }
    }

    private void setupStudentUI() {
        fetchPaymentStatusFromServer();
        fetchPaymentHistory(userId, "student", studentBinding.layoutPaymentsHistory);
        loadManualTransferData();

        studentBinding.cardTransferInfo.setOnClickListener(v -> showEditTransferDialog());
        studentBinding.btnUploadFile.setOnClickListener(v -> galleryLauncher.launch("image/*"));
        studentBinding.btnTakePhoto.setOnClickListener(v -> cameraLauncher.launch(null));
    }

    private void fetchPaymentStatusFromServer() {
        if (userId == null || userId.equals("0")) return;
        String url = Config.BASE_URL + "get_historial_pagos.php?id_usuario=" + userId + "&rol=student&t=" + System.currentTimeMillis();
        StringRequest req = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                if (array.length() > 0) {
                    JSONObject latest = array.getJSONObject(0);
                    String serverSt = latest.optString("status", latest.optString("estado", "pendiente")).toLowerCase();
                    if (!serverSt.contains("pend")) {
                        requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove("simulated_status_" + userEmail).apply();
                    }
                    updatePaymentUI(latest.optString("status", latest.optString("estado", "pendiente")), latest.optString("monto", "0"), latest.optString("mensaje", ""));
                    return;
                }
                fetchFromIndividualEndpoint();
            } catch (Exception e) { fetchFromIndividualEndpoint(); }
        }, error -> fetchFromIndividualEndpoint());
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void fetchFromIndividualEndpoint() {
        if (userEmail == null || userEmail.isEmpty()) return;
        String url = Config.BASE_URL + "obtener_pago_estudiante.php?email=" + userEmail.trim();
        StringRequest req = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONObject obj = new JSONObject(cleanJsonResponse(response));
                String status = obj.optString("status", obj.optString("estado", "pendiente"));
                if (!status.toLowerCase().contains("pend")) { requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove("simulated_status_" + userEmail).apply(); }
                updatePaymentUI(status, obj.optString("monto", "0"), obj.optString("mensaje", ""));
            } catch (Exception e) { updatePaymentUI("sin_cargos", "0", ""); }
        }, error -> updatePaymentUI("sin_cargos", "0", ""));
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void updatePaymentUI(String status, String amount, String reply) {
        if (studentBinding == null) return;
        if (amount == null || amount.equals("null") || amount.isEmpty()) amount = "0";
        if (reply == null || reply.equals("null")) reply = "";
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String simulated = prefs.getString("simulated_status_" + userEmail, null);
        if (simulated != null) status = simulated;
        studentBinding.tvRentAmount.setText("$" + amount);
        String s = status.toLowerCase().trim();
        boolean isApproved = s.contains("acept") || s.contains("approv") || s.contains("paga");
        boolean isReview = s.contains("revi") || s.contains("espera") || s.contains("revision");
        boolean isRejected = s.contains("rech") || s.contains("reject");

        if (isApproved) {
            studentBinding.tvPaymentStatusChip.setText("ACEPTADO ✅");
            studentBinding.tvPaymentStatusChip.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#10B981")));
            studentBinding.tvCurrentMonth.setText("Tu pago ha sido aprobado. ¡Gracias!");
            studentBinding.btnUploadFile.setVisibility(View.GONE);
            studentBinding.btnTakePhoto.setVisibility(View.GONE);
        } else if (isReview) {
            studentBinding.tvPaymentStatusChip.setText("EN REVISIÓN ⏳");
            studentBinding.tvPaymentStatusChip.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#3B82F6")));
            studentBinding.tvCurrentMonth.setText("Validando tu comprobante...");
            studentBinding.btnUploadFile.setVisibility(View.GONE);
            studentBinding.btnTakePhoto.setVisibility(View.GONE);
        } else if (isRejected) {
            studentBinding.tvPaymentStatusChip.setText("RECHAZADO ❌");
            studentBinding.tvPaymentStatusChip.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#EF4444")));
            studentBinding.tvCurrentMonth.setText("Motivo: " + (reply.isEmpty() ? "Comprobante inválido" : reply));
            studentBinding.btnUploadFile.setVisibility(View.VISIBLE);
            studentBinding.btnTakePhoto.setVisibility(View.VISIBLE);
        } else {
            studentBinding.tvPaymentStatusChip.setText("PENDIENTE ⚠️");
            studentBinding.tvPaymentStatusChip.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#EF4444")));
            studentBinding.tvCurrentMonth.setText("Sube tu comprobante de renta");
            studentBinding.btnUploadFile.setVisibility(View.VISIBLE);
            studentBinding.btnTakePhoto.setVisibility(View.VISIBLE);
        }
    }

    private void setupLandlordUI() {
        fetchTotalCollected();
        fetchPendingPayments();
        fetchTenantsForLandlord();
    }

    private void fetchPendingPayments() {
        String url = Config.BASE_URL + "obtener_pagos_pendientes.php?id_arrendador=" + userId + "&t=" + System.currentTimeMillis();
        StringRequest req = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                landlordBinding.layoutPendingPayments.removeAllViews();
                landlordBinding.tvPendingCount.setText(String.valueOf(array.length()));
                for (int i = 0; i < array.length(); i++) { addPendingCard(array.getJSONObject(i)); }
                landlordBinding.tvEmptyPayments.setVisibility(array.length() == 0 ? View.VISIBLE : View.GONE);
            } catch (Exception e) {}
        }, null);
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void addPendingCard(JSONObject obj) throws JSONException {
        final String idPago = obj.optString("id_pago", obj.optString("id", "0"));
        final String email = obj.optString("email_estudiante", obj.optString("email", ""));
        String name = obj.optString("nombre", "Estudiante");
        String imgData = getNormalizedImageData(obj);
        String monto = obj.optString("monto", "0");
        
        MaterialCardView card = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 32);
        card.setLayoutParams(lp); card.setRadius(32); card.setStrokeWidth(4); card.setStrokeColor(Color.parseColor("#3B82F6"));
        card.setCardBackgroundColor(Color.WHITE);
        
        LinearLayout lay = new LinearLayout(requireContext()); lay.setOrientation(LinearLayout.VERTICAL); lay.setPadding(40, 40, 40, 40);
        TextView t = new TextView(requireContext()); t.setText(name + " - $" + monto); t.setTypeface(null, Typeface.BOLD); t.setTextColor(Color.BLACK); t.setTextSize(18); lay.addView(t);
        
        if (!imgData.isEmpty() && !"null".equals(imgData)) {
            ImageView iv = new ImageView(requireContext()); 
            iv.setLayoutParams(new LinearLayout.LayoutParams(-1, dpToPx(300))); 
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER); 
            iv.setPadding(0, 24, 0, 24);
            
            loadGlideImage(iv, imgData);
                
            iv.setOnClickListener(v -> showFullReceiptDialog(imgData, ""));
            lay.addView(iv);
        }
        
        LinearLayout row = new LinearLayout(requireContext()); row.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton btnA = new MaterialButton(requireContext()); btnA.setText("Aprobar"); btnA.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#10B981")));
        LinearLayout.LayoutParams lpA = new LinearLayout.LayoutParams(0, -2, 1); lpA.setMarginEnd(10); btnA.setLayoutParams(lpA);
        btnA.setOnClickListener(v -> handleAction(idPago, email, "aceptado", "Pago aprobado"));
        MaterialButton btnR = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnR.setText("Rechazar"); btnR.setTextColor(Color.parseColor("#EF4444")); btnR.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#EF4444")));
        btnR.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        btnR.setOnClickListener(v -> showRejectionReasonDialog(idPago, email));
        row.addView(btnA); row.addView(btnR); lay.addView(row);
        card.addView(lay); landlordBinding.layoutPendingPayments.addView(card);
    }

    private String getNormalizedImageData(JSONObject obj) {
        String[] keys = {"comprobante_url", "comprobante", "foto", "foto_url", "imagen"};
        for (String key : keys) {
            String val = obj.optString(key, "");
            if (!val.isEmpty() && !"null".equalsIgnoreCase(val)) return val;
        }
        return "";
    }

    private void loadGlideImage(ImageView iv, String imgData) {
        if (imgData == null || imgData.trim().isEmpty() || imgData.equalsIgnoreCase("null")) {
            iv.setVisibility(View.GONE);
            return;
        }
        iv.setVisibility(View.VISIBLE);

        Object source;
        String clean = imgData.trim();

        if (clean.startsWith("http") || clean.startsWith("data:")) {
            // Si tiene una IP vieja, reemplazarla por la actual
            if (clean.contains("http://") && !clean.contains(Config.IP_ADDRESS)) {
                clean = clean.replaceAll("http://[0-9.]+", "http://" + Config.IP_ADDRESS);
            }
            source = clean;
        } else if (clean.length() > 100) { // Si es largo y no es URL, tratar como Base64
            try {
                String base64 = clean.replaceAll("\\s", "");
                if (base64.contains(",")) base64 = base64.split(",")[1];
                byte[] decoded = Base64.decode(base64, Base64.DEFAULT);
                source = decoded;
            } catch (Exception e) {
                source = getFullUrl(clean);
            }
        } else {
            source = getFullUrl(clean);
        }

        Log.d(TAG, "Loading image from: " + (source instanceof String ? source : "Base64 data"));

        Glide.with(this)
                .load(source)
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .placeholder(android.R.drawable.ic_menu_gallery)
                .error(android.R.drawable.ic_menu_report_image)
                .into(iv);
    }

    private void showRejectionReasonDialog(String idPago, String email) {
        AlertDialog.Builder b = new AlertDialog.Builder(requireContext()); b.setTitle("Motivo de rechazo");
        final EditText input = new EditText(requireContext()); input.setHint("Ej: Imagen borrosa..."); b.setView(input);
        b.setPositiveButton("Rechazar", (d, w) -> handleAction(idPago, email, "rechazado", input.getText().toString()));
        b.setNegativeButton("Cancelar", null); b.show();
    }

    private String getFullUrl(String url) {
        if (url == null || url.isEmpty() || url.equalsIgnoreCase("null")) return "";
        if (url.startsWith("http") || url.startsWith("data:")) return url;
        
        String clean = url.trim();
        if (clean.startsWith("/")) clean = clean.substring(1);
        
        // Quitar nombre de proyecto si ya lo trae
        if (clean.startsWith("ForaneosHubFi/")) {
            clean = clean.substring("ForaneosHubFi/".length());
        }

        // Si la cadena ya tiene 'api/' o 'uploads/', no forzar el prefijo completo
        if (!clean.contains("api/") && !clean.contains("uploads/")) {
            clean = "api/uploads/" + clean;
        } else if (clean.startsWith("uploads/")) {
            clean = "api/" + clean;
        }
        
        String finalUrl = Config.DOMAIN_URL + "/ForaneosHubFi/" + clean;
        Log.d(TAG, "Final constructed URL: " + finalUrl);
        return finalUrl;
    }

    private void handleAction(String idPago, String email, String status, String reply) {
        String url = Config.BASE_URL + "actualizar_estado_pago.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, response -> {
            if (response.trim().equalsIgnoreCase("success")) {
                Toast.makeText(getContext(), "Pago " + status, Toast.LENGTH_SHORT).show();
                requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString("simulated_status_" + email, status).apply();
                refreshAllData();
            }
        }, null) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>(); p.put("id_pago", idPago); p.put("email", email); p.put("estado", status); p.put("mensaje_arrendador", reply); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void showFullReceiptDialog(String imgPath, String landlordMsg) {
        AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
        ScrollView sv = new ScrollView(requireContext());
        LinearLayout lay = new LinearLayout(requireContext());
        lay.setOrientation(LinearLayout.VERTICAL); lay.setPadding(40, 40, 40, 40);
        lay.setGravity(Gravity.CENTER); lay.setBackgroundColor(Color.WHITE);

        if (landlordMsg != null && !landlordMsg.isEmpty() && !landlordMsg.equalsIgnoreCase("null")) {
            TextView t = new TextView(requireContext());
            t.setText("Nota del Arrendador:\n" + landlordMsg);
            t.setTextColor(Color.RED); t.setPadding(0, 0, 0, 30);
            t.setTextSize(16); t.setTypeface(null, Typeface.BOLD);
            t.setGravity(Gravity.CENTER); lay.addView(t);
        }

        ImageView iv = new ImageView(requireContext());
        iv.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        iv.setAdjustViewBounds(true); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);

        loadGlideImage(iv, imgPath);

        lay.addView(iv); sv.addView(lay); b.setView(sv);
        b.setPositiveButton("Cerrar", null); b.show();
    }

    private void fetchPaymentHistory(String targetId, String role, LinearLayout container) {
        String url = Config.BASE_URL + "get_historial_pagos.php?id_usuario=" + targetId + "&rol=" + role + "&t=" + System.currentTimeMillis();
        StringRequest req = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                container.removeAllViews();
                for (int i = 0; i < array.length(); i++) { addHistoryCard(array.getJSONObject(i), container); }
            } catch (Exception e) {}
        }, null);
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void addHistoryCard(JSONObject pago, LinearLayout container) throws JSONException {
        View v = getLayoutInflater().inflate(R.layout.item_payment_history, container, false);
        TextView tvConcept = v.findViewById(R.id.tvPaymentConcept);
        TextView tvAmount = v.findViewById(R.id.tvPaymentAmount);
        TextView tvStatus = v.findViewById(R.id.tvPaymentStatus);
        TextView tvDate = v.findViewById(R.id.tvPaymentDate);
        ImageView btnDelete = v.findViewById(R.id.btnDeleteHistory);
        ImageView ivThumbnail = v.findViewById(R.id.ivPaymentThumbnail);

        tvConcept.setText(pago.optString("concepto", "Renta Mensual"));
        tvAmount.setText("$" + pago.optString("monto", "0.00"));
        
        String fecha = pago.optString("fecha_pago", pago.optString("fecha", "---"));
        if (fecha.equalsIgnoreCase("null")) fecha = "---";
        tvDate.setText("Fecha: " + fecha);
        
        String st = pago.optString("status", pago.optString("estado", "pendiente"));
        tvStatus.setText(st.toUpperCase());

        String s = st.toLowerCase();
        if(s.contains("acept") || s.contains("paga")) {
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#C8E6C9")));
            tvStatus.setTextColor(Color.parseColor("#2E7D32"));
        } else if(s.contains("revi")) {
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#BBDEFB")));
            tvStatus.setTextColor(Color.parseColor("#1976D2"));
        } else {
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FFCDD2")));
            tvStatus.setTextColor(Color.parseColor("#C62828"));
        }

        String img = getNormalizedImageData(pago);
        if (ivThumbnail != null && !img.isEmpty() && !img.equalsIgnoreCase("null")) {
            ivThumbnail.setVisibility(View.VISIBLE);
            loadGlideImage(ivThumbnail, img);
        }

        btnDelete.setOnClickListener(view -> container.removeView(v));
        
        v.setOnClickListener(view -> {
            String msg = pago.optString("mensaje", pago.optString("mensaje_arrendador", ""));
            // Mostrar mensaje solo si está rechazado
            String finalMsg = s.contains("rech") ? msg : "";
            showFullReceiptDialog(img, finalMsg);
        });

        container.addView(v);
    }

    private void uploadPaymentToServer(String msg, AlertDialog dialog) {
        requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString("simulated_status_" + userEmail, "en_revision").apply();
        updatePaymentUI("en_revision", studentBinding.tvRentAmount.getText().toString().replace("$", ""), "");
        String encoded = "";
        try {
            Bitmap b = (selectedUri != null) ? MediaStore.Images.Media.getBitmap(requireContext().getContentResolver(), selectedUri) : capturedBitmap;
            ByteArrayOutputStream baos = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 40, baos);
            encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) { return; }
        final String finalEncoded = encoded;
        String url = Config.BASE_URL + "subir_comprobante.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, response -> {
            Toast.makeText(getContext(), "¡Enviado!", Toast.LENGTH_SHORT).show();
            dialog.dismiss(); new Handler().postDelayed(this::refreshAllData, 2000);
        }, null) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>(); p.put("email_estudiante", userEmail); p.put("imagen", finalEncoded); p.put("mensaje", msg); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void showUploadDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        dialogBinding = DialogUploadPaymentBinding.inflate(getLayoutInflater());
        builder.setView(dialogBinding.getRoot());
        AlertDialog dialog = builder.create();
        if (selectedUri != null) Glide.with(this).load(selectedUri).into(dialogBinding.ivPaymentPreview);
        else if (capturedBitmap != null) dialogBinding.ivPaymentPreview.setImageBitmap(capturedBitmap);
        dialogBinding.btnSubmitPayment.setOnClickListener(v -> uploadPaymentToServer(dialogBinding.etPaymentMessage.getText().toString(), dialog));
        dialogBinding.btnCancelPayment.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void fetchTotalCollected() {
        String url = Config.BASE_URL + "obtener_total_recaudado.php?id_arrendador=" + userId + "&t=" + System.currentTimeMillis();
        StringRequest req = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONObject obj = new JSONObject(cleanJsonResponse(response));
                landlordBinding.tvTotalMonth.setText("$" + obj.optString("total", "0.0"));
            } catch (Exception e) {}
        }, null);
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void fetchTenantsForLandlord() {
        String url = Config.BASE_URL + "get_tenants.php?id_arrendador=" + userId + "&t=" + System.currentTimeMillis();
        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                landlordBinding.layoutTenantsHorizontal.removeAllViews();
                for (int i = 0; i < array.length(); i++) { addTenantCircle(array.getJSONObject(i)); }
            } catch (Exception e) {}
        }, null);
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void addTenantCircle(JSONObject tenant) throws JSONException {
        String name = tenant.getString("nombre");
        String idEst = tenant.optString("id_usuario_real", tenant.optString("id"));
        LinearLayout item = new LinearLayout(requireContext());
        item.setOrientation(LinearLayout.VERTICAL); item.setGravity(Gravity.CENTER); item.setPadding(24, 0, 24, 0);
        MaterialCardView circle = new MaterialCardView(requireContext());
        circle.setLayoutParams(new LinearLayout.LayoutParams(dpToPx(60), dpToPx(60)));
        circle.setRadius(dpToPx(30)); circle.setCardBackgroundColor(Color.parseColor("#E8F5E9"));
        TextView initials = new TextView(requireContext());
        initials.setText(name.substring(0, Math.min(2, name.length())).toUpperCase());
        initials.setTextColor(Color.parseColor("#2E7D32")); initials.setGravity(Gravity.CENTER);
        circle.addView(initials); item.addView(circle);
        item.setOnClickListener(v -> {
            AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
            b.setTitle("Historial: " + name);
            ScrollView sv = new ScrollView(requireContext());
            LinearLayout c = new LinearLayout(requireContext()); c.setOrientation(LinearLayout.VERTICAL);
            fetchPaymentHistory(idEst, "student", c);
            sv.addView(c); b.setView(sv); b.setPositiveButton("Cerrar", null); b.show();
        });
        landlordBinding.layoutTenantsHorizontal.addView(item);
    }

    private void loadManualTransferData() {
        SharedPreferences p = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        studentBinding.tvBankInfo.setText("Banco: " + p.getString(KEY_BANK, "-"));
        studentBinding.tvAccountInfo.setText("Cuenta: " + p.getString(KEY_ACCOUNT, "-"));
        studentBinding.tvClabeInfo.setText("CLABE: " + p.getString(KEY_CLABE, "-"));
    }

    private void showEditTransferDialog() {
        AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
        b.setTitle("Configurar Transferencia");
        LinearLayout l = new LinearLayout(requireContext()); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(40, 20, 40, 20);
        final EditText etB = new EditText(requireContext()); etB.setHint("Banco"); l.addView(etB);
        final EditText etA = new EditText(requireContext()); etA.setHint("Cuenta"); l.addView(etA);
        final EditText etC = new EditText(requireContext()); etC.setHint("CLABE"); l.addView(etC);
        SharedPreferences p = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        etB.setText(p.getString(KEY_BANK, "")); etA.setText(p.getString(KEY_ACCOUNT, "")); etC.setText(p.getString(KEY_CLABE, ""));
        b.setPositiveButton("Guardar", (d, w) -> {
            p.edit().putString(KEY_BANK, etB.getText().toString()).putString(KEY_ACCOUNT, etA.getText().toString()).putString(KEY_CLABE, etC.getText().toString()).apply();
            loadManualTransferData();
        });
        b.show();
    }

    private int dpToPx(int dp) { return (int) (dp * getResources().getDisplayMetrics().density); }

    private String cleanJsonResponse(String response) {
        if (response == null || response.trim().isEmpty()) return "[]";
        String clean = response.trim();
        int firstObj = clean.indexOf("{"); int firstArr = clean.indexOf("[");
        if (firstObj == -1 && firstArr == -1) return "[]";
        int start = (firstObj != -1 && (firstArr == -1 || firstObj < firstArr)) ? firstObj : firstArr;
        int end = (start == firstObj) ? clean.lastIndexOf("}") : clean.lastIndexOf("]");
        return (end > start) ? clean.substring(start, end + 1) : "[]";
    }

    @Override public void onDestroyView() { super.onDestroyView(); studentBinding = null; landlordBinding = null; }
}
