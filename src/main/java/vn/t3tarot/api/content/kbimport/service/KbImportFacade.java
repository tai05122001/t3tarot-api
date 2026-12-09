package vn.t3tarot.api.content.kbimport.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.content.kbimport.config.KbImportProperties;
import vn.t3tarot.api.content.kbimport.dto.response.KbImportReport;

@Service
@RequiredArgsConstructor
public class KbImportFacade {

    private final ImportCardKb importCardKb;

    public KbImportReport importCardKb(KbImportProperties options) {
        return importCardKb.execute(options);
    }
}
