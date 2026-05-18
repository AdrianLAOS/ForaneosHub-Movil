package com.example.foraneoshub_movil.config;

public class Config {
    // Restaurado a la IP de tu laptop para el servidor XAMPP local
    public static final String IP_ADDRESS = "10.110.52.61";
    
    // URL base para conectar con tu servidor XAMPP local
    public static final String BASE_URL = "http://" + IP_ADDRESS + "/ForaneosHubFi/api/";

    // Para compatibilidad con el código que usa DOMAIN_URL
    public static final String DOMAIN_URL = "http://" + IP_ADDRESS;
}
