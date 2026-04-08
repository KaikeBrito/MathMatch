package com.example.mathmatch.modules.tutor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CertificateUploadRequest(
    @NotNull(message = "O tipo do certificado é obrigatório")
    String type,

    @NotBlank(message = "O título do certificado é obrigatório")
    @Size(max = 200, message = "O título deve ter no máximo 200 caracteres")
    String title,

    @Size(max = 200, message = "A instituição deve ter no máximo 200 caracteres")
    String institution
) {}
