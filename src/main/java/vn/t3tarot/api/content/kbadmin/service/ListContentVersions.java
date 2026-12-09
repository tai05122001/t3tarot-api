package vn.t3tarot.api.content.kbadmin.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.content.kbadmin.dto.response.ContentVersionResponse;
import vn.t3tarot.api.content.kbadmin.policy.KbAdminPolicy;
import vn.t3tarot.api.content.kbadmin.repository.ContentVersionRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ListContentVersions {

    private final ContentVersionRepository versions;

    List<ContentVersionResponse> execute() {
        return versions.findRecent(KbAdminPolicy.VERSION_LIST_LIMIT).stream()
                .map(ContentVersionResponse::from)
                .toList();
    }
}
