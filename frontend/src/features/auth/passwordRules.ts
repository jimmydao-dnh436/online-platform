// Client-side copy of the backend password rule (AuthValidation.PASSWORD_REGEX): 8-72 printable
// ASCII characters with an uppercase letter, a digit and a punctuation character. ASCII only because
// BCrypt reads at most 72 BYTES, so a longer or non-ASCII password could lose its tail. The server
// stays the authority; this only saves a round trip.
const PASSWORD_PATTERN = /^(?=.*[A-Z])(?=.*\d)(?=.*[!-/:-@[-`{-~])[ -~]{8,72}$/;

export const PASSWORD_HINT =
  "Use 8 to 72 characters with an uppercase letter, a number and a symbol such as ! or #. Accented letters and emoji are not allowed.";

/** Error text for a new password, or undefined when it satisfies the rule. */
export const validateNewPassword = (value: string): string | undefined =>
  PASSWORD_PATTERN.test(value) ? undefined : PASSWORD_HINT;
