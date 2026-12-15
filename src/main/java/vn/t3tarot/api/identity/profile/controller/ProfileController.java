package vn.t3tarot.api.identity.profile.controller;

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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.security.jwt.AccessTokenAuthentication;
import vn.t3tarot.api.identity.profile.dto.request.UpdateProfileRequest;
import vn.t3tarot.api.identity.profile.dto.response.AvatarListResponse;
import vn.t3tarot.api.identity.profile.dto.response.ProfileResponse;
import vn.t3tarot.api.identity.profile.service.ProfileFacade;

@Tag(name = "user")
@RestController
@RequestMapping("/users/me")
@RequiredArgsConstructor
class ProfileController {

    private final ProfileFacade profileFacade;

    @Operation(
            summary = "View the profile of the caller",
            description = "Requires an access token. Used by website, iOS and Android. Returns the username (null"
                    + " without a password login), display name, the verified email in lower case (an EMAIL identity"
                    + " first, then GOOGLE; null when none is verified), reversal mode, question retention days, the"
                    + " number of readings in any status, the creation time of the account, and the optional"
                    + " phone, avatarCode, birthDate and the zodiac sign derived from birthDate (each null when"
                    + " not set). Read-only, not idempotency-keyed.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The profile"),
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
    ProfileResponse view(AccessTokenAuthentication authentication) {
        return profileFacade.view(authentication.user().userId());
    }

    @Operation(
            summary = "List the avatar codes the caller can pick",
            description = "Requires an access token. Used by website, iOS and Android. Returns every avatar code the"
                    + " server accepts for avatarCode of PATCH /users/me, in the fixed order of the server"
                    + " configuration, and the code currently selected by the caller (null when none). No image URL"
                    + " is returned; the client builds the image from the code. Read-only, not idempotency-keyed.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The avatar codes and the selected one"),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.unauthenticated",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.forbidden (account is not active)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/avatars")
    AvatarListResponse listAvatars(AccessTokenAuthentication authentication) {
        return profileFacade.listAvatars(authentication.user().userId());
    }

    @Operation(
            summary = "Edit the profile of the caller",
            description = "Requires an access token. Used by website, iOS and Android. Partial update: send any"
                    + " subset of displayName, reversalMode, phone, avatarCode and birthDate; a field that is absent"
                    + " or null is left unchanged and at least one field must carry a value. An empty string clears"
                    + " phone, avatarCode or birthDate (displayName cannot be empty). The zodiac sign is derived from"
                    + " birthDate and cannot be sent. The retention days cannot be changed here and a field"
                    + " the server does not know is ignored. A reversal mode change only affects readings drawn"
                    + " afterwards; existing readings are never touched. Idempotency-Key is required and validated"
                    + " but not stored: the request sets absolute values, so sending it again is safe and returns the"
                    + " same result; a stale request retried after another device changed the same field overwrites"
                    + " that change again. Returns the same body as GET /users/me.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The profile after the change"),
        @ApiResponse(
                responseCode = "400",
                description = "error.idempotency_key.is_missing, error.idempotency_key.is_invalid,"
                        + " error.invalid_param.is_invalid (errors[] names displayName with"
                        + " error.invalid_param.length_out_of_range or error.invalid_param.invalid_format, phone with"
                        + " error.invalid_param.invalid_format, avatarCode with error.invalid_param.is_invalid"
                        + " (not an allowed code), birthDate with error.invalid_param.invalid_format (not"
                        + " yyyy-MM-dd) or error.invalid_param.out_of_range (before 1900-01-01 or after today in"
                        + " Asia/Ho_Chi_Minh); without errors[] when no field carries a value),"
                        + " error.invalid_request.malformed (body is not"
                        + " JSON or reversalMode is not OFF, BLOCKED or OPPOSITE)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.unauthenticated",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.forbidden (account is not active)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "415",
                description = "error.http.unsupported_media_type",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "error.profile.reversal_mode_unsupported (OPPOSITE is not available yet)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PatchMapping
    ProfileResponse update(
            AccessTokenAuthentication authentication,
            @Parameter(
                            name = IdempotencyKey.HEADER_NAME,
                            in = ParameterIn.HEADER,
                            required = true,
                            description = "UUID generated by the client for this attempt; not stored, reuse it when"
                                    + " retrying",
                            example = "8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10")
                    @RequestHeader(value = IdempotencyKey.HEADER_NAME, required = false)
                    String idempotencyKey,
            @Valid @RequestBody UpdateProfileRequest request) {
        IdempotencyKey.parse(idempotencyKey);
        return profileFacade.update(authentication.user().userId(), request);
    }
}
