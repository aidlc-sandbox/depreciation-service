package com.northwindlending.depreciationservice.domain;

/** The request names a legal entity the user is not authorised for (DEP-BR-002). */
public class LegalEntityNotAuthorisedException extends AccessDeniedException {

    /** Creates the exception for the legal entity the request named. */
    public LegalEntityNotAuthorisedException(String legalEntityId) {
        super("LEGAL_ENTITY_NOT_AUTHORISED", "You are not authorised for legal entity " + legalEntityId + ".");
    }
}
