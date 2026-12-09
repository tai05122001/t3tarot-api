package vn.t3tarot.api.identity.passwordlogin.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.t3tarot.api.identity.passwordlogin.dto.request.LoginRequest;
import vn.t3tarot.api.identity.passwordlogin.service.PasswordLoginFacade;
import vn.t3tarot.api.identity.session.dto.response.TokenResponse;
import vn.t3tarot.api.identity.shared.controller.ClientInfoResolver;

@Tag(name = "auth")
@RestController
@RequestMapping("/auth/login")
@RequiredArgsConstructor
class PasswordLoginController {

    private final PasswordLoginFacade passwordLoginFacade;

    @Operation(
            summary = "Log in with username and password",
            description = "Public. Used by website, iOS and Android. Not idempotent. Attempts are limited per"
                    + " username (and per IP when enabled) before the password is checked; the account is locked"
                    + " after repeated wrong passwords.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Token pair"),
        @ApiResponse(
                responseCode = "400",
                description = "error.invalid_param.is_invalid, error.invalid_request.malformed",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.invalid_credentials",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.email_not_verified",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "429",
                description = "error.rate_limit.exceeded; header Retry-After holds the seconds to wait",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping
    TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return passwordLoginFacade.login(request, ClientInfoResolver.resolve(httpRequest));
    }
}
