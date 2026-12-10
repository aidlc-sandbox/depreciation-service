package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AccountMappingRepository;
import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import com.northwindlending.depreciationservice.domain.AuditTrail;
import com.northwindlending.depreciationservice.domain.DomainException;
import com.northwindlending.depreciationservice.domain.MappedAccounts;
import com.northwindlending.depreciationservice.domain.PeriodRef;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * The cut-over load of the account mappings in force (DEP-AD-012): each record becomes an approved version with its
 * original valid-from period, exempt from the earliest-open-period rule of DEP-BR-033 and from the confirmation of the
 * accounts of DEP-BR-059, and is audited. The load publishes no event, since no change happened in Depreciation.
 */
@ApplicationScoped
public class ImportMigratedAccountMappings {

    private static final Logger LOG = Logger.getLogger(ImportMigratedAccountMappings.class);
    private static final String FUNCTION = "importMigratedAccountMappings";
    private static final String REASON = "Taken over at cut-over";

    /** One record of the load, as the legacy extract gives it; the values are validated here. */
    public record Record(
            String legalEntityId,
            String categoryCode,
            String validFromPeriod,
            String depreciationExpenseAccount,
            String accumulatedDepreciationAccount,
            String disposalClearingAccount) {}

    /** A record that was not loaded: its position in the request, its key and why. */
    public record Refusal(int index, String key, String reason) {}

    /** The result of a chunk: the records accepted, including those already loaded, and the ones refused. */
    public record Result(int accepted, List<Refusal> refused) {}

    private final AccountMappingRepository versions;
    private final AssetCategories assetCategories;
    private final AuditTrail audit;
    private final Clock clock;

    /** Creates the command over the versions, the Asset Register, the audit trail and the clock. */
    public ImportMigratedAccountMappings(
            AccountMappingRepository versions, AssetCategories assetCategories, AuditTrail audit, Clock clock) {
        this.versions = versions;
        this.assetCategories = assetCategories;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Loads a chunk of records for the technical account {@code userId}. A record already loaded with the same content is
     * accepted again without effect, so that a chunk can be sent again.
     */
    @Transactional
    // Assumption Q3: as for the category parameters, the technical account of the migration holds no legal entities in
    // its token, so the load checks none (DEP-BR-002 speaks of users); each version records "migration" as proposer and
    // approver and the reason "Taken over at cut-over", and the audit record names the account.
    public Result load(String userId, List<Record> records, String correlationId) {
        Set<String> categories = assetCategories.categoryCodes(correlationId);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        int accepted = 0;
        List<Refusal> refused = new ArrayList<>();
        for (int index = 0; index < records.size(); index++) {
            Record record = records.get(index);
            Optional<String> refusal = loadOne(userId, record, categories, correlationId, now);
            if (refusal.isPresent()) {
                refused.add(new Refusal(index, record.legalEntityId() + "." + record.categoryCode(), refusal.get()));
            } else {
                accepted++;
            }
        }
        LOG.infof("Cut-over load of account mappings: %s accepted, %s refused", accepted, refused.size());
        return new Result(accepted, List.copyOf(refused));
    }

    private Optional<String> loadOne(
            String userId, Record record, Set<String> categories, String correlationId, Instant now) {
        PeriodRef validFrom;
        MappedAccounts accounts;
        try {
            validFrom = PeriodRef.parse(record.validFromPeriod());
            accounts = new MappedAccounts(
                    record.depreciationExpenseAccount(),
                    record.accumulatedDepreciationAccount(),
                    record.disposalClearingAccount());
        } catch (DomainException e) {
            return Optional.of(e.getMessage());
        }
        // Assumption Q4: a migrated record must name a category of the Asset Register's list, like the load of the
        // category parameters does, since DEP-AD-012 validates it "against the rules of the specification".
        if (!categories.contains(record.categoryCode())) {
            return Optional.of("The Asset Register has no category " + record.categoryCode() + ".");
        }
        Optional<AccountMappingVersion> held =
                versions.findApproved(record.legalEntityId(), record.categoryCode(), validFrom);
        if (held.isPresent()) {
            boolean sameLoad = held.get().migrated() && held.get().accounts().equals(accounts);
            return sameLoad ? Optional.empty() : Optional.of("An approved version is already valid from that period.");
        }
        versions.lockCategory(record.legalEntityId(), record.categoryCode());
        AccountMappingVersion version = AccountMappingVersion.migrate(
                UUID.randomUUID(),
                record.legalEntityId(),
                record.categoryCode(),
                versions.nextNumber(record.legalEntityId(), record.categoryCode()),
                validFrom,
                accounts,
                REASON,
                now);
        versions.save(version);
        audit.append(AccountMappingAudit.entry(userId, FUNCTION, null, version, correlationId, now));
        return Optional.empty();
    }
}
