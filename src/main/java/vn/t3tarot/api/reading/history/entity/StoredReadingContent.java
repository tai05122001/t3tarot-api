package vn.t3tarot.api.reading.history.entity;

public record StoredReadingContent(String questionText, String cardTextsJson, String overview, String adviceJson) {
}
