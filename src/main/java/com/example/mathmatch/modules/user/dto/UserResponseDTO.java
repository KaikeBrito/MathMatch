package com.example.mathmatch.modules.user.dto;

import java.time.LocalDate;
import java.util.UUID;

import com.example.mathmatch.modules.auth.model.Role;

public record UserResponseDTO(
        UUID id,
        String name,
        String email,
        Role role,
        String cpf,
        String phone,
        LocalDate birthDate) {
}
