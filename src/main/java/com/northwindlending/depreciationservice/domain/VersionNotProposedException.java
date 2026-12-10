package com.northwindlending.depreciationservice.domain;

/** A version that is no longer {@code PROPOSED} is decided a second time (DEP-BR-033). */
public class VersionNotProposedException extends ConflictException {

    /** Creates the exception for the state the version has. */
    public VersionNotProposedException(VersionState state) {
        super("NOT_PROPOSED", "Only a proposed version can be approved or rejected; this one is " + state + ".");
    }
}
