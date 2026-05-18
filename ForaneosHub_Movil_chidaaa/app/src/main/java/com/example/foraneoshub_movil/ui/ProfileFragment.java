package com.example.foraneoshub_movil.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.bumptech.glide.Glide;
import com.example.foraneoshub_movil.R;
import com.example.foraneoshub_movil.SelectionActivity;
import com.example.foraneoshub_movil.config.Config;
import com.example.foraneoshub_movil.databinding.FragmentProfileBinding;
import org.json.JSONArray;
import org.json.JSONException;
import java.util.Locale;

public class ProfileFragment extends Fragment {

    private FragmentProfileBinding binding;
    private String userRole;
    private SharedPreferences prefs;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        prefs = requireActivity().getSharedPreferences("ForaneosPrefs", Context.MODE_PRIVATE);
        userRole = prefs.getString("user_role", "student");

        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        loadUserData();
        setupPropertySelector();

        binding.btnLogout.setOnClickListener(v -> logout());
    }

    private void loadUserData() {
        if (binding == null) return;
        
        String name = prefs.getString("user_name", "Usuario");
        String email = prefs.getString("user_email", "---");
        String phone = prefs.getString("user_phone", "---");
        String photoUrl = prefs.getString("user_photo", null);

        binding.tvProfileName.setText(name);
        binding.tvInfoEmail.setText(email);
        binding.tvInfoPhone.setText(phone);

        if (name != null && !name.isEmpty()) {
            binding.tvProfileInitials.setText(name.substring(0, 1).toUpperCase());
        }

        if (photoUrl != null && !photoUrl.isEmpty()) {
            binding.tvProfileInitials.setVisibility(View.GONE);
            binding.ivProfilePicture.setVisibility(View.VISIBLE);
            Glide.with(this)
                    .load(photoUrl)
                    .circleCrop()
                    .placeholder(R.drawable.bg_circle_icon)
                    .into(binding.ivProfilePicture);
        } else {
            binding.tvProfileInitials.setVisibility(View.VISIBLE);
            binding.ivProfilePicture.setVisibility(View.GONE);
        }

        if ("student".equals(userRole)) {
            setupStudentView();
        } else {
            setupLandlordView();
        }
    }

    private void setupPropertySelector() {
        if (!"landlord".equals(userRole) || binding == null) return;

        final String[] propertyTitles = {"CASA-COMPLETA", "HABITACION-PRIVADA"};
        final String[] propertyDescs = {"Parque la foresta", "Constitución SN, Centro"};
        final String[] propertyIds = {"11", "12"}; 
        
        final String[] fullDisplay = {
            "CASA-COMPLETA - Parque la foresta",
            "HABITACION-PRIVADA - Centro"
        };

        String selectedProp = prefs.getString("selected_property_name", "Seleccionar Pensión...");
        binding.tvActivePropertyName.setText(selectedProp);
        updatePropertyStats();

        binding.btnSelectProperty.setOnClickListener(v -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
            builder.setTitle("Mis Publicaciones (Web)");
            builder.setItems(fullDisplay, (dialog, which) -> {
                String chosenTitle = propertyTitles[which];
                String display = chosenTitle + " (" + propertyDescs[which] + ")";
                String idToSave = propertyIds[which];
                
                SharedPreferences.Editor editor = prefs.edit();
                editor.putString("selected_property_name", display);
                editor.putString("selected_property_id", idToSave);
                editor.apply();

                binding.tvActivePropertyName.setText(display);
                updatePropertyStats();
                Toast.makeText(getContext(), "Cambiado a: " + chosenTitle, Toast.LENGTH_SHORT).show();
            });
            builder.show();
        });
    }

    private void updatePropertyStats() {
        if (binding == null) return;
        
        String finalPropId = prefs.getString("selected_property_id", "");
        String landlordId = prefs.getString("user_id", "0");

        if (finalPropId.isEmpty()) {
            binding.tvPropertyTenantsCount.setText("Selecciona una propiedad");
            binding.tvPropertyIncome.setText("$0.00 MXN");
            return;
        }

        // CORRECCIÓN: Enviamos id_arrendador para que el PHP universal responda
        String url = Config.BASE_URL + "get_tenants.php?property_id=" + finalPropId + "&id_arrendador=" + landlordId;
        
        StringRequest request = new StringRequest(Request.Method.GET, url,
                response -> {
                    if (binding == null) return;
                    try {
                        JSONArray array = new JSONArray(cleanJsonResponse(response));
                        int count = array.length();
                        double totalIncome = 0;
                        for (int i = 0; i < count; i++) {
                            totalIncome += array.getJSONObject(i).optDouble("renta", 0.0);
                        }
                        
                        binding.tvPropertyTenantsCount.setText(count + (count == 1 ? " Inquilino" : " Inquilinos"));
                        binding.tvPropertyIncome.setText(String.format(Locale.getDefault(), "$%,.2f MXN", totalIncome));
                        
                    } catch (JSONException e) {
                        binding.tvPropertyTenantsCount.setText("0 Inquilinos");
                        binding.tvPropertyIncome.setText("$0.00 MXN");
                    }
                },
                error -> {
                    if (binding != null) {
                        binding.tvPropertyTenantsCount.setText("Error red");
                    }
                });
        Volley.newRequestQueue(requireContext()).add(request);
    }

    private String cleanJsonResponse(String response) {
        if (response == null) return "[]";
        int start = response.indexOf("[");
        int end = response.lastIndexOf("]");
        if (start != -1 && end != -1) return response.substring(start, end + 1);
        return "[]";
    }

    private void setupStudentView() {
        if (binding == null) return;
        binding.tvProfileUserRole.setText("Estudiante");
        binding.layoutLandlordBusiness.setVisibility(View.GONE);
        binding.layoutStudentContract.setVisibility(View.VISIBLE);
        
        binding.ivExtraIcon.setImageResource(android.R.drawable.ic_menu_myplaces);
        binding.tvInfoRoomDetail.setText(prefs.getString("user_room", "Habitación 1")); 

        binding.tvContractRent.setText("$4,500");
        binding.tvContractDuration.setText("12 meses");
        binding.tvContractExpiry.setText("Dic 2026");
    }

    private void setupLandlordView() {
        if (binding == null) return;
        binding.tvProfileUserRole.setText("Arrendador");
        binding.layoutLandlordBusiness.setVisibility(View.VISIBLE);
        binding.layoutStudentContract.setVisibility(View.GONE);
        
        binding.ivExtraIcon.setImageResource(android.R.drawable.ic_menu_manage);
        binding.tvInfoRoomDetail.setText("Administrador General");
    }

    private void logout() {
        SharedPreferences.Editor editor = prefs.edit();
        editor.remove("is_logged_in");
        editor.remove("user_id");
        editor.remove("user_name");
        editor.remove("user_email");
        editor.remove("user_phone");
        editor.remove("user_role");
        editor.remove("user_photo");
        editor.apply();

        Toast.makeText(getContext(), "Sesión cerrada correctamente", Toast.LENGTH_SHORT).show();
        
        Intent intent = new Intent(requireActivity(), SelectionActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        requireActivity().finish();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
