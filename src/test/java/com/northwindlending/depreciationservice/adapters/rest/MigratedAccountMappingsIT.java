package com.northwindlending.depreciationservice.adapters.rest;

import static com.northwindlending.depreciationservice.support.AccountMappingApi.list;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.load;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.migratedRecord;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.clockAt;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import com.northwindlending.depreciationservice.support.TestTokens;
import io.quarkus.test.junit.QuarkusTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@code importMigratedAccountMappings} through the running application (DEP-AD-012): the mappings in force at cut-over
 * become approved versions with their original valid-from period. Each test loads a category of LE01 of its own.
 */
@QuarkusTest
class MigratedAccountMappingsIT {

    @BeforeEach
    void fixTheClock() throws Exception {
        clockAt("2024-05-02T08:15:00Z");
    }

    @Test
    @DisplayName(
            "importMigratedAccountMappings DEP-BR-058 loads a mapping as APPROVED with its original valid-from period, even before the earliest open period, and without confirmations (DEP-E01-S03 AC9)")
    void aLoadedMappingIsApprovedWithItsOriginalPeriod_DEP_BR_058() {
        load(List.of(migratedRecord("LE01", "TOOL", "2019-P12", "684800", "126800", "129900")))
                .statusCode(200)
                .body("accepted", equalTo(1))
                .body("refused", empty());

        list(TestTokens.AUDITOR, "LE01", "&categoryCode=TOOL")
                .statusCode(200)
                .body("items", hasSize(1))
                .body("items[0].versionState", equalTo("APPROVED"))
                .body("items[0].validFromPeriod", equalTo("2019-P12"))
                .body("items[0].depreciationExpenseAccount", equalTo("684800"))
                .body("items[0].accumulatedDepreciationAccount", equalTo("126800"))
                .body("items[0].disposalClearingAccount", equalTo("129900"))
                .body("items[0].migrated", equalTo(true))
                .body("items[0].proposedBy", equalTo("migration"))
                .body("items[0].decidedBy", equalTo("migration"))
                .body("items[0].confirmations", empty());
    }

    @Test
    @DisplayName("importMigratedAccountMappings DEP-BR-058 sending the same record again has no further effect (AC9)")
    void theSameRecordSentAgainHasNoEffect_DEP_BR_058() {
        Map<String, Object> record = migratedRecord("LE01", "LAND", "2018-P01", "681000", "121000", "129900");
        load(List.of(record)).statusCode(200).body("accepted", equalTo(1));

        load(List.of(record)).statusCode(200).body("accepted", equalTo(1)).body("refused", empty());

        list(TestTokens.AUDITOR, "LE01", "&categoryCode=LAND").body("totalItems", equalTo(1));
    }

    @Test
    @DisplayName(
            "importMigratedAccountMappings DEP-BR-058 refuses a record whose period already has another approved mapping, and one with an unknown category, and loads the rest (AC9)")
    void aRecordThatConflictsOrNamesAnUnknownCategoryIsRefusedAlone_DEP_BR_058() {
        load(List.of(migratedRecord("LE01", "BLDG", "2017-P01", "681100", "121100", "129900")))
                .statusCode(200);

        load(List.of(
                        migratedRecord("LE01", "BLDG", "2017-P01", "681199", "121100", "129900"),
                        migratedRecord("LE01", "ZZZZ", "2017-P01", "681100", "121100", "129900"),
                        migratedRecord("LE01", "BLDG", "2017-P02", "681100", "121100", "129900")))
                .statusCode(200)
                .body("accepted", equalTo(1))
                .body("refused", hasSize(2))
                .body("refused[0].index", equalTo(0))
                .body("refused[0].key", equalTo("LE01.BLDG"))
                .body("refused[0].reason", containsString("already valid from that period"))
                .body("refused[1].index", equalTo(1))
                .body("refused[1].reason", containsString("ZZZZ"));

        list(TestTokens.AUDITOR, "LE01", "&categoryCode=BLDG&versionState=APPROVED")
                .body("totalItems", equalTo(2))
                .body("items[0].depreciationExpenseAccount", equalTo("681100"));
    }

    @Test
    @DisplayName("importMigratedAccountMappings DEP-BR-058 refuses a request with a malformed period or no account")
    void aMalformedRecordIsRefusedByTheBoundary_DEP_BR_058() {
        load(List.of(migratedRecord("LE01", "XXXX", "2017-13", "684900", "126900", "129900")))
                .statusCode(400);
        load(List.of(migratedRecord("LE01", "XXXX", "2017-P01", "", "126900", "129900")))
                .statusCode(400);
        load(List.of()).statusCode(400);

        list(TestTokens.AUDITOR, "LE01", "&categoryCode=XXXX").body("totalItems", equalTo(0));
    }
}
