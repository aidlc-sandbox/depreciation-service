package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.ExceptionStatus;
import com.northwindlending.depreciationservice.domain.LegalEntityNotAuthorisedException;
import com.northwindlending.depreciationservice.domain.NoticeRepository;
import com.northwindlending.depreciationservice.domain.NoticeRepository.NoticePage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.Optional;

/** The query for the notices held or reported to the accountant as exceptions (DEP-BR-005, DEP-BR-037, DEP-UF-03). */
@ApplicationScoped
public class ListNoticeExceptions {

    private final NoticeRepository notices;

    /** Creates the query over the notices. */
    public ListNoticeExceptions(NoticeRepository notices) {
        this.notices = notices;
    }

    /**
     * Lists a page of the exceptions of the legal entity, oldest first.
     *
     * @throws LegalEntityNotAuthorisedException when the user is not authorised for the legal entity (DEP-BR-002)
     */
    @Transactional
    public NoticePage list(Caller caller, String legalEntityId, Optional<ExceptionStatus> status, int page, int size) {
        caller.requireLegalEntity(legalEntityId);
        return notices.exceptions(legalEntityId, status, page, size);
    }
}
