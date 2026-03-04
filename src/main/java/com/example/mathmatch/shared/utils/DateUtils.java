package com.example.mathmatch.shared.utils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class DateUtils {

    // Define o Locale para Brasil (caso usemos nomes de dias/meses no futuro)
    private static final Locale BRAZIL = new Locale("pt", "BR");
    
    // Formato padrão: 25/01/2026 às 14:30
    private static final DateTimeFormatter BRAZILIAN_DATETIME_FORMATTER = 
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", BRAZIL);

    private static final DateTimeFormatter BRAZILIAN_DATE_FORMATTER = 
            DateTimeFormatter.ofPattern("dd/MM/yyyy", BRAZIL);

    private DateUtils() {
        throw new UnsupportedOperationException("Esta é uma classe utilitária e não pode ser instanciada");
    }
    
    /**
     * Formata LocalDateTime para "dd/MM/yyyy às HH:mm"
     */
    public static String formatDateTime(LocalDateTime dateTime) {
        if (dateTime == null) return "";
        return dateTime.format(BRAZILIAN_DATETIME_FORMATTER);
    }

    /**
     * Formata LocalDateTime apenas para Data "dd/MM/yyyy"
     */
    public static String formatDate(LocalDateTime dateTime) {
        if (dateTime == null) return "";
        return dateTime.format(BRAZILIAN_DATE_FORMATTER);
    }
}