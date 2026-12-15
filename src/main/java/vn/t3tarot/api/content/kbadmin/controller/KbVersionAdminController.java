package vn.t3tarot.api.content.kbadmin.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.security.jwt.AccessTokenAuthentication;
import vn.t3tarot.api.content.kbadmin.dto.response.ActivationResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.ContentVersionResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.CoverageResponse;
import vn.t3tarot.api.content.kbadmin.service.KbAdminFacade;

@Tag(name = "admin")
@RestController
@RequestMapping("/admin/content/versions")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
class KbVersionAdminController {

    private final KbAdminFacade kbAdminFacade;

    @Operation(
            summary = "List the Card KB content versions with their meaning counts",
            description = "Requires an access token with role ADMIN. Used by the website admin console only; the"
                    + " mobile app does not call it. Newest version first, at most 100 versions. Read-only.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The versions"),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.unauthenticated",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.forbidden (caller is not ADMIN)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping
    List<ContentVersionResponse> list() {
        return kbAdminFacade.listVersions();
    }

    @Operation(
            summary = "Show the coverage of one content version against the required topics",
            description = "Requires an access token with role ADMIN. Used by the website admin console only. The"
                    + " required topics come from t3tarot.kb-admin.required-topics (default GENERAL). The version is"
                    + " complete when every card x orientation x required topic is a PUBLISHED meaning; the"
                    + " segments that are not are listed in missing. Read-only.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The coverage"),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.unauthenticated",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.forbidden (caller is not ADMIN)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "error.resource.not_found (unknown version)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{versionId}/coverage")
    CoverageResponse coverage(@Parameter(description = "Content version id", example = "1") @PathVariable int versionId) {
        return kbAdminFacade.viewCoverage(versionId);
    }

    @Operation(
            summary = "Activate a content version so the daily card can read it",
            description = "Requires an access token with role ADMIN. Used by the website admin console only. Only a"
                    + " DRAFT version whose required topics are fully PUBLISHED can be activated. In one"
                    + " transaction the current ACTIVE version becomes RETIRED and this one becomes ACTIVE; an"
                    + " ACTIVE or RETIRED version never changes afterwards. Two concurrent activations: exactly one"
                    + " wins, the other gets 409. Not retry-safe by key: repeating the call after success returns"
                    + " 409 because the version is no longer DRAFT. Audited as KB_VERSION_ACTIVATED.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The version is now ACTIVE"),
        @ApiResponse(
                responseCode = "400",
                description = "error.idempotency_key.is_missing, error.idempotency_key.is_invalid",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "error.auth.unauthenticated",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "403",
                description = "error.auth.forbidden (caller is not ADMIN)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "error.resource.not_found (unknown version)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "error.content_version.invalid_transition (version is not DRAFT),"
                        + " error.content_version.incomplete (required topics not fully PUBLISHED),"
                        + " error.content_version.activation_conflict (another version became ACTIVE first)",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{versionId}/activate")
    ActivationResponse activate(
            AccessTokenAuthentication authentication,
            @Parameter(description = "Content version id", example = "1") @PathVariable int versionId,
            @Parameter(
                            name = IdempotencyKey.HEADER_NAME,
                            in = ParameterIn.HEADER,
                            required = true,
                            description = "UUID generated by the client for this attempt",
                            example = "8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10")
                    @RequestHeader(value = IdempotencyKey.HEADER_NAME, required = false)
                    String idempotencyKey) {
        IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
        return kbAdminFacade.activate(versionId, authentication.user().userId(), key);
    }
}
