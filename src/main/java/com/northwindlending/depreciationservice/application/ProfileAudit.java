package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AuditEntry;
import com.northwindlending.depreciationservice.domain.DepreciationProfile;
import com.northwindlending.depreciationservice.domain.NoticeOutcome;
import com.northwindlending.depreciationservice.domain.NoticeReason;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** The audit records of a capitalisation notice (DEP-BR-118): the profile it created, or the notice itself. */
final class ProfileAudit {

    private static final String FUNCTION = "onAssetCapitalised";

    private ProfileAudit() {}

    /** The record of a profile created by the notice; the object is the profile, and it had no values before. */
    static AuditEntry created(UUID noticeId, DepreciationProfile profile, String correlationId, Instant at) {
        return AuditEntry.ofNotice(
                noticeId,
                FUNCTION,
                "PROFILE",
                profile.assetId(),
                profile.legalEntityId(),
                null,
                snapshot(profile),
                correlationId,
                at);
    }

    /** The record of a notice that created nothing: it was held, or reported as a second capitalisation. */
    static AuditEntry notice(
            UUID noticeId,
            String assetId,
            String legalEntityId,
            NoticeOutcome outcome,
            NoticeReason reason,
            String correlationId,
            Instant at) {
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("assetId", assetId);
        after.put("type", "ASSET_CAPITALISED");
        after.put("outcome", outcome.name());
        after.put("reason", reason.name());
        return AuditEntry.ofNotice(
                noticeId, FUNCTION, "NOTICE", noticeId.toString(), legalEntityId, null, after, correlationId, at);
    }

    private static Map<String, Object> snapshot(DepreciationProfile profile) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("assetId", profile.assetId());
        values.put("legalEntityId", profile.legalEntityId());
        values.put("categoryCode", profile.categoryCode());
        values.put("costCentre", profile.costCentre());
        values.put("quantity", profile.quantity());
        values.put("currency", profile.currency());
        values.put("acquisitionCost", profile.acquisitionCost().toPlainString());
        values.put("inServiceDate", profile.inServiceDate().toString());
        values.put("inServicePeriod", profile.inServicePeriod().toString());
        values.put("method", profile.method().map(Enum::name).orElse(null));
        values.put("usefulLife", profile.usefulLife().orElse(null));
        values.put(
                "decliningBalanceRate",
                profile.decliningBalanceRate().map(Percentages::text).orElse(null));
        values.put(
                "residualValuePercentage",
                profile.residualValuePercentage().map(Percentages::text).orElse(null));
        values.put(
                "residualValue",
                profile.residualValue().map(BigDecimal::toPlainString).orElse(null));
        values.put("residualValueSetIndividually", profile.residualValueSetIndividually());
        values.put("lowValueTreatment", profile.lowValueTreatment().orElse(null));
        values.put(
                "depreciableBase",
                profile.depreciableBase().map(BigDecimal::toPlainString).orElse(null));
        values.put(
                "plannedEndPeriod",
                profile.plannedEndPeriod().map(Object::toString).orElse(null));
        values.put("state", profile.state().name());
        return values;
    }
}
