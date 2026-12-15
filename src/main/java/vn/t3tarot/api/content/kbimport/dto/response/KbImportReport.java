package vn.t3tarot.api.content.kbimport.dto.response;

public record KbImportReport(
        boolean dryRun, String contentVersionLabel, int total, int added, int skipped) {
}
