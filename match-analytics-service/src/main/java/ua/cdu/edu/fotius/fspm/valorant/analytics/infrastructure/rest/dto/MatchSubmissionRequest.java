package ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.rest.dto;

import io.micronaut.serde.annotation.Serdeable;

@Serdeable
public record MatchSubmissionRequest(
    String rosterId,
    String playerId,
    String mapName,
    boolean isWin,
    int roundMargin,
    int kills,
    int deaths,
    int assists,
    int combatScore,
    boolean isAfk
) {}
