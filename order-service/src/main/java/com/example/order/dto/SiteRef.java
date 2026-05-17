package com.example.order.dto;

import jakarta.validation.constraints.NotBlank;

public record SiteRef(@NotBlank String id) {
}
