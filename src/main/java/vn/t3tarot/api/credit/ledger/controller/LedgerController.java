package vn.t3tarot.api.credit.ledger.controller;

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
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.t3tarot.api.common.security.jwt.AccessTokenAuthentication;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.credit.ledger.dto.response.LedgerEntryResponse;
import vn.t3tarot.api.credit.ledger.service.LedgerFacade;

@Tag(name = "credit")
@RestController
@RequestMapping("/credits")
@RequiredArgsConstructor
class LedgerController {

    private final LedgerFacade ledgerFacade;

    @Operation(
            summary = "List the token ledger entries of the caller, newest first",
            description = "Requires an access token. Used by website, iOS and Android. Returns only entries of the"
                    + " caller, newest first (decided by the server). Entry types: GRANT, DEBIT, REFUND, EXPIRE,"
                    + " TOPUP, ADJUST; amounts are signed (debits and expiries are negative). Offset pagination:"
                    + " page starts at 0, size defaults to 20 and is at most 50. Read-only, not idempotency-keyed.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "One page of the ledger; items is empty when there is none"),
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
    @GetMapping("/ledger")
    PageResponse<LedgerEntryResponse> list(
            AccessTokenAuthentication authentication, @Parameter(hidden = true) @Valid PageQuery pageQuery) {
        return ledgerFacade.list(authentication.user().userId(), pageQuery);
    }
}
