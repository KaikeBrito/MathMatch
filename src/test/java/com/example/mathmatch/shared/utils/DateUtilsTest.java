package com.example.mathmatch.shared.utils;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class DateUtilsTest {

    @Test
    @DisplayName("Deve formatar data e hora corretamente para o padrão brasileiro")
    void shouldFormatDateTime() {
        LocalDateTime dateTime = LocalDateTime.of(2026, 1, 25, 14, 30);
        
        String formatted = DateUtils.formatDateTime(dateTime);
        
        assertEquals("25/01/2026 às 14:30", formatted);
    }

    @Test
    @DisplayName("Deve retornar string vazia ao tentar formatar data e hora nula")
    void shouldReturnEmptyStringWhenDateTimeIsNull() {
        assertEquals("", DateUtils.formatDateTime(null));
    }

    @Test
    @DisplayName("Deve formatar apenas a data corretamente para o padrão brasileiro")
    void shouldFormatDate() {
        LocalDateTime dateTime = LocalDateTime.of(2026, 1, 25, 14, 30);
        
        String formatted = DateUtils.formatDate(dateTime);
        
        assertEquals("25/01/2026", formatted);
    }

    @Test
    @DisplayName("Deve retornar string vazia ao tentar formatar apenas data nula")
    void shouldReturnEmptyStringWhenDateIsNull() {
        assertEquals("", DateUtils.formatDate(null));
    }

    @Test
    @DisplayName("Deve impedir a instanciação da classe utilitária e lançar exceção")
    void shouldThrowExceptionWhenInstantiating() throws NoSuchMethodException {
        Constructor<DateUtils> constructor = DateUtils.class.getDeclaredConstructor();
        constructor.setAccessible(true); 
        
        InvocationTargetException exception = assertThrows(InvocationTargetException.class, constructor::newInstance);
        
        assertInstanceOf(UnsupportedOperationException.class, exception.getCause());
        assertEquals("Esta é uma classe utilitária e não pode ser instanciada", exception.getCause().getMessage());
    }
}