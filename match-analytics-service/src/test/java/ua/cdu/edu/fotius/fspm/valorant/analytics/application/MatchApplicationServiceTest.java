package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.http.exceptions.HttpStatusException;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchHistoryItem;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RankCalculatorClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RosterServiceClient;

class MatchApplicationServiceTest {
    private static final String TOKEN = "Bearer test-token";

    private MatchRepository matchRepository;
    private RankCalculatorClient rankClient;
    private RosterServiceClient rosterClient;
    private MatchApplicationService service;

    @BeforeEach
    void setUp() {
        matchRepository = Mockito.mock(MatchRepository.class);
        rankClient = Mockito.mock(RankCalculatorClient.class);
        rosterClient = Mockito.mock(RosterServiceClient.class);
        service = new MatchApplicationService(matchRepository, rankClient, rosterClient);
    }

    @Test
    void submitCreatesMatchAndCallsCollaboratorsInExpectedWay() {
        when(rosterClient.getRoster("r-101", TOKEN))
            .thenReturn(lockedRoster());
        when(rankClient.calculateRating(any()))
            .thenReturn(new RankCalculatorClient.RankCalculationResponse(25, "PROMOTED"));

        MatchApplicationService.SubmissionResult result = service.submit(command(), TOKEN);

        assertEquals(25, result.deltaRR());
        assertEquals("PROMOTED", result.tierStatus());
        verify(rosterClient).archiveRoster("r-101", TOKEN);

        ArgumentCaptor<Match> matchCaptor = ArgumentCaptor.forClass(Match.class);
        verify(matchRepository).save(matchCaptor.capture());
        Match savedMatch = matchCaptor.getValue();
        assertEquals(Match.Result.WIN, savedMatch.result());
        assertEquals("r-101", savedMatch.rosterId());
        assertEquals("p-001", savedMatch.playerId());
        assertEquals(25, savedMatch.deltaRR());
    }

    @Test
    void submitRejectsDraftRosterBeforeRatingAndPersistence() {
        when(rosterClient.getRoster("r-101", TOKEN))
            .thenReturn(new RosterServiceClient.RosterResponse(
                "r-101", "captain", "Ascent", "DRAFT", null, null));

        HttpStatusException exception = assertThrows(HttpStatusException.class,
            () -> service.submit(command(), TOKEN));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        verify(rankClient, never()).calculateRating(any());
        verify(matchRepository, never()).save(any());
        verify(rosterClient, never()).archiveRoster(any(), any());
    }

    @Test
    void submitRejectsArchivedRosterAsConflict() {
        when(rosterClient.getRoster("r-101", TOKEN))
            .thenReturn(new RosterServiceClient.RosterResponse(
                "r-101", "captain", "Ascent", "ARCHIVED", null, null));

        HttpStatusException exception = assertThrows(HttpStatusException.class,
            () -> service.submit(command(), TOKEN));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(rankClient, never()).calculateRating(any());
        verify(matchRepository, never()).save(any());
    }

    @Test
    void submitMapsArchiveConflictToHttpConflict() {
        when(rosterClient.getRoster("r-101", TOKEN)).thenReturn(lockedRoster());
        when(rankClient.calculateRating(any()))
            .thenReturn(new RankCalculatorClient.RankCalculationResponse(25, "PROMOTED"));
        doThrow(new HttpClientResponseException(
            "Already archived", HttpResponse.status(HttpStatus.CONFLICT)))
            .when(rosterClient).archiveRoster("r-101", TOKEN);

        HttpStatusException exception = assertThrows(HttpStatusException.class,
            () -> service.submit(command(), TOKEN));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(matchRepository, never()).save(any());
    }

    @Test
    void submitUnarchivesRosterWhenPersistenceFails() {
        when(rosterClient.getRoster("r-101", TOKEN)).thenReturn(lockedRoster());
        when(rankClient.calculateRating(any()))
            .thenReturn(new RankCalculatorClient.RankCalculationResponse(20, "MAINTAINED"));
        doThrow(new IllegalStateException("database unavailable"))
            .when(matchRepository).save(any());

        HttpStatusException exception = assertThrows(HttpStatusException.class,
            () -> service.submit(command(), TOKEN));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatus());
        verify(rosterClient).unarchiveRoster("r-101", TOKEN);
    }

    @Test
    void historyDelegatesToRepository() {
        List<MatchHistoryItem> expected = List.of(
            new MatchHistoryItem("m-1", "Ascent", "WIN", 25, "PROMOTED"));
        when(matchRepository.findHistoryByPlayer("p-001")).thenReturn(expected);

        List<MatchHistoryItem> actual = service.history("p-001");

        assertEquals(expected, actual);
        verify(matchRepository).findHistoryByPlayer(eq("p-001"));
    }

    private MatchApplicationService.SubmissionCommand command() {
        return new MatchApplicationService.SubmissionCommand(
            "r-101", "p-001", "Ascent", true, 5, 22, 12, 5, 310, false);
    }

    private RosterServiceClient.RosterResponse lockedRoster() {
        return new RosterServiceClient.RosterResponse(
            "r-101", "captain", "Ascent", "LOCKED", null, null);
    }
}
