package com.gyote.silvercare.home.api.dto.response;

import java.time.Instant;
import java.util.List;

public record CaregiverHomeResponseDto(
        Instant asOf, List<HomeAgendaResponseDto> patients, boolean connectionRequired) {}
