package vn.t3tarot.api.reading.spread.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.security.jwt.AccessTokenAuthentication;
import vn.t3tarot.api.reading.spread.dto.request.CreateSpreadReadingRequest;
import vn.t3tarot.api.reading.spread.dto.response.SpreadReadingResponse;
import vn.t3tarot.api.reading.spread.entity.SpreadReadingResult;
import vn.t3tarot.api.reading.spread.service.SpreadReadingFacade;

@Tag(name = "reading")
@RestController
@RequestMapping("/readings")
@RequiredArgsConstructor
class SpreadReadingController {

    private final SpreadReadingFacade spreadReadingFacade;

    @Operation(
            summary = "Create a spread reading and charge tokens",
            description = "Requires an access token. Used by website, iOS and Android. One step: the server shuffles"
                    + " the 78 cards with a secure random source, maps the picked positions to cards, decides each"
                    + " card orientation from the reversal mode of the user, stores the reading and charges the"
                    + " tokens in one transaction. The price is the base price of the spread type plus a surcharge"
                    + " for every question after the first, see GET /credits/wallet for the price list. The deck"
                    + " order is never returned and the question is not echoed. Idempotent: the first call returns"
                    + " 201; the same Idempotency-Key with the same body returns 200 with the same reading and no"
                    + " second charge, including concurrent calls. The same key with a different body is rejected."
                    + " The reading stops at DRAWN; the interpretation is not part of this endpoint yet.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The reading already created with this Idempotency-Key"),
        @ApiResponse(responseCode = "201", description = "The reading created and charged by this call"),
        @ApiResponse(
                responseCode = "400",
                description = "error.invalid_param.is_invalid (errors[] names the field), error.invalid_request.malformed,"
                        + " error.idempotency_key.is_missing, error.idempotency_key.is_invalid,"
                        + " error.spread.picked_invalid, error.credit.question_limit_out_of_range",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.unauthenticated",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "402",
                description = "error.credit.insufficient_balance (nothing is stored)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.forbidden (account is not active)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "error.idempotency_key.in_progress (a concurrent charge with the same key was rolled back;"
                        + " retry with the same key)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "error.idempotency_key.is_reused (key used for another request),"
                        + " error.spread.reversal_mode_unsupported",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "503",
                description = "error.spread.content_unavailable (no active content version)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping
    ResponseEntity<SpreadReadingResponse> create(
            AccessTokenAuthentication authentication,
            @Parameter(
                            name = IdempotencyKey.HEADER_NAME,
                            in = ParameterIn.HEADER,
                            required = true,
                            description = "UUID generated by the client for this attempt; reuse it when retrying",
                            example = "8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10")
                    @RequestHeader(value = IdempotencyKey.HEADER_NAME, required = false)
                    String idempotencyKey,
            @Valid @RequestBody CreateSpreadReadingRequest request) {
        IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
        SpreadReadingResult result = spreadReadingFacade.create(authentication.user().userId(), key, request);
        HttpStatus status = result.isCreated() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.response());
    }
}
