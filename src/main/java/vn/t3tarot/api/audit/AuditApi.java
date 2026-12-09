package vn.t3tarot.api.audit;

public interface AuditApi {

    void record(AuditEntry entry);
}
