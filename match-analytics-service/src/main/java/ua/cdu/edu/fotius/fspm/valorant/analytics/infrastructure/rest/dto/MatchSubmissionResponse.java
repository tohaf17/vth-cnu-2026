package ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.rest.dto;

import io.micronaut.serde.annotation.Serdeable;

@Serdeable
public record MatchSubmissionResponse(String matchId, int deltaRR, String tierStatus) {}
