package com.example.mathmatch.shared.dto;

import java.util.List;

import org.springframework.data.domain.Page;

/**
 * Payload JSON estável para listagens paginadas. Evita expor {@link org.springframework.data.domain.PageImpl}
 * na API (serialização Jackson / OpenAPI).
 */
public record PageResponse<T>(
        List<T> content,
        long totalElements,
        int totalPages,
        int number,
        int size,
        boolean first,
        boolean last,
        boolean empty
) {
    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.getNumber(),
                page.getSize(),
                page.isFirst(),
                page.isLast(),
                page.isEmpty()
        );
    }
}
