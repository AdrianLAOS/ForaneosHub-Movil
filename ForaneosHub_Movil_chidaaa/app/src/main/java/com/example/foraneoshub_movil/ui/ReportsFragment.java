package com.example.foraneoshub_movil.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.bumptech.glide.Glide;
import com.example.foraneoshub_movil.config.Config;
import com.example.foraneoshub_movil.R;
import com.example.foraneoshub_movil.databinding.DialogReportDetailsBinding;
import com.example.foraneoshub_movil.databinding.FragmentReportsBinding;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class ReportsFragment extends Fragment {

    private FragmentReportsBinding binding;
    private String userId, role;
    private String encodedImage = "";
    private ActivityResultLauncher<String> galleryLauncher;
    private static final String PREFS_NAME = "ForaneosPrefs";
    private final Map<String, String> simulatedStatuses = new HashMap<>();

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        galleryLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null && binding != null) {
                binding.cardReportPhotoPreview.setVisibility(View.VISIBLE);
                Glide.with(this).load(uri).into(binding.ivReportPhotoPreview);
                encodedImage = encodeImage(uri);
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentReportsBinding.inflate(inflater, container, false);
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        userId = prefs.getString("user_id", "0");
        role = prefs.getString("user_role", "landlord"); // Forzar landlord para pruebas si es necesario

        if ("landlord".equalsIgnoreCase(role)) {
            binding.cardReportForm.setVisibility(View.GONE);
        } else {
            setupStudentForm();
        }

        fetchReportsFromServer();
        return binding.getRoot();
    }

    private void setupStudentForm() {
        binding.btnAttachPhoto.setOnClickListener(v -> galleryLauncher.launch("image/*"));
        binding.btnSendTicket.setOnClickListener(v -> {
            String loc = binding.etReportLocation.getText() != null ? binding.etReportLocation.getText().toString().trim() : "";
            String desc = binding.etReportDescription.getText() != null ? binding.etReportDescription.getText().toString().trim() : "";
            if (loc.isEmpty() || desc.isEmpty()) {
                Toast.makeText(getContext(), "Por favor, describe la ubicación y la falla", Toast.LENGTH_SHORT).show();
                return;
            }
            sendReport(loc, desc);
        });
    }

    private void sendReport(String loc, String desc) {
        binding.btnSendTicket.setEnabled(false);
        binding.btnSendTicket.setText("Enviando...");

        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String rawPropId = prefs.getString("selected_property_id", "11");
        String propertyId = "CASA_01".equals(rawPropId) ? "11" : ("HAB_01".equals(rawPropId) ? "12" : rawPropId);

        String url = Config.BASE_URL + "enviar_reporte.php"; 
        
        StringRequest req = new StringRequest(Request.Method.POST, url, response -> {
            if (!isAdded() || binding == null) return;
            binding.btnSendTicket.setEnabled(true);
            binding.btnSendTicket.setText("Enviar Reporte");
            
            if (response.toLowerCase().contains("success") || response.trim().equals("1")) {
                Toast.makeText(getContext(), "¡Reporte enviado exitosamente!", Toast.LENGTH_SHORT).show();
                binding.etReportLocation.setText("");
                binding.etReportDescription.setText("");
                binding.cardReportPhotoPreview.setVisibility(View.GONE);
                encodedImage = "";
                fetchReportsFromServer();
            } else {
                Toast.makeText(getContext(), "Error del servidor: " + response, Toast.LENGTH_LONG).show();
            }
        }, error -> {
            if (!isAdded() || binding == null) return;
            binding.btnSendTicket.setEnabled(true);
            binding.btnSendTicket.setText("Enviar Reporte");
            Toast.makeText(getContext(), "Error de red", Toast.LENGTH_LONG).show();
        }) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("id_usuario", userId);
                p.put("id_propiedad", propertyId);
                p.put("ubicacion", loc);
                p.put("descripcion", desc);
                p.put("foto", encodedImage);
                return p;
            }
        };

        req.setRetryPolicy(new DefaultRetryPolicy(60000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void fetchReportsFromServer() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String rawPropId = prefs.getString("selected_property_id", "11");
        String propertyId = "CASA_01".equals(rawPropId) ? "11" : ("HAB_01".equals(rawPropId) ? "12" : rawPropId);

        String url = Config.BASE_URL + "obtener_reportes.php?id_usuario=" + userId + "&t=" + System.currentTimeMillis();
        
        if ("landlord".equalsIgnoreCase(role)) {
            url += "&rol=landlord&id_propiedad=" + propertyId + "&id_arrendador=" + userId;
        } else {
            url += "&rol=student&id_propiedad=" + propertyId;
        }

        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                if (!isAdded() || binding == null) return;
                String cleanJson = cleanJsonResponse(response);

                JSONArray array;
                if (cleanJson.startsWith("{")) {
                    JSONObject jsonObj = new JSONObject(cleanJson);
                    array = jsonObj.optJSONArray("data");
                    if (array == null) array = new JSONArray();
                } else {
                    array = new JSONArray(cleanJson);
                }

                binding.layoutStudentReportsList.removeAllViews();

                if (array.length() == 0) {
                    binding.tvEmptyReports.setVisibility(View.VISIBLE);
                } else {
                    binding.tvEmptyReports.setVisibility(View.GONE);
                    for (int i = 0; i < array.length(); i++) {
                        addReportCard(array.getJSONObject(i));
                    }
                }
            } catch (Exception e) {
                if (binding != null) binding.tvEmptyReports.setVisibility(View.VISIBLE);
            }
        }, error -> {
            if (isAdded() && binding != null) binding.tvEmptyReports.setVisibility(View.VISIBLE);
        });
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void addReportCard(JSONObject obj) {
        View v = getLayoutInflater().inflate(R.layout.item_report_landlord_dynamic, binding.layoutStudentReportsList, false);
        TextView title = v.findViewById(R.id.tvReportTitle);
        TextView subtitle = v.findViewById(R.id.tvReportSubtitle);
        TextView body = v.findViewById(R.id.tvReportBody);
        TextView date = v.findViewById(R.id.tvReportDate);
        TextView statusLabel = v.findViewById(R.id.tvReportStatus);

        String id = obj.optString("id", obj.optString("id_reporte", "0"));
        title.setText(obj.optString("ubicacion", "Reporte"));
        
        String reporter = obj.optString("nombre_estudiante", obj.optString("nombre_usuario", obj.optString("nombre", "")));
        String room = obj.optString("habitacion", obj.optString("id_habitacion", "-"));
        
        if (!reporter.isEmpty() && !"null".equalsIgnoreCase(reporter)) {
            String info = "Reportado por: " + reporter;
            if (!room.equals("-") && !"null".equalsIgnoreCase(room)) info += " (Hab: " + room + ")";
            subtitle.setText(info);
        } else {
            subtitle.setText(obj.optString("nombre_propiedad", "Mantenimiento"));
        }

        if (body != null) {
            body.setText(obj.optString("descripcion", ""));
        }

        String fecha = obj.optString("fecha_reporte", obj.optString("fecha_creacion", "Hoy"));
        date.setText(String.format("📅 %s", fecha));

        // Aplicar estado simulado si existe, de lo contrario el del objeto
        String status = simulatedStatuses.containsKey(id) ? simulatedStatuses.get(id) : obj.optString("estado", "pendiente");
        setStatusLabelStyle(statusLabel, status);

        v.setOnClickListener(click -> showDetails(obj, v));
        binding.layoutStudentReportsList.addView(v, 0); 
    }

    private void setStatusLabelStyle(TextView statusLabel, String status) {
        if (status.equalsIgnoreCase("resuelto") || status.equalsIgnoreCase("completado")) {
            statusLabel.setText("COMPLETADO ✅");
            statusLabel.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#DCFCE7")));
            statusLabel.setTextColor(Color.parseColor("#166534"));
        } else if (status.equalsIgnoreCase("en_proceso") || status.equalsIgnoreCase("en_revision")) {
            statusLabel.setText("EN REVISIÓN ⏳");
            statusLabel.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#E0F2FE")));
            statusLabel.setTextColor(Color.parseColor("#0369A1"));
        } else {
            statusLabel.setText("PENDIENTE");
            statusLabel.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FFF8E1")));
            statusLabel.setTextColor(Color.parseColor("#FFB300"));
        }
    }

    private void showDetails(JSONObject obj, View itemView) {
        AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
        DialogReportDetailsBinding d = DialogReportDetailsBinding.inflate(getLayoutInflater());
        b.setView(d.getRoot());

        String id = obj.optString("id", obj.optString("id_reporte", "0"));
        String status = simulatedStatuses.containsKey(id) ? simulatedStatuses.get(id) : obj.optString("estado", "pendiente");
        
        d.tvReportDetailsTitle.setText("Detalles - " + status.toUpperCase());

        d.tvReportDetailProblem.setText(obj.optString("ubicacion", "Sin título"));
        d.tvReportDetailDesc.setText(obj.optString("descripcion", ""));
        d.tvReportDetailDate.setText(obj.optString("fecha_reporte", obj.optString("fecha_creacion", "Hoy")));
        
        String reporterName = obj.optString("nombre_estudiante", obj.optString("nombre_usuario", obj.optString("nombre", "Usuario")));
        String room = obj.optString("habitacion", obj.optString("id_habitacion", "-"));
        
        d.tvReportDetailBy.setText(reporterName);
        d.tvReportDetailRoom.setText(String.format("Habitación: %s", room));

        String img = obj.optString("foto_url", obj.optString("foto", ""));
        if (!img.trim().isEmpty() && !"null".equalsIgnoreCase(img)) {
            d.btnViewReportPhoto.setVisibility(View.VISIBLE);
            d.btnViewReportPhoto.setOnClickListener(v -> showFullImage(img));
        } else {
            d.btnViewReportPhoto.setVisibility(View.GONE);
        }

        AlertDialog dial = b.create();
        if (dial.getWindow() != null) dial.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        if ("landlord".equalsIgnoreCase(role)) {
            d.btnStatusInProcess.setOnClickListener(v -> updateStatus(id, "en_revision", dial, obj, itemView));
            d.btnStatusComplete.setOnClickListener(v -> updateStatus(id, "resuelto", dial, obj, itemView));
        } else {
            d.btnStatusInProcess.setVisibility(View.GONE);
            d.btnStatusComplete.setVisibility(View.GONE);
        }

        d.btnReportDetailsClose.setOnClickListener(v -> dial.dismiss());
        dial.show();
    }

    private void updateStatus(String id, String st, AlertDialog d, JSONObject reportObj, View itemView) {
        // 1. Simulación inmediata en la memoria local
        simulatedStatuses.put(id, st);
        
        // 2. Actualizar la vista actual (si se pasó el itemView)
        if (itemView != null) {
            TextView statusLabel = itemView.findViewById(R.id.tvReportStatus);
            if (statusLabel != null) {
                setStatusLabelStyle(statusLabel, st);
            }
        }

        // 3. Cerrar el diálogo inmediatamente para que no estorbe
        if (d != null && d.isShowing()) d.dismiss();

        String url = Config.BASE_URL + "actualizar_reporte.php";
        StringRequest req = new StringRequest(Request.Method.POST, url, response -> {
            if (!isAdded()) return;
            Toast.makeText(getContext(), "Estado actualizado a: " + st.replace("_", " "), Toast.LENGTH_SHORT).show();
            
            String studentEmail = reportObj.optString("email_estudiante", reportObj.optString("email", ""));
            if (!studentEmail.isEmpty() && !studentEmail.equalsIgnoreCase("null")) {
                String statusTxt = st.equalsIgnoreCase("resuelto") ? "Resuelto ✅" : "En Revisión ⏳";
                sendNotificationToStudent(studentEmail, "Actualización de Reporte", 
                    String.format("Tu reporte de '%s' ha sido actualizado a: %s", reportObj.optString("ubicacion"), statusTxt));
            }

            // fetchReportsFromServer(); // Opcional: recargar pero ahora con simulación local persistente en este fragmento
        }, error -> {
            if (isAdded()) {
                Toast.makeText(getContext(), "Error al actualizar en el servidor", Toast.LENGTH_SHORT).show();
                simulatedStatuses.remove(id); // Revertir simulación si falló
                fetchReportsFromServer(); // Refrescar para mostrar el estado real
            }
        }) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("id", id);
                p.put("estado", st);
                return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(req);
    }

    private void sendNotificationToStudent(String email, String title, String msg) {
        String url = Config.BASE_URL + "crear_notificacion.php";
        StringRequest request = new StringRequest(Request.Method.POST, url, r -> {}, e -> {}) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("email", email);
                p.put("titulo", title);
                p.put("mensaje", msg);
                return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void showFullImage(String url) {
        if (url == null || url.isEmpty() || url.equals("null")) {
            Toast.makeText(getContext(), "Imagen no disponible", Toast.LENGTH_SHORT).show();
            return;
        }

        AlertDialog.Builder b = new AlertDialog.Builder(requireContext());
        ImageView iv = new ImageView(requireContext());
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(20, 20, 20, 20);

        Object imageSource = url;
        if (!url.startsWith("http") && !url.startsWith("data:")) {
            String cleanBase64 = url.trim().replaceAll("\\s", "");
            if (cleanBase64.length() > 50) {
                try {
                    byte[] decodedString = Base64.decode(cleanBase64, Base64.DEFAULT);
                    imageSource = BitmapFactory.decodeByteArray(decodedString, 0, decodedString.length);
                } catch (Exception e) {
                    imageSource = getDomainImageUrl(url);
                }
            } else {
                imageSource = getDomainImageUrl(url);
            }
        }

        Glide.with(this)
                .load(imageSource)
                .placeholder(android.R.drawable.ic_menu_gallery)
                .error(android.R.drawable.ic_menu_report_image)
                .into(iv);

        b.setView(iv);
        b.setPositiveButton("Cerrar", (dialog, which) -> dialog.dismiss());
        b.show();
    }

    private String getDomainImageUrl(String url) {
        return Config.DOMAIN_URL + "/ForaneosHubFi/" + (url.startsWith("/") ? url.substring(1) : url);
    }

    private String encodeImage(Uri uri) {
        try {
            InputStream is = requireContext().getContentResolver().openInputStream(uri);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(is, null, options);
            if (is != null) is.close();

            int maxWidth = 800; 
            int maxHeight = 800;
            int inSampleSize = 1;
            if (options.outHeight > maxHeight || options.outWidth > maxWidth) {
                final int halfHeight = options.outHeight / 2;
                final int halfWidth = options.outWidth / 2;
                while ((halfHeight / inSampleSize) >= maxHeight && (halfWidth / inSampleSize) >= maxWidth) {
                    inSampleSize *= 2;
                }
            }

            options.inSampleSize = inSampleSize;
            options.inJustDecodeBounds = false;
            is = requireContext().getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(is, null, options);
            if (is != null) is.close();

            if (b == null) return "";

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 60, baos);
            byte[] bytes = baos.toByteArray();
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    private String cleanJsonResponse(String response) {
        if (response == null || response.trim().isEmpty()) return "[]";
        String clean = response.trim();
        int firstObj = clean.indexOf("{");
        int firstArr = clean.indexOf("[");
        if (firstObj == -1 && firstArr == -1) return "[]";
        int start = (firstObj != -1 && (firstArr == -1 || firstObj < firstArr)) ? firstObj : firstArr;
        int end = (start == firstObj) ? clean.lastIndexOf("}") : clean.lastIndexOf("]");
        return (end > start) ? clean.substring(start, end + 1) : "[]";
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
