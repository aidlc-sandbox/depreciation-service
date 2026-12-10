package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AccountConfirmations;
import com.northwindlending.depreciationservice.domain.AccountMappingRepository;
import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import com.northwindlending.depreciationservice.domain.AccountNotPostableException;
import com.northwindlending.depreciationservice.domain.AuditTrail;
import com.northwindlending.depreciationservice.domain.CategoryNotDepreciatedException;
import com.northwindlending.depreciationservice.domain.CategoryParametersRepository;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.depreciationservice.domain.DepreciationMethod;
import com.northwindlending.depreciationservice.domain.MappedAccounts;
import com.northwindlending.depreciationservice.domain.PeriodBeforeOpenPeriodException;
import com.northwindlending.depreciationservice.domain.PeriodRef;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * The command "Propose account mapping" (DEP-18.2, DEP-UF-04): creates a {@code PROPOSED} version of the three accounts
 * of a depreciated category, from a period that is not before the earliest open period, when the general ledger
 * confirms each account as valid and postable for the legal entity on the day of the proposal (DEP-BR-058,
 * DEP-BR-059, DEP-AD-005).
 */
@ApplicationScoped
public class ProposeAccountMapping {

    private static final Logger LOG = Logger.getLogger(ProposeAccountMapping.class);
    private static final String FUNCTION = "proposeAccountMapping";

    /** What the accountant proposes. */
    public record Proposal(
            String legalEntityId, String categoryCode, PeriodRef validFrom, MappedAccounts accounts, String reason) {

        /** Checks the members. */
        public Proposal {
            Objects.requireNonNull(legalEntityId, "legalEntityId");
            Objects.requireNonNull(categoryCode, "categoryCode");
            Objects.requireNonNull(validFrom, "validFrom");
            Objects.requireNonNull(accounts, "accounts");
            Objects.requireNonNull(reason, "reason");
        }
    }

    private final AccountMappingRepository versions;
    private final CategoryParametersRepository parameters;
    private final GeneralLedgerAccounts ledger;
    private final FiscalCalendar calendar;
    private final AuditTrail audit;
    private final Clock clock;

    /** Creates the command over the versions, the parameters, the general ledger, the calendar, the audit and the clock. */
    public ProposeAccountMapping(
            AccountMappingRepository versions,
            CategoryParametersRepository parameters,
            GeneralLedgerAccounts ledger,
            FiscalCalendar calendar,
            AuditTrail audit,
            Clock clock) {
        this.versions = versions;
        this.parameters = parameters;
        this.ledger = ledger;
        this.calendar = calendar;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Proposes the version for the user, who is authorised for its legal entity.
     *
     * @throws com.northwindlending.depreciationservice.domain.LegalEntityNotAuthorisedException when the user is not
     * @throws CategoryNotDepreciatedException when the category is not depreciated (DEP-BR-035)
     * @throws PeriodBeforeOpenPeriodException when the period is before the earliest open period (DEP-BR-033)
     * @throws AccountNotPostableException when the general ledger does not confirm an account (DEP-BR-059)
     */
    @Transactional
    public AccountMappingVersion propose(Caller caller, Proposal proposal, String correlationId) {
        caller.requireLegalEntity(proposal.legalEntityId());
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        // Assumption Q6: "the day of the proposal" (DEP-BR-059) is the UTC calendar day of the injected clock, as every
        // time is held in UTC (DEP-BR-123); it is the posting date asked of Ledger Postings and the confirmation date.
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        requireDepreciated(proposal, today);
        Optional<PeriodRef> earliestOpen = calendar.earliestOpenPeriod(proposal.legalEntityId(), correlationId);
        // Assumption Q2: a legal entity with no open period at all refuses every valid-from period, like one before it.
        if (earliestOpen.isEmpty() || proposal.validFrom().compareTo(earliestOpen.get()) < 0) {
            throw new PeriodBeforeOpenPeriodException(proposal.validFrom(), earliestOpen);
        }
        // Assumption Q7: the valid-from period is compared with the earliest open period only; the calendar is not
        // asked
        // whether that period exists (a period 13 of a year that has none is accepted), since the Contract names no
        // problem for it and a period after the earliest open one is one the calendar will generate.
        requireConfirmed(proposal, today, correlationId);
        versions.lockCategory(proposal.legalEntityId(), proposal.categoryCode());
        AccountMappingVersion version = AccountMappingVersion.propose(
                UUID.randomUUID(),
                proposal.legalEntityId(),
                proposal.categoryCode(),
                versions.nextNumber(proposal.legalEntityId(), proposal.categoryCode()),
                proposal.validFrom(),
                proposal.accounts(),
                AccountConfirmations.allOn(today),
                proposal.reason(),
                caller.userId(),
                now);
        versions.save(version);
        audit.append(AccountMappingAudit.entry(caller.userId(), FUNCTION, null, version, correlationId, now));
        LOG.infof(
                "Version %s of the account mapping of %s %s proposed",
                version.number(), version.legalEntityId(), version.categoryCode());
        return version;
    }

    // Assumption Q1: a category is depreciated when its approved category parameters in force on the day of the
    // proposal have a method other than NONE (DEP-BR-035); a category with no approved parameters in force is refused
    // too, since the service cannot tell that it is depreciated, and the Contract names no other problem for it.
    private void requireDepreciated(Proposal proposal, LocalDate today) {
        Optional<CategoryParametersVersion> inForce =
                parameters.findInForce(proposal.legalEntityId(), proposal.categoryCode(), today);
        if (inForce.isEmpty()) {
            throw new CategoryNotDepreciatedException(
                    proposal.categoryCode(), "it has no approved category parameters in force.");
        }
        if (inForce.get().parameters().method() == DepreciationMethod.NONE) {
            throw new CategoryNotDepreciatedException(proposal.categoryCode(), "its method is NONE.");
        }
    }

    private void requireConfirmed(Proposal proposal, LocalDate today, String correlationId) {
        MappedAccounts accounts = proposal.accounts();
        Set<String> refused = new LinkedHashSet<>();
        for (String account : new LinkedHashSet<>(List.of(
                accounts.depreciationExpense(), accounts.accumulatedDepreciation(), accounts.disposalClearing()))) {
            if (!ledger.isValidAndPostable(proposal.legalEntityId(), account, today, correlationId)) {
                refused.add(account);
            }
        }
        if (!refused.isEmpty()) {
            throw new AccountNotPostableException(List.copyOf(refused), proposal.legalEntityId(), today);
        }
    }
}
