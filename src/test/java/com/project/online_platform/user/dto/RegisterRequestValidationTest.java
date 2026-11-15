package com.project.online_platform.user.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

/** Checks the rules of docs/api/auth-api.md section 5.1 without starting Spring. */
class RegisterRequestValidationTest {

    private static final String VALID_PASSWORD = "S3curePass!";

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsAValidRequest() {
        assertThat(violationsOf(request("NguyenVanA", "learner@example.com", VALID_PASSWORD, "Nguyen Van A")))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "a.b-c_d", "Nam.Nguyen-01", "123"})
    void acceptsValidUsernames(String username) {
        assertThat(violationsOf(request(username, "a@b.com", VALID_PASSWORD, "N"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "nam@x", "nam van", "nam/van", "Nguyễn"})
    void rejectsInvalidUsernames(String username) {
        assertThat(violationsOf(request(username, "a@b.com", VALID_PASSWORD, "N"))).contains("username");
    }

    @Test
    void rejectsUsernameLongerThan30() {
        assertThat(violationsOf(request("a".repeat(31), "a@b.com", VALID_PASSWORD, "N"))).contains("username");
        assertThat(violationsOf(request("a".repeat(30), "a@b.com", VALID_PASSWORD, "N"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "alllowercase1!",   // no uppercase
            "NoDigitsHere!",    // no digit
            "NoSpecial123A",    // no special character
            "Sh0rt!A",          // 7 characters
            "Pässw0rd!!",       // non-ASCII: would break the 72-byte BCrypt limit reasoning
    })
    void rejectsWeakPasswords(String password) {
        assertThat(violationsOf(request("NguyenVanA", "a@b.com", password, "N"))).contains("password");
    }

    @Test
    void passwordLengthBoundaryIs72() {
        String at72 = "Aa1!" + "x".repeat(68);
        assertThat(at72).hasSize(72);
        assertThat(violationsOf(request("NguyenVanA", "a@b.com", at72, "N"))).isEmpty();
        assertThat(violationsOf(request("NguyenVanA", "a@b.com", at72 + "x", "N"))).contains("password");
    }

    @Test
    void rejectsBadEmailAndBlankFields() {
        Set<String> fields = violationsOf(request("NguyenVanA", "not-an-email", VALID_PASSWORD, " "));
        assertThat(fields).containsExactlyInAnyOrder("email", "displayName");
    }

    @Test
    void rejectsMissingFields() {
        assertThat(violationsOf(new RegisterRequest(null, null, null, null)))
                .containsExactlyInAnyOrder("username", "email", "password", "displayName");
    }

    @Test
    void toStringDoesNotContainThePassword() {
        assertThat(request("NguyenVanA", "a@b.com", VALID_PASSWORD, "N").toString()).doesNotContain(VALID_PASSWORD);
    }

    private static RegisterRequest request(String username, String email, String password, String displayName) {
        return new RegisterRequest(username, email, password, displayName);
    }

    /** The names of the fields that failed validation. */
    private Set<String> violationsOf(RegisterRequest request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(java.util.stream.Collectors.toSet());
    }
}
