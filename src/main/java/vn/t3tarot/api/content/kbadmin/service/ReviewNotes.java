package vn.t3tarot.api.content.kbadmin.service;

final class ReviewNotes {

    private ReviewNotes() {
    }

    static String normalize(String reviewNote) {
        if (reviewNote == null || reviewNote.isBlank()) {
            return null;
        }
        return reviewNote.strip();
    }
}
