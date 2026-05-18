package com.example.foraneoshub_movil.ui;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.util.Log;
import android.util.TypedValue;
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

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.bumptech.glide.Glide;
import com.example.foraneoshub_movil.R;
import com.example.foraneoshub_movil.config.Config;
import com.example.foraneoshub_movil.databinding.FragmentCommunityBinding;
import com.example.foraneoshub_movil.databinding.FragmentCommunityLandlordBinding;
import com.example.foraneoshub_movil.databinding.DialogAnonymousComplaintBinding;
import com.example.foraneoshub_movil.databinding.DialogComplaintActionBinding;
import com.example.foraneoshub_movil.databinding.DialogCreateNoticeBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

public class CommunityFragment extends Fragment {

    private FragmentCommunityBinding studentBinding;
    private FragmentCommunityLandlordBinding landlordBinding;
    private DialogCreateNoticeBinding dialogNoticeBinding;
    private String userRole;
    private String userId;
    private ActivityResultLauncher<String> galleryLauncher;
    private String encodedImage = ""; 
    private String selectedComplaintStatus = "En Revisión";
    private static final String TAG = "CommunityFragment";
    private static final String PREFS_NAME = "ForaneosPrefs";
    private final Map<String, String> simulatedComplaintStatuses = new HashMap<>();

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        galleryLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null && dialogNoticeBinding != null) {
                dialogNoticeBinding.ivNoticePreview.setVisibility(View.VISIBLE);
                Glide.with(this).load(uri).into(dialogNoticeBinding.ivNoticePreview);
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
        userId = prefs.getString("user_id", "0");
        if ("landlord".equalsIgnoreCase(userRole)) {
            landlordBinding = FragmentCommunityLandlordBinding.inflate(inflater, container, false);
            return landlordBinding.getRoot();
        } else {
            studentBinding = FragmentCommunityBinding.inflate(inflater, container, false);
            return studentBinding.getRoot();
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if ("landlord".equalsIgnoreCase(userRole)) setupLandlordUI();
        else setupStudentUI();
    }

    private void setupStudentUI() {
        fetchNotices();
        if (studentBinding != null) {
            studentBinding.btnOpenComplaintDialog.setOnClickListener(v -> showAnonymousComplaintDialog());
        }
    }

    private void setupLandlordUI() {
        fetchNotices();
        fetchComplaints();
        if (landlordBinding != null) {
            landlordBinding.btnNewNotice.setOnClickListener(v -> showCreateNoticeDialog());
        }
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
                dialogNoticeBinding.etNoticeDate.setText(String.format("%d/%d/%d", day, month + 1, year));
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            dpd.getDatePicker().setMinDate(System.currentTimeMillis() - 1000);
            dpd.show();
        });

        dialogNoticeBinding.btnAttachImage.setOnClickListener(v -> galleryLauncher.launch("image/*"));
        dialogNoticeBinding.btnPublish.setOnClickListener(v -> {
            String titleStr = dialogNoticeBinding.etNoticeTitle.getText() != null ? dialogNoticeBinding.etNoticeTitle.getText().toString().trim() : "";
            String contentStr = dialogNoticeBinding.etNoticeBody.getText() != null ? dialogNoticeBinding.etNoticeBody.getText().toString().trim() : "";
            String priority = dialogNoticeBinding.spinnerPriority.getText().toString().toLowerCase();
            String date = dialogNoticeBinding.etNoticeDate.getText() != null ? dialogNoticeBinding.etNoticeDate.getText().toString().trim() : "";
            String imgDesc = dialogNoticeBinding.etNoticeImageDesc.getText() != null ? dialogNoticeBinding.etNoticeImageDesc.getText().toString().trim() : "";
            if (titleStr.isEmpty()) { dialogNoticeBinding.etNoticeTitle.setError("Requerido"); return; }
            publishNotice(titleStr, contentStr, priority, date, imgDesc, dialog);
        });
        dialogNoticeBinding.btnCancelNotice.setOnClickListener(v -> dialog.dismiss());
        dialogNoticeBinding.btnCloseNotice.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void publishNotice(String title, String content, String priority, String date, String imgDesc, AlertDialog dialog) {
        String propertyId = getActualPropertyId();
        String url = Config.BASE_URL + "crear_aviso.php";

        StringRequest stringRequest = new StringRequest(Request.Method.POST, url,
                response -> {
                    if (!isAdded()) return;
                    if (response.toLowerCase().contains("success")) {
                        Toast.makeText(getContext(), "¡Aviso publicado!", Toast.LENGTH_SHORT).show();
                        fetchNotices();
                        encodedImage = "";
                        dialog.dismiss();
                    } else { Toast.makeText(getContext(), "Error: " + response, Toast.LENGTH_LONG).show(); }
                },
                error -> {
                    if (!isAdded()) return;
                    Toast.makeText(getContext(), "Error de red al publicar", Toast.LENGTH_SHORT).show();
                }) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("titulo", title);
                params.put("contenido", content);
                params.put("id_propiedad", propertyId);
                params.put("urgencia", priority);
                params.put("fecha_evento", date);
                params.put("imagen", encodedImage);
                params.put("imagen_desc", imgDesc);
                return params;
            }
        };
        stringRequest.setRetryPolicy(new DefaultRetryPolicy(60000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(requireContext()).add(stringRequest);
    }

    private String getActualPropertyId() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String rawPropId = prefs.getString("selected_property_id", "11");
        if (rawPropId == null) return "11";
        return rawPropId.equals("CASA_01") ? "11" : (rawPropId.equals("HAB_01") ? "12" : rawPropId);
    }

    private void fetchNotices() {
        String propertyId = getActualPropertyId();
        String url = Config.BASE_URL + "obtener_avisos.php?id_propiedad=" + propertyId + "&t=" + System.currentTimeMillis();
        if (!"landlord".equalsIgnoreCase(userRole)) {
            url += "&id_usuario=" + userId;
        }

        StringRequest request = new StringRequest(Request.Method.GET, url,
                response -> {
                    if (!isAdded()) return;
                    try {
                        JSONArray array = new JSONArray(cleanJsonResponse(response));
                        if ("landlord".equalsIgnoreCase(userRole)) displayNoticesLandlord(array);
                        else displayNoticesStudent(array);
                    } catch (JSONException e) { Log.e(TAG, "Error notices JSON: " + e.getMessage()); }
                }, error -> Log.e(TAG, "Error fetching notices"));
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void fetchComplaints() {
        String propertyId = getActualPropertyId();
        String url = Config.BASE_URL + "obtener_quejas.php?id_propiedad=" + propertyId + "&t=" + System.currentTimeMillis();
        StringRequest request = new StringRequest(Request.Method.GET, url,
                response -> {
                    if (!isAdded() || landlordBinding == null) return;
                    try {
                        displayComplaints(new JSONArray(cleanJsonResponse(response)));
                    } catch (JSONException e) {
                        Log.e(TAG, "Error parsing complaints");
                    }
                }, error -> Log.e(TAG, "Error complaints"));
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void displayNoticesStudent(JSONArray notices) {
        if (studentBinding == null) return;
        studentBinding.layoutDynamicNotices.removeAllViews();
        int count = 0;
        for (int i = 0; i < notices.length(); i++) {
            try {
                JSONObject obj = notices.getJSONObject(i);
                String id = obj.optString("id");
                if (!isNoticeDeleted(id) && !isNoticeSeen(id)) {
                    addNoticeCard(obj, studentBinding.layoutDynamicNotices);
                    count++;
                }
            } catch (JSONException e) { Log.e(TAG, "Error adding student notice card", e); }
        }
        studentBinding.tvEmptyNotices.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
    }

    private void displayNoticesLandlord(JSONArray notices) {
        if (landlordBinding == null) return;
        landlordBinding.layoutNoticesList.removeAllViews();
        int visibleCount = 0;
        for (int i = 0; i < notices.length(); i++) {
            try {
                JSONObject obj = notices.getJSONObject(i);
                if (!isNoticeDeleted(obj.optString("id"))) {
                    addNoticeCard(obj, landlordBinding.layoutNoticesList);
                    visibleCount++;
                }
            } catch (JSONException e) {
                Log.e(TAG, "Error adding notice card", e);
            }
        }
        landlordBinding.tvNoticesCount.setText(String.valueOf(visibleCount));
        if (visibleCount == 0) {
            landlordBinding.tvEmptyNotices.setVisibility(View.VISIBLE);
            landlordBinding.layoutNoticesList.setVisibility(View.GONE);
        } else {
            landlordBinding.tvEmptyNotices.setVisibility(View.GONE);
            landlordBinding.layoutNoticesList.setVisibility(View.VISIBLE);
        }
    }

    private void displayComplaints(JSONArray array) {
        if (landlordBinding == null) return;
        landlordBinding.layoutComplaintsList.removeAllViews();
        landlordBinding.tvPendingComplaintsCount.setText(String.valueOf(array.length()));
        if (array.length() == 0) {
            landlordBinding.tvEmptyComplaints.setVisibility(View.VISIBLE);
            landlordBinding.layoutComplaintsList.setVisibility(View.GONE);
            return;
        }
        landlordBinding.tvEmptyComplaints.setVisibility(View.GONE);
        landlordBinding.layoutComplaintsList.setVisibility(View.VISIBLE);
        for (int i = 0; i < array.length(); i++) {
            try { addComplaintCard(array.getJSONObject(i)); } catch (JSONException e) { Log.e(TAG, "Error adding complaint card", e); }
        }
    }

    private void addNoticeCard(JSONObject notice, LinearLayout container) throws JSONException {
        MaterialCardView card = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, 0, 0, dpToPx(16));
        card.setLayoutParams(params);
        card.setRadius(dpToPx(20)); card.setCardElevation(dpToPx(2)); card.setStrokeWidth(dpToPx(2));
        
        String urgency = notice.optString("urgencia", "baja").toLowerCase();
        int bg, stroke;
        if (urgency.equals("alta")) { bg = Color.parseColor("#FEE2E2"); stroke = Color.parseColor("#EF4444"); }
        else if (urgency.equals("media")) { bg = Color.parseColor("#FFedd5"); stroke = Color.parseColor("#F59E0B"); }
        else { bg = Color.parseColor("#D1FAE5"); stroke = Color.parseColor("#10B981"); }
        card.setCardBackgroundColor(ColorStateList.valueOf(bg)); card.setStrokeColor(stroke);

        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dpToPx(20), dpToPx(16), dpToPx(20), dpToPx(16));

        TextView tvTitle = new TextView(requireContext());
        tvTitle.setText(notice.optString("titulo", "Sin título"));
        tvTitle.setTextSize(18); tvTitle.setTextColor(Color.BLACK); tvTitle.setTypeface(null, Typeface.BOLD);

        TextView tvContent = new TextView(requireContext());
        tvContent.setText(notice.optString("contenido", "Sin contenido"));
        tvContent.setTextSize(14); tvContent.setPadding(0, dpToPx(4), 0, dpToPx(8)); tvContent.setTextColor(Color.parseColor("#374151"));

        layout.addView(tvTitle); layout.addView(tvContent);

        String imgData = notice.optString("imagen", "");
        String noticeId = notice.optString("id");

        if ("landlord".equalsIgnoreCase(userRole)) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dpToPx(8), 0, 0);

            TextView tvVistas = new TextView(requireContext());
            tvVistas.setText(String.format("Vistas: %d", notice.optInt("vistas", 0)));
            tvVistas.setTextSize(12); tvVistas.setTextColor(Color.DKGRAY);
            row.addView(tvVistas);

            MaterialButton btnMsg = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonTonalStyle);
            btnMsg.setIcon(ContextCompat.getDrawable(requireContext(), android.R.drawable.stat_notify_chat));
            btnMsg.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#BAE6FD")));
            btnMsg.setIconTint(ColorStateList.valueOf(Color.parseColor("#0284C7")));
            btnMsg.setOnClickListener(v -> showRepliesDialog(noticeId));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dpToPx(48), dpToPx(48)); lp.setMarginStart(dpToPx(12));
            btnMsg.setLayoutParams(lp);
            row.addView(btnMsg);

            if (!imgData.isEmpty() && !imgData.equals("null")) {
                MaterialButton btnImg = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonTonalStyle);
                btnImg.setIcon(ContextCompat.getDrawable(requireContext(), android.R.drawable.ic_menu_gallery));
                btnImg.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#BAE6FD")));
                btnImg.setIconTint(ColorStateList.valueOf(Color.parseColor("#0284C7")));
                btnImg.setOnClickListener(v -> showImageDialog(imgData, notice.optString("imagen_desc", "")));
                LinearLayout.LayoutParams lpImg = new LinearLayout.LayoutParams(dpToPx(48), dpToPx(48)); lpImg.setMarginStart(dpToPx(8));
                btnImg.setLayoutParams(lpImg);
                row.addView(btnImg);
            }

            MaterialButton btnDelete = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonTonalStyle);
            btnDelete.setIcon(ContextCompat.getDrawable(requireContext(), android.R.drawable.ic_menu_delete));
            btnDelete.setIconTint(ColorStateList.valueOf(Color.parseColor("#EF4444")));
            btnDelete.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FEE2E2")));
            btnDelete.setOnClickListener(v -> {
                markNoticeAsDeleted(noticeId);
                card.setVisibility(View.GONE);
                Toast.makeText(getContext(), "Aviso eliminado de la interfaz", Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams lpDel = new LinearLayout.LayoutParams(dpToPx(48), dpToPx(48)); lpDel.setMarginStart(dpToPx(8));
            btnDelete.setLayoutParams(lpDel);
            row.addView(btnDelete);

            layout.addView(row);
        } else {
            LinearLayout rowS = new LinearLayout(requireContext());
            rowS.setOrientation(LinearLayout.HORIZONTAL); rowS.setPadding(0, dpToPx(12), 0, 0); rowS.setGravity(Gravity.CENTER_VERTICAL);

            MaterialButton b1 = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonTonalStyle);
            b1.setText("Visto"); b1.setTextSize(10); b1.setOnClickListener(v -> markAsSeen(noticeId, card));
            rowS.addView(b1);

            MaterialButton b2 = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b2.setText("Responder"); b2.setTextSize(10);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginStart(dpToPx(12)); b2.setLayoutParams(lp);
            b2.setOnClickListener(v -> showReplyDialog(noticeId));
            rowS.addView(b2);

            if (!imgData.isEmpty() && !imgData.equals("null")) {
                MaterialButton btnImg = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                btnImg.setIcon(ContextCompat.getDrawable(requireContext(), android.R.drawable.ic_menu_gallery));
                btnImg.setOnClickListener(v -> showImageDialog(imgData, notice.optString("imagen_desc", "")));
                LinearLayout.LayoutParams lpImg = new LinearLayout.LayoutParams(dpToPx(40), dpToPx(40)); lpImg.setMarginStart(dpToPx(12));
                btnImg.setLayoutParams(lpImg);
                rowS.addView(btnImg);
            }

            MaterialButton btnDelete = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnDelete.setIcon(ContextCompat.getDrawable(requireContext(), android.R.drawable.ic_menu_delete));
            btnDelete.setIconTint(ColorStateList.valueOf(Color.RED));
            btnDelete.setOnClickListener(v -> {
                markNoticeAsDeleted(noticeId);
                card.setVisibility(View.GONE);
            });
            LinearLayout.LayoutParams lpDel = new LinearLayout.LayoutParams(dpToPx(40), dpToPx(40)); lpDel.setMarginStart(dpToPx(12));
            btnDelete.setLayoutParams(lpDel);
            rowS.addView(btnDelete);

            layout.addView(rowS);
        }

        TextView footer = new TextView(requireContext());
        String d = notice.optString("fecha_evento", "");
        footer.setText(String.format("📅 %s", (d.isEmpty() || d.equals("null") ? notice.optString("fecha_creacion", "") : d)));
        footer.setTextSize(10); footer.setPadding(0, dpToPx(8), 0, 0); footer.setTextColor(Color.GRAY);
        layout.addView(footer);

        card.addView(layout);
        container.addView(card);
    }

    private boolean isNoticeDeleted(String id) {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String deleted = prefs.getString("deleted_notices_local_" + userId, "");
        return deleted != null && deleted.contains("[" + id + "]");
    }

    private void markNoticeAsDeleted(String id) {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String deleted = prefs.getString("deleted_notices_local_" + userId, "");
        prefs.edit().putString("deleted_notices_local_" + userId, (deleted != null ? deleted : "") + "[" + id + "]").apply();
    }

    private boolean isNoticeSeen(String id) {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String seen = prefs.getString("seen_notices_local_" + userId, "");
        return seen != null && seen.contains("[" + id + "]");
    }

    private void markAsSeenLocally(String id) {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String seen = prefs.getString("seen_notices_local_" + userId, "");
        prefs.edit().putString("seen_notices_local_" + userId, (seen != null ? seen : "") + "[" + id + "]").apply();
    }

    private void showRepliesDialog(String id) {
        String url = Config.BASE_URL + "obtener_interacciones_aviso.php?id_aviso=" + id;
        StringRequest req = new StringRequest(Request.Method.GET, url, response -> {
            try {
                JSONArray array = new JSONArray(cleanJsonResponse(response));
                MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(requireContext());
                b.setTitle("Respuestas de Estudiantes");
                if (array.length() == 0) { b.setMessage("Ninguna respuesta"); }
                else {
                    LinearLayout l = new LinearLayout(requireContext()); 
                    l.setOrientation(LinearLayout.VERTICAL); 
                    l.setPadding(dpToPx(24), dpToPx(16), dpToPx(24), dpToPx(16));
                    l.setBackgroundColor(Color.WHITE);
                    
                    for (int i = 0; i < array.length(); i++) {
                        JSONObject o = array.getJSONObject(i);
                        TextView t = new TextView(requireContext());
                        t.setText(String.format("%s (Hab: %s)\n%s", o.optString("nombre", "Estudiante"), o.optString("habitacion", "-"), o.optString("respuesta", "")));
                        t.setPadding(0, 10, 0, 24); 
                        t.setTextColor(Color.BLACK); 
                        t.setTextSize(15);
                        l.addView(t);
                    }
                    b.setView(l);
                }
                b.setPositiveButton("Cerrar", null); 
                AlertDialog d = b.create();
                if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.white);
                d.show();
            } catch (Exception e) { Toast.makeText(getContext(), "Error al cargar respuestas", Toast.LENGTH_SHORT).show(); }
        }, null);
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void markAsSeen(String id, View c) {
        markAsSeenLocally(id);
        String url = Config.BASE_URL + "interactuar_aviso.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, r -> {
            c.setVisibility(View.GONE); Toast.makeText(getContext(), "Visto", Toast.LENGTH_SHORT).show();
        }, null) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>(); p.put("id_aviso", id); p.put("id_usuario", userId); p.put("visto", "1"); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void showReplyDialog(String id) {
        AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
        b.setTitle("Responder Aviso");
        final EditText input = new EditText(requireContext()); input.setHint("Escribe aquí..."); b.setView(input);
        b.setPositiveButton("Enviar", (d, w) -> {
            String s = input.getText().toString().trim();
            if (!s.isEmpty()) sendReply(id, s);
        });
        b.setNegativeButton("Cancelar", null); b.show();
    }

    private void sendReply(String id, String text) {
        String url = Config.BASE_URL + "interactuar_aviso.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, r -> Toast.makeText(getContext(), "Respuesta enviada", Toast.LENGTH_SHORT).show(), null) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>(); p.put("id_aviso", id); p.put("id_usuario", userId); p.put("respuesta", text); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void showImageDialog(String base64, String desc) {
        try {
            byte[] bytes = Base64.decode(base64, Base64.NO_WRAP);
            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            
            MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(requireContext());
            
            LinearLayout l = new LinearLayout(requireContext());
            l.setOrientation(LinearLayout.VERTICAL);
            l.setPadding(dpToPx(24), dpToPx(24), dpToPx(24), dpToPx(24));
            l.setGravity(Gravity.CENTER);
            l.setBackgroundColor(Color.WHITE);

            ImageView iv = new ImageView(requireContext());
            iv.setImageBitmap(bmp);
            iv.setAdjustViewBounds(true);
            iv.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
            l.addView(iv);

            if (desc != null && !desc.isEmpty() && !desc.equals("null")) {
                TextView t = new TextView(requireContext());
                t.setText(desc);
                t.setPadding(0, dpToPx(16), 0, 0);
                t.setTextColor(Color.BLACK);
                t.setTextSize(16);
                t.setTypeface(null, Typeface.BOLD);
                t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                l.addView(t);
            }
            
            b.setView(l);
            b.setPositiveButton("Cerrar", null);
            
            AlertDialog dialog = b.create();
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawableResource(android.R.color.white);
            }
            dialog.show();
            
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#10B981"));
        } catch (Exception e) {
            Log.e(TAG, "Error showing image dialog", e);
        }
    }

    private String encodeImage(Uri uri) {
        try {
            InputStream is = requireContext().getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(is);
            if (is != null) is.close();
            if (b == null) return "";
            int maxWidth = 1024;
            int maxHeight = 1024;
            if (b.getWidth() > maxWidth || b.getHeight() > maxHeight) {
                float ratio = Math.min((float) maxWidth / b.getWidth(), (float) maxHeight / b.getHeight());
                b = Bitmap.createScaledBitmap(b, Math.round(ratio * b.getWidth()), Math.round(ratio * b.getHeight()), true);
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 70, baos);
            byte[] bytes = baos.toByteArray();
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Exception e) { 
            Log.e(TAG, "Error encoding image", e);
            return ""; 
        }
    }

    private void addComplaintCard(JSONObject obj) throws JSONException {
        final String complaintId = obj.optString("id");
        // PRIORIDAD: Simulación local
        String currentStatus = simulatedComplaintStatuses.containsKey(complaintId) ? 
                simulatedComplaintStatuses.get(complaintId) : obj.optString("estado", "Pendiente");

        MaterialCardView card = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, 0, 0, dpToPx(16));
        card.setLayoutParams(params);
        card.setRadius(dpToPx(16));
        card.setCardElevation(dpToPx(2));
        card.setStrokeWidth(dpToPx(1));
        card.setStrokeColor(Color.parseColor("#E5E7EB"));
        card.setCardBackgroundColor(Color.parseColor("#DDD6FE")); 

        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16));

        TextView loc = new TextView(requireContext());
        loc.setText(String.format("📍 Lugar: %s", obj.optString("lugar", "General")));
        loc.setTextSize(14);
        loc.setTypeface(null, Typeface.BOLD);
        loc.setTextColor(Color.BLACK);
        layout.addView(loc);

        TextView sit = new TextView(requireContext());
        sit.setText(obj.optString("situacion", ""));
        sit.setTextSize(15);
        sit.setPadding(0, dpToPx(8), 0, dpToPx(12));
        sit.setTextColor(Color.BLACK); 
        layout.addView(sit);

        LinearLayout footerRow = new LinearLayout(requireContext());
        footerRow.setOrientation(LinearLayout.HORIZONTAL);
        footerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvStatusLabel = new TextView(requireContext());
        tvStatusLabel.setId(R.id.tvReportStatus); // Usamos el mismo ID para identificarlo
        
        String cleanStatus = currentStatus.toLowerCase().trim().replace("ó", "o");
        String displayStatus;
        int bgColor, textColor;

        if (cleanStatus.contains("resuelta") || cleanStatus.contains("completada") || cleanStatus.contains("terminada")) {
            displayStatus = "RESUELTA ✅";
            bgColor = Color.parseColor("#DCFCE7");
            textColor = Color.parseColor("#166534");
        } else {
            displayStatus = "EN REVISIÓN ⏳";
            bgColor = Color.parseColor("#FEF3C7");
            textColor = Color.parseColor("#92400E");
        }

        tvStatusLabel.setText(displayStatus);
        tvStatusLabel.setTextSize(10);
        tvStatusLabel.setPadding(dpToPx(12), dpToPx(4), dpToPx(12), dpToPx(4));
        tvStatusLabel.setTypeface(null, Typeface.BOLD);
        tvStatusLabel.setGravity(Gravity.CENTER);

        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setCornerRadius(dpToPx(20));
        shape.setColor(bgColor);
        tvStatusLabel.setBackground(shape);
        tvStatusLabel.setTextColor(textColor);
        footerRow.addView(tvStatusLabel);

        View spacer = new View(requireContext());
        footerRow.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        MaterialButton btnDelete = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonTonalStyle);
        btnDelete.setIcon(ContextCompat.getDrawable(requireContext(), android.R.drawable.ic_menu_delete));
        btnDelete.setIconTint(ColorStateList.valueOf(Color.parseColor("#EF4444")));
        btnDelete.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FEE2E2")));
        btnDelete.setPadding(0, 0, 0, 0);
        btnDelete.setInsetBottom(0); btnDelete.setInsetTop(0);
        btnDelete.setLayoutParams(new LinearLayout.LayoutParams(dpToPx(36), dpToPx(36)));
        btnDelete.setOnClickListener(v -> deleteComplaint(complaintId));
        footerRow.addView(btnDelete);

        layout.addView(footerRow);
        card.addView(layout);
        card.setOnClickListener(v -> showComplaintActionDialog(obj, card));
        if (landlordBinding != null) landlordBinding.layoutComplaintsList.addView(card);
    }

    private void deleteComplaint(String id) {
        String url = Config.BASE_URL + "eliminar_queja.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, r -> {
            Toast.makeText(getContext(), "Queja eliminada", Toast.LENGTH_SHORT).show();
            fetchComplaints();
        }, e -> Toast.makeText(getContext(), "Error al eliminar", Toast.LENGTH_SHORT).show()) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>(); p.put("id", id); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void updateComplaintStatus(String id, String status) {
        String url = Config.BASE_URL + "actualizar_estado_queja.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, r -> {
            Toast.makeText(getContext(), "Estado actualizado en el servidor", Toast.LENGTH_SHORT).show();
            new android.os.Handler().postDelayed(this::fetchComplaints, 1000);
        }, e -> {
            Toast.makeText(getContext(), "Error al actualizar estado", Toast.LENGTH_SHORT).show();
            simulatedComplaintStatuses.remove(id);
            fetchComplaints();
        }) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>(); p.put("id", id); p.put("estado", status); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void showComplaintActionDialog(JSONObject obj, View itemView) {
        AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
        DialogComplaintActionBinding ab = DialogComplaintActionBinding.inflate(getLayoutInflater());
        b.setView(ab.getRoot());
        AlertDialog d = b.create();
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        try {
            final String id = obj.optString("id");
            final String text = obj.optString("situacion", ""); ab.tvOriginalComplaintText.setText(text);
            selectedComplaintStatus = simulatedComplaintStatuses.containsKey(id) ? 
                    simulatedComplaintStatuses.get(id) : obj.optString("estado", "En Revisión"); 
            updateStatusButtonStyles(ab);
            
            ab.btnStatusInReview.setOnClickListener(v -> { 
                selectedComplaintStatus = "En Revisión"; 
                updateStatusButtonStyles(ab); 
                applyComplaintSimulation(id, "En Revisión", itemView);
            });
            ab.btnStatusResolved.setOnClickListener(v -> { 
                selectedComplaintStatus = "Resuelta"; 
                updateStatusButtonStyles(ab); 
                applyComplaintSimulation(id, "Resuelta", itemView);
            });
            
            ab.btnPublishComplaintNotice.setOnClickListener(v -> {
                String act = ab.etLandlordAction.getText() != null ? ab.etLandlordAction.getText().toString().trim() : "";
                if (act.isEmpty()) { ab.etLandlordAction.setError("Requerido"); return; }
                publishNoticeFromComplaint(text, act, selectedComplaintStatus, d);
                updateComplaintStatus(id, selectedComplaintStatus);
            });
        } catch (Exception e) { Log.e(TAG, "Error in complaint action dialog", e); }
        ab.btnCloseComplaintAction.setOnClickListener(v -> d.dismiss());
        d.show();
    }

    private void applyComplaintSimulation(String id, String st, View itemView) {
        simulatedComplaintStatuses.put(id, st);
        if (itemView != null) {
            TextView label = itemView.findViewById(R.id.tvReportStatus);
            if (label != null) {
                String clean = st.toLowerCase().trim();
                if (clean.contains("resuelta") || clean.contains("completada")) {
                    label.setText("RESUELTA ✅");
                    label.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#DCFCE7")));
                    label.setTextColor(Color.parseColor("#166534"));
                } else {
                    label.setText("EN REVISIÓN ⏳");
                    label.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FEF3C7")));
                    label.setTextColor(Color.parseColor("#92400E"));
                }
            }
        }
    }

    private void updateStatusButtonStyles(DialogComplaintActionBinding b) {
        if (selectedComplaintStatus.equals("En Revisión")) {
            b.btnStatusInReview.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FEF3C7")));
            b.btnStatusInReview.setTextColor(Color.parseColor("#92400E"));
            b.btnStatusResolved.setBackgroundTintList(ColorStateList.valueOf(Color.WHITE));
            b.btnStatusResolved.setTextColor(Color.GRAY);
        } else {
            b.btnStatusResolved.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#D1FAE5")));
            b.btnStatusResolved.setTextColor(Color.parseColor("#166534"));
            b.btnStatusInReview.setBackgroundTintList(ColorStateList.valueOf(Color.WHITE));
            b.btnStatusInReview.setTextColor(Color.GRAY);
        }
    }

    private void publishNoticeFromComplaint(String orig, String act, String st, AlertDialog d) {
        String pid = getActualPropertyId();
        String url = Config.BASE_URL + "crear_aviso.php";
        String cont = "QUEJA: " + orig + "\n\nSOLUCIÓN: " + act;
        StringRequest req = new StringRequest(Request.Method.POST, url, r -> { d.dismiss(); fetchNotices(); }, null) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>(); p.put("titulo", "Seguimiento Queja"); p.put("contenido", cont);
                p.put("urgencia", st.equals("Resuelta") ? "baja" : "media"); p.put("id_propiedad", pid); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void showAnonymousComplaintDialog() {
        MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(requireContext());
        DialogAnonymousComplaintBinding cb = DialogAnonymousComplaintBinding.inflate(getLayoutInflater());
        b.setView(cb.getRoot()); AlertDialog d = b.create();
        
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        cb.btnSendComplaint.setOnClickListener(v -> {
            String s = cb.etSituation.getText() != null ? cb.etSituation.getText().toString().trim() : "";
            String l = cb.etLocation.getText() != null ? cb.etLocation.getText().toString().trim() : "";
            if (s.isEmpty()) { cb.etSituation.setError("Describe el problema"); return; }
            if (l.isEmpty()) { cb.etLocation.setError("Indica el lugar"); return; }
            sendComplaintToServer(s, l, d);
        });
        cb.btnCancel.setOnClickListener(v -> d.dismiss()); d.show();
    }

    private void sendComplaintToServer(String sit, String loc, AlertDialog d) {
        String pid = getActualPropertyId();
        String url = Config.BASE_URL + "enviar_queja.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, r -> { 
            Toast.makeText(getContext(), "Queja enviada anónimamente", Toast.LENGTH_SHORT).show();
            d.dismiss(); 
        }, null) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>(); p.put("situacion", sit); p.put("lugar", loc); p.put("id_propiedad", pid); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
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

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    @Override public void onDestroyView() { super.onDestroyView(); studentBinding = null; landlordBinding = null; }
}