package vn.t3tarot.api.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.constant.ViolationCodes;

class InvalidParamExceptionTest {

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void usesTheInvalidParamErrorCodeAndExposesTheViolations() {
        InvalidParamException exception =
                new InvalidParamException(List.of(new FieldViolation("phone", ViolationCodes.INVALID_FORMAT)));

        assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_PARAM);
        assertThat(exception.getViolations()).containsExactly(new FieldViolation("phone", ViolationCodes.INVALID_FORMAT));
        assertThat(exception.getMessage()).isEqualTo(CommonErrorCode.INVALID_PARAM.code());
    }

    @Test
    void keepsACopyOfTheViolations() {
        List<FieldViolation> source = new ArrayList<>(List.of(new FieldViolation("phone", ViolationCodes.INVALID_FORMAT)));
        InvalidParamException exception = new InvalidParamException(source);
        source.add(new FieldViolation("avatarCode", ViolationCodes.IS_INVALID));

        assertThat(exception.getViolations()).hasSize(1);
        assertThatThrownBy(() -> exception.getViolations().add(new FieldViolation("x", ViolationCodes.IS_INVALID)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void theHandlerAnswersBadRequestWithEveryViolationAndNoMessage() throws Exception {
        mockMvc.perform(get("/stub/invalid-params"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[0].field").value("phone"))
                .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.invalid_format"))
                .andExpect(jsonPath("$.errors[1].field").value("birthDate"))
                .andExpect(jsonPath("$.errors[1].code").value("error.invalid_param.out_of_range"))
                .andExpect(jsonPath("$.detail").doesNotExist());
    }

    @Test
    void anApiExceptionWithoutViolationsStillCarriesNoErrorsArray() throws Exception {
        mockMvc.perform(get("/stub/plain"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @RestController
    static class ThrowingController {

        @GetMapping("/stub/invalid-params")
        String invalidParams() {
            throw new InvalidParamException(List.of(
                    new FieldViolation("phone", ViolationCodes.INVALID_FORMAT),
                    new FieldViolation("birthDate", ViolationCodes.OUT_OF_RANGE)));
        }

        @GetMapping("/stub/plain")
        String plain() {
            throw new ApiException(CommonErrorCode.INVALID_PARAM);
        }
    }
}
