package vn.t3tarot.api.reading.history.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.t3tarot.api.common.security.jwt.AccessTokenAuthentication;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingDetailResponse;
import vn.t3tarot.api.reading.history.dto.response.ReadingSummaryResponse;
import vn.t3tarot.api.reading.history.service.ReadingHistoryFacade;

@Tag(name = "reading")
@RestController
@RequestMapping("/readings")
@RequiredArgsConstructor
class ReadingHistoryController {

    private static final String READING_ID_PATH =
            "/{readingId:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}}";

    private final ReadingHistoryFacade readingHistoryFacade;

    @Operation(
            summary = "List the reading history of the caller, newest first",
            description = "Requires an access token. Used by website, iOS and Android. Returns only readings of the"
                    + " caller, ordered by creation time descending (decided by the server). Offset pagination:"
                    + " page starts at 0, size defaults to 20 and is at most 50. Each item carries topic, spread"
                    + " type, date, status and drawn cards, but never the question or interpretation; read-only,"
                    + " not idempotency-keyed and not counted against any quota.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "One page of the history; items is empty when there is none"),
        @ApiResponse(
                responseCode = "400",
                description = "error.invalid_param.is_invalid (page or size out of range or not a number)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.unauthenticated",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.forbidden (account is not active)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @Parameter(
            name = "page",
            in = ParameterIn.QUERY,
            description = "Zero-based page index",
            schema = @Schema(type = "integer", minimum = "0", defaultValue = "0"))
    @Parameter(
            name = "size",
            in = ParameterIn.QUERY,
            description = "Page size",
            schema = @Schema(type = "integer", minimum = "1", maximum = "50", defaultValue = "20"))
    @GetMapping
    PageResponse<ReadingSummaryResponse> list(
            AccessTokenAuthentication authentication, @Parameter(hidden = true) @Valid PageQuery pageQuery) {
        return readingHistoryFacade.list(authentication.user().userId(), pageQuery);
    }

    @Operation(
            summary = "View one reading of the caller with its cards and stored content",
            description = "Requires an access token. Used by website, iOS and Android. Returns the reading, its drawn"
                    + " cards and, while the question is still retained, the stored question and interpretation."
                    + " Reopening never calls the LLM and never draws again. A reading of another user and an unknown"
                    + " id, and a path segment that is not a UUID, all answer 404. Read-only, not idempotency-keyed.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The reading"),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.unauthenticated",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.forbidden (account is not active)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "error.resource.not_found (unknown reading, a reading of another user, or an id that"
                        + " is not a UUID)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(READING_ID_PATH)
    ReadingDetailResponse view(
            AccessTokenAuthentication authentication,
            @Parameter(description = "Reading id", example = "0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5b")
                    @PathVariable
                    UUID readingId) {
        return readingHistoryFacade.view(authentication.user().userId(), readingId);
    }
}
