package vn.t3tarot.api.reading.stats.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.t3tarot.api.common.security.jwt.AccessTokenAuthentication;
import vn.t3tarot.api.reading.stats.dto.response.StatsResponse;
import vn.t3tarot.api.reading.stats.service.StatsFacade;

@Tag(name = "user")
@RestController
@RequestMapping("/users/me/stats")
@RequiredArgsConstructor
class StatsController {

    private final StatsFacade statsFacade;

    @Operation(
            summary = "View the reading statistics of the caller",
            description = "Requires an access token. Used by website, iOS and Android. Returns the reading count"
                    + " (any status), the daily card streak (consecutive days ending today in Asia/Ho_Chi_Minh, or"
                    + " ending yesterday while today's card is not drawn yet), the follow-up question count, the"
                    + " member days since registration, the topic shares of the spread readings (top 3 plus OTHER,"
                    + " whole percents adding up to 100) and the 3 most drawn cards. Computed from the stored data on"
                    + " every call and never cached; read-only, not idempotency-keyed.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The statistics; lists are empty without data"),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.unauthenticated",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.forbidden (account is not active)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping
    StatsResponse view(AccessTokenAuthentication authentication) {
        return statsFacade.view(authentication.user().userId());
    }
}
