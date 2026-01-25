package com.example.mathmatch.modules.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record BankAccountDTO(
    @NotBlank(message = "A chave PIX é obrigatória")
    String pixKey,

    @NotBlank(message = "O tipo da chave é obrigatório")
    @Pattern(regexp = "^(CPF|EMAIL|PHONE|RANDOM)$", message = "Tipo inválido")
    String pixKeyType,

    @NotBlank(message = "Código do banco é obrigatório")
    String bankCode,

    @NotBlank(message = "Agência é obrigatória")
    String agency,

    @NotBlank(message = "Número da conta é obrigatório")
    String accountNumber,

    @NotBlank(message = "Dígito da conta é obrigatório")
    String accountDigit
) {}