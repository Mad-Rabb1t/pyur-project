package com.example.order.dto;

import jakarta.validation.constraints.NotBlank;

public record CustomerRef(@NotBlank String id) {
}
