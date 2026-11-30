package com.gyote.silvercare.home.query.model;

import java.time.Instant;
import java.util.List;

public record CaregiverHomeView(
        Instant asOf, List<HomeAgendaView> patients, boolean connectionRequired) {}
