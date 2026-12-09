package vn.t3tarot.api.credit.wallet.controller;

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
import vn.t3tarot.api.credit.wallet.dto.response.WalletResponse;
import vn.t3tarot.api.credit.wallet.service.WalletFacade;

@Tag(name = "credit")
@RestController
@RequestMapping("/credits")
@RequiredArgsConstructor
class WalletController {

    private final WalletFacade walletFacade;

    @Operation(
            summary = "View the token wallet of the caller with the current price list",
            description = "Requires an access token. Used by website, iOS and Android. Returns free and paid token"
                    + " balances, the current cycle (start and last day, Asia/Ho_Chi_Minh dates), the next grant date"
                    + " with the tokens it would grant and whether the caller's recent activity qualifies for it, and"
                    + " the price list (spread prices, surcharge per extra question, allowed question range). The"
                    + " wallet is created and settled lazily on first touch: reading it may create the wallet with the"
                    + " first grant, expire unused free tokens of a finished cycle and grant the current cycle; the"
                    + " result is the same however often it is called. Not idempotency-keyed, not counted against any"
                    + " quota.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The wallet and the price list"),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.unauthenticated",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.forbidden (account is not active)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/wallet")
    WalletResponse view(AccessTokenAuthentication authentication) {
        return walletFacade.view(authentication.user().userId());
    }
}
