package com.example.foraneoshub_movil.ui;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.example.foraneoshub_movil.R;
import com.example.foraneoshub_movil.config.Config;
import com.example.foraneoshub_movil.databinding.FragmentTenantsLandlordBinding;
import com.example.foraneoshub_movil.databinding.DialogAddTenantBinding;
import com.example.foraneoshub_movil.databinding.DialogTenantDetailsBinding;
import com.google.android.material.textfield.TextInputEditText;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TenantsFragment extends Fragment {

    private FragmentTenantsLandlordBinding binding;
    private SharedPreferences prefs;
    private String scheduledDate = "";

    private static class Tenant {
        String id, name, room, rent, email, phone, period, emergency, propertyId, paymentDay;
        Tenant(String id, String n, String rm, String rt, String e, String p, String pr, String em, String pid, String pd) {
            this.id = id; this.name = n; this.room = rm; this.rent = rt; this.email = e; this.phone = p; this.period = pr; this.emergency = em; this.propertyId = pid; this.paymentDay = pd;
        }
    }

    private List<Tenant> tenantList = new ArrayList<>();
    private Tenant selectedTenant;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentTenantsLandlordBinding.inflate(inflater, container, false);
        prefs = requireActivity().getSharedPreferences("ForaneosPrefs", Context.MODE_PRIVATE);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.btnAddTenant.setOnClickListener(v -> showAddTenantDialog(null));
        fetchTenantsFromMySQL();
    }

    private String getPropertyId() {
        return prefs.getString("selected_property_id", "11");
    }

    private void fetchTenantsFromMySQL() {
        String finalPropId = getPropertyId();
        String landlordId = prefs.getString("user_id", "0");
        String url = Config.BASE_URL + "get_tenants.php?property_id=" + finalPropId + "&id_arrendador=" + landlordId;

        StringRequest request = new StringRequest(Request.Method.GET, url,
                response -> {
                    try {
                        String cleaned = cleanJsonResponse(response);
                        tenantList.clear();
                        JSONArray array = new JSONArray(cleaned);
                        for (int i = 0; i < array.length(); i++) {
                            JSONObject obj = array.getJSONObject(i);
                            tenantList.add(new Tenant(
                                    obj.getString("id"), obj.getString("nombre"), obj.getString("habitacion"),
                                    obj.getString("renta"), obj.getString("email"), obj.optString("telefono", ""),
                                    obj.optString("periodo", ""), obj.optString("emergencia", ""), finalPropId,
                                    obj.optString("dia_pago", "mismo_dia")
                            ));
                        }
                        refreshTenantList();
                    } catch (JSONException e) {
                        refreshTenantList();
                    }
                },
                error -> refreshTenantList());
        Volley.newRequestQueue(requireContext()).add(request);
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

    private void refreshTenantList() {
        if (binding == null) return;
        binding.layoutTenantsList.removeAllViews();
        for (Tenant t : tenantList) {
            addTenantToUI(t);
        }
        binding.tvTotalTenants.setText(String.valueOf(tenantList.size()));
        binding.tvActiveTenants.setText(String.valueOf(tenantList.size()));
    }

    private void addTenantToUI(Tenant t) {
        View v = getLayoutInflater().inflate(R.layout.item_tenant_card, binding.layoutTenantsList, false);
        ((TextView)v.findViewById(R.id.tvTenantNameItem)).setText(t.name);
        ((TextView)v.findViewById(R.id.tvTenantRoomItem)).setText("Habitación: " + t.room);
        ((TextView)v.findViewById(R.id.tvTenantRentItem)).setText("Renta: $" + t.rent);
        ((TextView)v.findViewById(R.id.tvTenantInitialsItem)).setText(t.name.substring(0, Math.min(2, t.name.length())).toUpperCase());

        v.findViewById(R.id.btnTenantPaymentActions).setOnClickListener(view -> showPaymentActionsDialog(t));
        v.setOnClickListener(view -> { selectedTenant = t; showTenantDetailsDialog(); });
        binding.layoutTenantsList.addView(v);
    }

    private void showAddTenantDialog(@Nullable Tenant tToEdit) {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        DialogAddTenantBinding dBinding = DialogAddTenantBinding.inflate(getLayoutInflater());
        builder.setView(dBinding.getRoot());
        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        scheduledDate = "";
        dBinding.btnSearchUser.setOnClickListener(v -> showSearchUserDialog(dBinding));

        dBinding.btnChargeNow.setOnClickListener(v -> {
            scheduledDate = "hoy";
            dBinding.tvScheduledDate.setText("Cobro: Inmediato");
            dBinding.tvScheduledDate.setTextColor(getResources().getColor(R.color.black));
        });

        dBinding.btnScheduleCharge.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            new DatePickerDialog(requireContext(), (view, year, month, dayOfMonth) -> {
                scheduledDate = year + "-" + (month + 1) + "-" + dayOfMonth;
                dBinding.tvScheduledDate.setText("Cobro programado: " + scheduledDate);
                dBinding.tvScheduledDate.setTextColor(getResources().getColor(R.color.black));
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });

        if (tToEdit != null) {
            dBinding.tvDialogTitle.setText("Editar Inquilino");
            dBinding.etTenantName.setText(tToEdit.name);
            dBinding.etTenantRoom.setText(tToEdit.room);
            dBinding.etTenantRent.setText(tToEdit.rent);
            dBinding.etTenantEmail.setText(tToEdit.email);
            dBinding.btnSearchUser.setVisibility(View.GONE);
        }

        dBinding.btnSaveTenant.setOnClickListener(v -> {
            String name = dBinding.etTenantName.getText().toString().trim();
            String room = dBinding.etTenantRoom.getText().toString().trim();
            String rent = dBinding.etTenantRent.getText().toString().trim();
            String email = dBinding.etTenantEmail.getText().toString().trim();

            if (name.isEmpty() || email.isEmpty()) {
                Toast.makeText(getContext(), "Nombre y Correo son obligatorios", Toast.LENGTH_SHORT).show();
                return;
            }

            if (tToEdit == null) {
                Tenant newTenant = new Tenant("TEMP", name, room, rent, email, "", "", "", getPropertyId(), "mismo_dia");
                saveTenantAndCharge(newTenant, scheduledDate);
            } else {
                tToEdit.name = name; tToEdit.room = room; tToEdit.rent = rent; tToEdit.email = email;
                updateTenantInMySQL(tToEdit);
            }
            dialog.dismiss();
        });

        dBinding.btnClose.setOnClickListener(v -> dialog.dismiss());
        dBinding.btnCancel.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void showSearchUserDialog(DialogAddTenantBinding mainBinding) {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        View view = getLayoutInflater().inflate(android.R.layout.list_content, null);
        ListView listView = view.findViewById(android.R.id.list);
        TextInputEditText searchInput = new TextInputEditText(requireContext());
        searchInput.setHint("Escribe correo o nombre (min 3 letras)");
        
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);
        layout.addView(searchInput);
        layout.addView(view);
        builder.setView(layout);
        
        AlertDialog dialog = builder.create();
        List<String> displayList = new ArrayList<>();
        List<JSONObject> rawUsers = new ArrayList<>();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, displayList);
        listView.setAdapter(adapter);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.length() >= 3) {
                    searchUsersOnServer(s.toString(), adapter, displayList, rawUsers);
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        listView.setOnItemClickListener((parent, v, position, id) -> {
            try {
                JSONObject user = rawUsers.get(position);
                mainBinding.etTenantName.setText(user.getString("nombre"));
                mainBinding.etTenantEmail.setText(user.getString("email"));
                dialog.dismiss();
            } catch (JSONException e) { e.printStackTrace(); }
        });

        dialog.show();
    }

    private void searchUsersOnServer(String query, ArrayAdapter<String> adapter, List<String> display, List<JSONObject> raw) {
        String url = Config.BASE_URL + "buscar_usuarios.php?q=" + query;
        StringRequest request = new StringRequest(Request.Method.GET, url, response -> {
            try {
                display.clear(); raw.clear();
                JSONArray array = new JSONArray(response);
                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj = array.getJSONObject(i);
                    display.add(obj.getString("nombre") + " (" + obj.getString("email") + ")");
                    raw.add(obj);
                }
                adapter.notifyDataSetChanged();
            } catch (Exception e) { e.printStackTrace(); }
        }, e -> {});
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void saveTenantAndCharge(Tenant t, String schedDate) {
        String url = Config.BASE_URL + "save_tenant_with_charge.php";
        StringRequest request = new StringRequest(Request.Method.POST, url, r -> {
            Toast.makeText(getContext(), "Inquilino vinculado y cobro generado", Toast.LENGTH_SHORT).show();
            // SIMULACIÓN: Limpiar estado previo para que vea el nuevo cobro
            prefs.edit().remove("simulated_status_" + t.email).apply();
            fetchTenantsFromMySQL();
        }, e -> Toast.makeText(getContext(), "Error al guardar", Toast.LENGTH_SHORT).show()) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("nombre", t.name); p.put("habitacion", t.room); p.put("renta", t.rent); p.put("email", t.email);
                p.put("property_id", t.propertyId); p.put("fecha_programada", schedDate);
                p.put("id_arrendador", prefs.getString("user_id", "0"));
                return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void updateTenantInMySQL(Tenant t) {
        String url = Config.BASE_URL + "update_tenant.php";
        StringRequest request = new StringRequest(Request.Method.POST, url, r -> fetchTenantsFromMySQL(), e -> Log.e("Volley", "Error")) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("id", t.id); p.put("nombre", t.name); p.put("habitacion", t.room); p.put("renta", t.rent);
                p.put("email", t.email); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void showPaymentActionsDialog(Tenant t) {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_tenant_payment_actions, null);
        builder.setView(dialogView);
        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        ((TextView)dialogView.findViewById(R.id.tvPaymentDialogTitle)).setText("Pagos - " + t.name);

        dialogView.findViewById(R.id.btnGeneratePayment).setOnClickListener(v -> {
            generatePaymentInServer(t);
            dialog.dismiss();
        });

        dialogView.findViewById(R.id.btnRemindPayment).setOnClickListener(v -> {
            remindPaymentNotification(t);
            dialog.dismiss();
        });

        dialogView.findViewById(R.id.btnValidatePayment).setOnClickListener(v -> {
            NavHostFragment.findNavController(this).navigate(R.id.nav_payments);
            dialog.dismiss();
        });

        dialogView.findViewById(R.id.btnCancelPaymentActions).setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void generatePaymentInServer(Tenant t) {
        String url = Config.BASE_URL + "crear_pago.php";
        StringRequest request = new StringRequest(Request.Method.POST, url,
                response -> {
                    String resp = response.trim();
                    if (resp.contains("success")) {
                        Toast.makeText(getContext(), "¡Pago generado!", Toast.LENGTH_SHORT).show();
                        
                        // SIMULACIÓN: Al generar nuevo pago, reseteamos el estado para el estudiante
                        prefs.edit().remove("simulated_status_" + t.email).apply();

                        sendNotificationToServer(t.email, "Nueva Renta 💰", "Se ha generado tu cobro de renta por $" + t.rent);
                    } else {
                        Toast.makeText(getContext(), "Servidor: " + resp, Toast.LENGTH_LONG).show();
                    }
                },
                error -> Toast.makeText(getContext(), "Error de red", Toast.LENGTH_SHORT).show()) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("email_estudiante", t.email); 
                p.put("monto", t.rent); 
                p.put("status", "pendiente");
                p.put("id_arrendador", prefs.getString("user_id", "0"));
                return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void remindPaymentNotification(Tenant t) {
        Toast.makeText(getContext(), "Recordatorio enviado", Toast.LENGTH_SHORT).show();
        sendNotificationToServer(t.email, "Recordatorio de Pago ⚠️", "No olvides realizar el pago de tu renta.");
    }

    private void sendNotificationToServer(String email, String title, String msg) {
        String url = Config.BASE_URL + "crear_notificacion.php";
        StringRequest request = new StringRequest(Request.Method.POST, url, r -> {}, e -> {}) {
            @Override protected Map<String, String> getParams() {
                Map<String, String> p = new HashMap<>();
                p.put("email", email); p.put("titulo", title); p.put("mensaje", msg); return p;
            }
        };
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private void showTenantDetailsDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        DialogTenantDetailsBinding detBinding = DialogTenantDetailsBinding.inflate(getLayoutInflater());
        builder.setView(detBinding.getRoot());
        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        detBinding.tvDetailsName.setText(selectedTenant.name);
        detBinding.tvDetailsRoom.setText(selectedTenant.room);
        detBinding.tvDetailsEmail.setText(selectedTenant.email);
        detBinding.tvDetailsPhone.setText(selectedTenant.phone);
        detBinding.tvDetailsPeriod.setText(selectedTenant.period + " meses");
        detBinding.tvDetailsEmergency.setText(selectedTenant.emergency.isEmpty() ? "No registrado" : selectedTenant.emergency);
        detBinding.tvDetailsInitials.setText(selectedTenant.name.substring(0, Math.min(2, selectedTenant.name.length())).toUpperCase());

        detBinding.btnDetailsContract.setOnClickListener(v -> generateAndShowPDF());
        detBinding.btnSendContractEmail.setOnClickListener(v -> sendContractByEmail());
        detBinding.btnDetailsEdit.setOnClickListener(v -> { dialog.dismiss(); showAddTenantDialog(selectedTenant); });
        detBinding.btnDetailsDelete.setOnClickListener(v -> { deleteTenantFromMySQL(selectedTenant.id); dialog.dismiss(); });
        detBinding.btnDetailsClose.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void generateAndShowPDF() {
        PdfDocument document = new PdfDocument();
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(300, 600, 1).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas(); Paint paint = new Paint(); paint.setTextSize(12f);
        canvas.drawText("CONTRATO DE ARRENDAMIENTO", 50, 50, paint);
        canvas.drawText("Arrendatario: " + selectedTenant.name, 50, 80, paint);
        canvas.drawText("Habitacion: " + selectedTenant.room, 50, 100, paint);
        canvas.drawText("Renta Mensual: $" + selectedTenant.rent, 50, 120, paint);
        canvas.drawText("Periodo: " + selectedTenant.period + " meses", 50, 140, paint);
        canvas.drawText("Firma: ____________________", 50, 200, paint);
        document.finishPage(page);
        File filePath = new File(requireContext().getExternalFilesDir(null), "Contrato_" + selectedTenant.name.replace(" ", "_") + ".pdf");
        try {
            document.writeTo(new FileOutputStream(filePath));
            Uri uri = FileProvider.getUriForFile(requireContext(), requireContext().getPackageName() + ".provider", filePath);
            Intent intent = new Intent(Intent.ACTION_VIEW); intent.setDataAndType(uri, "application/pdf");
            intent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); startActivity(intent);
        } catch (IOException e) { e.printStackTrace(); }
        document.close();
    }

    private void sendContractByEmail() {
        File filePath = new File(requireContext().getExternalFilesDir(null), "Contrato_" + selectedTenant.name.replace(" ", "_") + ".pdf");
        if (!filePath.exists()) { Toast.makeText(getContext(), "Primero genera el PDF (Ver PDF)", Toast.LENGTH_SHORT).show(); return; }
        Uri uri = FileProvider.getUriForFile(requireContext(), requireContext().getPackageName() + ".provider", filePath);
        Intent intent = new Intent(Intent.ACTION_SEND); intent.setType("application/pdf");
        intent.putExtra(Intent.EXTRA_EMAIL, new String[]{selectedTenant.email});
        intent.putExtra(Intent.EXTRA_SUBJECT, "Tu Contrato de Arrendamiento - ForáneosHub");
        intent.putExtra(Intent.EXTRA_TEXT, "Hola " + selectedTenant.name + ",\n\nAdjuntamos tu contrato para la habitación " + selectedTenant.room + ".\n\nSaludos.");
        intent.putExtra(Intent.EXTRA_STREAM, uri); intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, "Enviar correo..."));
    }

    private void deleteTenantFromMySQL(String id) {
        String url = Config.BASE_URL + "delete_tenant.php?id=" + id;
        StringRequest request = new StringRequest(Request.Method.GET, url, response -> fetchTenantsFromMySQL(), error -> Toast.makeText(getContext(), "Error al borrar", Toast.LENGTH_SHORT).show());
        Volley.newRequestQueue(requireContext()).add(request);
    }

    @Override public void onDestroyView() { super.onDestroyView(); binding = null; }
}
