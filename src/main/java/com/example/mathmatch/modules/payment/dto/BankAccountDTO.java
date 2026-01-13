package com.example.mathmatch.modules.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;


public record BankAccountDTO(
 @NotBlank(message = "A chave PIX é obrigatória")
 String pixKey,

 @NotBlank(message = "O tipo da chave é obrigatório (CPF, EMAIL, PHONE, RANDOM)")
 @Pattern(regexp = "^(CPF|EMAIL|PHONE|RANDOM)$", message = "Tipo inválido")
 String pixKeyType
) {}
