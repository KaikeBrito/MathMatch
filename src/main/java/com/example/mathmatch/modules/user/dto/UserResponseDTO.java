package com.example.mathmatch.modules.user.dto;

import java.time.LocalDate;
import java.util.UUID;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;

public record UserResponseDTO(
        UUID id,
        String name,
        String email,
        Role role,
        String cpf,
        String phone,
        LocalDate birthDate) {

    public static UserResponseDTO fromEntity(User user) {
        return new UserResponseDTO(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getCpf(),
                user.getPhone(),
                user.getBirthDate());
    }
}
