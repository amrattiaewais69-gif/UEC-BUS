package edu.uec.utms.identity;

import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.common.web.Envelope;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Server-side password policy (spec §77). */
@Component
public class PasswordPolicy {

    public List<String> violations(String password) {
        List<String> problems = new ArrayList<>();
        if (password == null || password.length() < 10) {
            problems.add("must be at least 10 characters long");
        }
        if (password != null && password.length() > 128) {
            problems.add("must be at most 128 characters long");
        }
        if (password == null || !password.matches(".*[A-Z].*")) {
            problems.add("must contain an uppercase letter");
        }
        if (password == null || !password.matches(".*[a-z].*")) {
            problems.add("must contain a lowercase letter");
        }
        if (password == null || !password.matches(".*\\d.*")) {
            problems.add("must contain a digit");
        }
        if (password != null && !password.matches(".*[^A-Za-z0-9].*")) {
            problems.add("must contain a symbol");
        }
        return problems;
    }

    public void validate(String password, String field) {
        List<String> problems = violations(password);
        if (!problems.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Password does not meet the policy.",
                    problems.stream().map(p -> new Envelope.FieldError(field, p)).toList(), null);
        }
    }
}
