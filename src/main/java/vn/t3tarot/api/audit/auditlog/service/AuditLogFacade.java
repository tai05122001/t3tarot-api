package vn.t3tarot.api.audit.auditlog.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.audit.AuditApi;
import vn.t3tarot.api.audit.AuditEntry;

@Service
@RequiredArgsConstructor
public class AuditLogFacade implements AuditApi {

    private final AppendAuditEntry appendAuditEntry;

    @Override
    public void record(AuditEntry entry) {
        appendAuditEntry.execute(entry);
    }
}
