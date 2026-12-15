package vn.t3tarot.api.content.kbimport.service;

import java.util.List;

public class KbImportException extends RuntimeException {

    private static final int MAX_LISTED = 50;

    private final transient List<String> violations;

    public KbImportException(String message) {
        super(message);
        this.violations = List.of(message);
    }

    public KbImportException(List<String> violations) {
        super(summarize(violations));
        this.violations = List.copyOf(violations);
    }

    public List<String> violations() {
        return violations;
    }

    private static String summarize(List<String> violations) {
        String listed = String.join("; ", violations.stream().limit(MAX_LISTED).toList());
        if (violations.size() > MAX_LISTED) {
            return violations.size() + " violations, first " + MAX_LISTED + ": " + listed;
        }
        return violations.size() + " violations: " + listed;
    }
}
