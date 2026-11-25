package ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.rest.dto;

import io.micronaut.serde.annotation.Serdeable;

@Serdeable
public record MatchHistoryItemDto(
    String matchId,
    String mapName,
    String result,
    int deltaRR,
    String tierStatus
) {}
