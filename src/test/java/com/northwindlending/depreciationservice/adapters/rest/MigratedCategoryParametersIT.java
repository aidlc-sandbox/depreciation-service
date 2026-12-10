package com.northwindlending.depreciationservice.adapters.rest;

import static com.northwindlending.depreciationservice.support.CategoryParametersApi.as;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.importAll;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.migrated;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

import com.northwindlending.depreciationservice.support.TestTokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.ValidatableResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@code importMigratedCategoryParameters} through the running application: the cut-over load of DEP-7.2. */
@QuarkusTest
class MigratedCategoryParametersIT {

    private static List<Map<String, Object>> parametersOfLe01(String legalEntityId) {
        return List.of(
                migrated(legalEntityId, "LAND", "2023-01-01", "NONE", null, null, "0", false),
                migrated(legalEntityId, "BLDG", "2023-01-01", "SL", 33, null, "10", false),
                migrated(legalEntityId, "MACH", "2023-01-01", "SL", 7, null, "5", false),
                migrated(legalEntityId, "VEHI", "2023-01-01", "DB", 5, "40", "5", false),
                migrated(legalEntityId, "ITHW", "2023-01-01", "SL", 5, null, "0", false),
                migrated(legalEntityId, "FURN", "2023-01-01", "SL", 8, null, "0", true),
                migrated(legalEntityId, "OFFC", "2023-01-01", "SL", 5, null, "0", true),
                migrated(legalEntityId, "TOOL", "2023-01-01", "SL", 4, null, "0", false),
                migrated(legalEntityId, "SOFT", "2023-01-01", "SL", 3, null, "0", false));
    }

    private static ValidatableResponse versionsOf(String legalEntityId) {
        return as("auditor-1", Set.of(TestTokens.AUDITOR), legalEntityId)
                .get("/v1/category-parameter-versions?legalEntityId=" + legalEntityId + "&size=100")
                .then();
    }

    @Test
    @DisplayName(
            "importMigratedCategoryParameters DEP-BR-033, DEP-7.2 loads the nine categories of LE02 as APPROVED versions valid from 2023-01-01, before the earliest open period (DEP-E01-S02 AC12)")
    void theCutOverLoadApprovesTheNineCategoriesFromTheOriginalDate_DEP_BR_033_DEP_7_2() {
        importAll(parametersOfLe01("LE02"))
                .statusCode(200)
                .body("accepted", equalTo(9))
                .body("refused", hasSize(0));

        versionsOf("LE02")
                .statusCode(200)
                .body("totalItems", equalTo(9))
                .body(
                        "items.categoryCode",
                        containsInAnyOrder("LAND", "BLDG", "MACH", "VEHI", "ITHW", "FURN", "OFFC", "TOOL", "SOFT"))
                .body("items.versionState", everyItem(equalTo("APPROVED")))
                .body("items.validFrom", everyItem(equalTo("2023-01-01")))
                .body("items.migrated", everyItem(equalTo(true)))
                .body("items.proposedBy", everyItem(equalTo("migration")))
                .body("items.decidedBy", everyItem(equalTo("migration")))
                .body("items.find { it.categoryCode == 'LAND' }.method", equalTo("NONE"))
                .body("items.find { it.categoryCode == 'LAND' }.usefulLife", nullValue())
                .body("items.find { it.categoryCode == 'LAND' }.decliningBalanceRate", nullValue())
                .body("items.find { it.categoryCode == 'VEHI' }.decliningBalanceRate", equalTo("40"))
                .body("items.find { it.categoryCode == 'FURN' }.lowValueEligible", equalTo(true))
                .body("items.find { it.categoryCode == 'BLDG' }.residualValuePercentage", equalTo("10"));
    }

    @Test
    @DisplayName(
            "importMigratedCategoryParameters DEP-BR-033 accepts a record sent again with the same content and changes nothing")
    void aRecordSentAgainHasNoEffect_DEP_BR_033() {
        List<Map<String, Object>> records = List.of(
                migrated("LE07", "LAND", "2023-01-01", "NONE", null, null, "0", false),
                migrated("LE07", "TOOL", "2023-01-01", "SL", 4, null, "0", false));
        importAll(records).statusCode(200).body("accepted", equalTo(2));

        importAll(records).statusCode(200).body("accepted", equalTo(2)).body("refused", hasSize(0));

        versionsOf("LE07").body("totalItems", equalTo(2)).body("items.version", containsInAnyOrder(1, 1));
    }

    @Test
    @DisplayName(
            "importMigratedCategoryParameters DEP-BR-032 refuses a record that breaks the limits and loads the others")
    void aRecordThatBreaksTheLimitsIsRefusedAndTheOthersAreLoaded_DEP_BR_032() {
        List<Map<String, Object>> records = List.of(
                migrated("LE08", "MACH", "2023-01-01", "SL", 7, null, "5", false),
                migrated("LE08", "VEHI", "2023-01-01", "DB", 5, "0", "5", false),
                migrated("LE08", "ZZZZ", "2023-01-01", "SL", 5, null, "0", false),
                migrated("LE08", "BLDG", "2023-01-01", "SL", 51, null, "10", false));

        importAll(records)
                .statusCode(200)
                .body("accepted", equalTo(1))
                .body("refused.index", contains(1, 2, 3))
                .body("refused.key", contains("LE08.VEHI", "LE08.ZZZZ", "LE08.BLDG"));
    }

    @Test
    @DisplayName(
            "importMigratedCategoryParameters DEP-BR-033 refuses a record whose valid-from date another approved version holds with other values")
    void aRecordWhoseDateIsTakenWithOtherValuesIsRefused_DEP_BR_033() {
        importAll(List.of(migrated("LE09", "SOFT", "2023-01-01", "SL", 3, null, "0", false)))
                .body("accepted", equalTo(1));

        importAll(List.of(migrated("LE09", "SOFT", "2023-01-01", "SL", 5, null, "0", false)))
                .statusCode(200)
                .body("accepted", equalTo(0))
                .body("refused.index", contains(0));
    }

    @Test
    @DisplayName(
            "importMigratedCategoryParameters refuses a chunk of more than 1,000 records as invalid input (DEP-AD-012)")
    void aChunkOfMoreThanOneThousandRecordsIsRefused() {
        List<Map<String, Object>> records = new ArrayList<>();
        for (int i = 0; i < 1001; i++) {
            records.add(migrated("LE09", "LAND", "2023-01-01", "NONE", null, null, "0", false));
        }

        importAll(records).statusCode(400);
    }
}
