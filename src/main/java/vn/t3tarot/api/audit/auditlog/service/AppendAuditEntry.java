package vn.t3tarot.api.audit.auditlog.service;

import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.t3tarot.api.audit.AuditEntry;
import vn.t3tarot.api.audit.auditlog.repository.AuditLogHotPathRepository;
import vn.t3tarot.api.common.constant.ErrorResponseKeys;
import vn.t3tarot.api.common.time.VietnamClock;

@Component
@RequiredArgsConstructor
@Transactional
class AppendAuditEntry {

    private final VietnamClock clock;
    private final JsonMapper jsonMapper;
    private final AuditLogHotPathRepository auditLog;

    void execute(AuditEntry entry) {
        auditLog.insert(
                clock.instant(),
                entry.actorType(),
                entry.actorId(),
                entry.action(),
                entry.entityType(),
                entry.entityId(),
                MDC.get(ErrorResponseKeys.REQUEST_ID_MDC_KEY),
                jsonMapper.writeValueAsString(entry.details()));
    }
}
