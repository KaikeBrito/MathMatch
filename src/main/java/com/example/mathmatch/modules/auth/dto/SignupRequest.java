package com.example.mathmatch.modules.auth.dto;

import java.time.LocalDate;
import com.example.mathmatch.modules.auth.model.Role;
import jakarta.validation.constraints.*;
import lombok.Builder;

@Builder
public record SignupRequest(
    @NotBlank(message = "O nome é obrigatório")
    String name,

    @NotBlank(message = "O email é obrigatório")
    @Email(message = "Formato de email inválido")
    String email,

    @NotBlank(message = "A senha é obrigatória")
    @Size(min = 6, message = "A senha deve ter no mínimo 6 caracteres")
    String password,

    @NotNull(message = "O tipo de usuário é obrigatório")
    Role role,
    
    @NotBlank(message = "CPF é obrigatório")
    @Pattern(regexp = "\\d{11}|\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}", message = "Formato de CPF inválido")
    String cpf,

    @NotBlank(message = "Telefone é obrigatório")
    String phone,

    @NotNull(message = "Data de nascimento é obrigatória")
    LocalDate birthDate
) {}