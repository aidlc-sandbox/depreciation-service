package com.northwindlending.depreciationservice.adapters.rest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The body of the rejection of a version: the reason is required (DEP-BR-033). */
public record RejectionRequest(@NotBlank @Size(max = 500) String reason) {}
