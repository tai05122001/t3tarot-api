package vn.t3tarot.api.interpretation.providerconfig.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.security.jwt.AccessTokenAuthentication;
import vn.t3tarot.api.interpretation.providerconfig.dto.request.UpdateLlmProviderRequest;
import vn.t3tarot.api.interpretation.providerconfig.dto.response.LlmProviderResponse;
import vn.t3tarot.api.interpretation.providerconfig.service.LlmProviderFacade;

@Tag(name = "admin")
@RestController
@RequestMapping("/admin/llm-providers")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
class LlmProviderController {

    private final LlmProviderFacade llmProviderFacade;

    @Operation(
            summary = "List the LLM provider configurations",
            description = "Requires an access token with role ADMIN. Used by the website admin console only; the"
                    + " mobile app does not call it. Ordered by priority, then code. The API key value is never"
                    + " returned: only the name of the environment variable that holds it (apiKeyEnv) and whether"
                    + " that variable currently has a value (keyPresent).")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "All provider configurations"),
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
    List<LlmProviderResponse> list() {
        return llmProviderFacade.list();
    }

    @Operation(
            summary = "Replace the configuration of one LLM provider",
            description = "Requires an access token with role ADMIN. Used by the website admin console only; the"
                    + " mobile app does not call it. Full replacement of enabled, model, timeoutMs,"
                    + " maxOutputTokens, priority and apiKeyEnv, guarded by the revision read from the list: a"
                    + " stale revision is rejected so two admins cannot overwrite each other. A provider can only"
                    + " be enabled while its apiKeyEnv variable has a value. Idempotent: retrying with the same"
                    + " Idempotency-Key after success returns the stored result without a second change or audit"
                    + " entry. Every change is audited with the changed fields, never with a key.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The configuration after the change"),
        @ApiResponse(
                responseCode = "400",
                description = "error.idempotency_key.is_missing, error.idempotency_key.is_invalid,"
                        + " error.invalid_param.is_invalid with errors[], error.invalid_request.malformed",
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
                description = "error.llm_provider.not_found",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "error.llm_provider.revision_conflict",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "422",
                description = "error.idempotency_key.is_reused, error.llm_provider.key_not_present,"
                        + " error.llm_provider.timeout_out_of_range, error.llm_provider.max_output_out_of_range",
                content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PutMapping("/{code}")
    LlmProviderResponse update(
            AccessTokenAuthentication authentication,
            @PathVariable String code,
            @Parameter(
                            name = IdempotencyKey.HEADER_NAME,
                            in = ParameterIn.HEADER,
                            required = true,
                            description = "UUID generated by the client for this attempt; reuse it when retrying",
                            example = "8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10")
                    @RequestHeader(value = IdempotencyKey.HEADER_NAME, required = false)
                    String idempotencyKey,
            @Valid @RequestBody UpdateLlmProviderRequest request) {
        IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
        return llmProviderFacade.update(authentication.user().userId(), code, key, request);
    }
}
