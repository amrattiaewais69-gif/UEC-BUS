package edu.uec.utms.common.web;

import org.springframework.data.domain.Page;

import java.util.List;

/** Standard page payload (API.md §1). */
public record PageData<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageData<T> from(Page<T> page) {
        return new PageData<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
