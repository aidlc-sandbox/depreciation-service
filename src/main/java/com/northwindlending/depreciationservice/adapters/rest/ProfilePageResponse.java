package com.northwindlending.depreciationservice.adapters.rest;

import java.util.List;

/** A page of profiles as the Contract's {@code ProfilePage} has it. */
public record ProfilePageResponse(List<ProfileResponse> items, int page, int size, long totalItems) {}
