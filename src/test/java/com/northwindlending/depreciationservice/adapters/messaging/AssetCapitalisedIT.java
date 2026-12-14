package com.northwindlending.depreciationservice.adapters.messaging;

import static com.northwindlending.depreciationservice.support.ProfileApi.as;
import static com.northwindlending.depreciationservice.support.ProfileApi.awaitProfile;
import static com.northwindlending.depreciationservice.support.ProfileApi.capitalised;
import static com.northwindlending.depreciationservice.support.ProfileApi.mapped;
import static com.northwindlending.depreciationservice.support.ProfileApi.parameters;
import static com.northwindlending.depreciationservice.support.ProfileApi.parametersOfDep72;
import static com.northwindlending.depreciationservice.support.ProfileApi.publish;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.northwindlending.depreciationservice.support.TestTokens;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.kafka.InjectKafkaCompanion;
import io.quarkus.test.kafka.KafkaCompanionResource;
import io.restassured.response.ValidatableResponse;
import io.smallrye.reactive.messaging.kafka.companion.KafkaCompanion;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@code onAssetCapitalised} through the running application and Kafka from Dev Services, with notices built from the
 * integration specification of the Asset Register (INT-017, DEL-006): what the profile of a capitalised asset holds
 * (DEP-E02-S01 AC1 to AC3, AC7 to AC15). The tests share one database with the others, so these use legal entities LE21
 * and LE22 and asset identifiers of their own.
 */
@QuarkusTest
@QuarkusTestResource(KafkaCompanionResource.class)
class AssetCapitalisedIT {

    private static final String LE = "LE21";
    private static final String LE_WITHOUT_PARAMETERS = "LE22";

    @InjectKafkaCompanion
    KafkaCompanion companion;

    /** The parameters of DEP-7.2 with their account mappings for LE21, and the categories each scenario needs apart. */
    private static boolean prepared;

    @BeforeEach
    void parametersAndMappings() {
        if (prepared) {
            return;
        }
        prepared = true;
        parametersOfDep72(LE);
        parameters(LE, "LAND", "2023-01-01", "NONE", null, null, "0", false);
        // LE22 has parameters for OFFC but no account mapping valid on 2025-06-01, and none for FURN until 2025-07-01.
        parameters(LE_WITHOUT_PARAMETERS, "OFFC", "2023-01-01", "SL", 5, null, "0", true);
        mapped(LE_WITHOUT_PARAMETERS, "OFFC", "2026-P01");
        parameters(LE_WITHOUT_PARAMETERS, "FURN", "2025-07-01", "SL", 8, null, "0", true);
        mapped(LE_WITHOUT_PARAMETERS, "FURN", "2025-P07");
    }

    private ValidatableResponse capitalise(
            String legalEntityId, String assetId, String category, String cost, String inService) {
        publish(companion, assetId, capitalised(UUID.randomUUID(), assetId, legalEntityId, category, cost, inService));
        return awaitProfile(legalEntityId, assetId);
    }

    @Test
    @DisplayName(
            "DEP-BR-006, DEP-BR-007, DEP-BR-026, DEP-BR-028 onAssetCapitalised creates the profile of FA-00010231 with the notice's data and ITHW's parameters (DEP-E02-S01 AC1)")
    void theProfileTakesTheNoticeAndTheParametersOfItsCategory_DEP_BR_006_DEP_BR_007_DEP_BR_026_DEP_BR_028() {
        capitalise(LE, "FA-00010231", "ITHW", "12000.00", "2025-03-10")
                .body("legalEntityId", equalTo(LE))
                .body("categoryCode", equalTo("ITHW"))
                .body("costCentre", equalTo("CC-4100"))
                .body("acquisitionCost", equalTo("12000.00"))
                .body("quantity", equalTo(1))
                .body("inServiceDate", equalTo("2025-03-10"))
                .body("method", equalTo("SL"))
                .body("usefulLife", equalTo(5))
                .body("residualValue", equalTo("0.00"))
                .body("inServicePeriod", equalTo("2025-P03"))
                .body("plannedEndPeriod", equalTo("2030-P06"))
                .body("state", equalTo("ACTIVE"));
    }

    @Test
    @DisplayName(
            "DEP-BR-007, DEP-BR-034 a later version of the parameters leaves the existing profile as it was, and the next asset takes it (DEP-E02-S01 AC2)")
    void aLaterVersionDoesNotChangeTheExistingProfile_DEP_BR_007_DEP_BR_034() {
        capitalise(LE, "FA-00020001", "ITHW", "12000.00", "2025-03-10");

        parameters(LE, "ITHW", "2026-01-01", "SL", 4, null, "0", false);

        awaitProfile(LE, "FA-00020001").body("usefulLife", equalTo(5)).body("plannedEndPeriod", equalTo("2030-P06"));
        capitalise(LE, "FA-00020002", "ITHW", "9000.00", "2026-02-02")
                .body("usefulLife", equalTo(4))
                .body("plannedEndPeriod", equalTo("2030-P06"));
    }

    @Test
    @DisplayName(
            "DEP-BR-007 two approved versions of MACH: the asset in service on 2025-08-20 takes the first, the one on 2025-09-02 the second (DEP-E02-S01 AC3)")
    void theVersionValidAtTheInServiceDateIsTaken_DEP_BR_007() {
        parameters(LE, "MACH", "2025-09-01", "SL", 10, null, "5", false);

        capitalise(LE, "FA-00030001", "MACH", "70000.00", "2025-08-20").body("usefulLife", equalTo(7));
        capitalise(LE, "FA-00030002", "MACH", "70000.00", "2025-09-02").body("usefulLife", equalTo(10));
    }

    @Test
    @DisplayName(
            "DEP-EX-06, DEP-BR-011, DEP-BR-010 residual values 125,000.00, 4,216.67, 1,599.50, 0.00 and 0.00 and their depreciable bases, none set individually (DEP-E02-S01 AC7)")
    void residualValuesAndDepreciableBasesOfTheExample_DEP_EX_06_DEP_BR_011_DEP_BR_010() {
        String[][] example = {
            {"FA-00040011", "BLDG", "1250000.00", "125000.00", "1125000.00"},
            {"FA-00040012", "MACH", "84333.30", "4216.67", "80116.63"},
            {"FA-00040013", "VEHI", "31990.00", "1599.50", "30390.50"},
            {"FA-00040014", "ITHW", "7420.55", "0.00", "7420.55"},
            {"FA-00040015", "FURN", "18205.90", "0.00", "18205.90"}
        };
        for (String[] row : example) {
            capitalise(LE, row[0], row[1], row[2], "2025-03-10")
                    .body("residualValue", equalTo(row[3]))
                    .body("depreciableBase", equalTo(row[4]))
                    .body("residualValueSetIndividually", equalTo(false));
        }
    }

    @Test
    @DisplayName(
            "DEP-BR-012, DEP-BR-013 a profile just created has accumulated depreciation 0.00, NBV equal to cost, the whole base left and no unposted depreciation (DEP-E02-S01 AC8)")
    void aNewProfileHasNothingDepreciated_DEP_BR_012_DEP_BR_013() {
        capitalise(LE, "FA-00050001", "MACH", "84333.30", "2025-03-10")
                .body("accumulatedDepreciation", equalTo("0.00"))
                .body("netBookValue", equalTo("84333.30"))
                .body("remainingDepreciableAmount", equalTo("80116.63"))
                .body("$", not(hasKey("unpostedDepreciation")))
                .body("firstDepreciationPosted", equalTo(false));
    }

    @Test
    @DisplayName(
            "DEP-BR-008, DEP-BR-014 no parameters of FURN valid on 2025-06-01: pending, with no method, life or planned end, and listed among the pending profiles (DEP-E02-S01 AC9)")
    void withoutParametersTheProfileIsPendingAndListed_DEP_BR_008_DEP_BR_014() {
        capitalise(LE_WITHOUT_PARAMETERS, "FA-00090001", "FURN", "800.00", "2025-06-01")
                .body("state", equalTo("PENDING"))
                .body("$", not(hasKey("method")))
                .body("$", not(hasKey("usefulLife")))
                .body("$", not(hasKey("plannedEndPeriod")))
                .body("$", not(hasKey("residualValue")))
                .body("$", not(hasKey("depreciableBase")))
                .body("$", not(hasKey("remainingDepreciableAmount")))
                .body("$", not(hasKey("lowValueTreatment")));

        as(TestTokens.ACCOUNTANT, LE_WITHOUT_PARAMETERS)
                .queryParam("legalEntityId", LE_WITHOUT_PARAMETERS)
                .queryParam("state", "PENDING")
                .when()
                .get("/v1/profiles")
                .then()
                .statusCode(200)
                .body("items.assetId", contains("FA-00090001"));
    }

    @Test
    @DisplayName(
            "DEP-BR-008, DEP-BR-014 parameters of OFFC but no account mapping valid at the in-service date: pending with the version's parameters, and listed as pending (DEP-E02-S01 AC10)")
    void withoutAnAccountMappingTheProfileIsPendingWithItsParameters_DEP_BR_008_DEP_BR_014() {
        capitalise(LE_WITHOUT_PARAMETERS, "FA-00100001", "OFFC", "300.00", "2025-06-01")
                .body("state", equalTo("PENDING"))
                .body("method", equalTo("SL"))
                .body("usefulLife", equalTo(5))
                .body("lowValueTreatment", equalTo(true));

        as(TestTokens.ACCOUNTANT, LE_WITHOUT_PARAMETERS)
                .queryParam("legalEntityId", LE_WITHOUT_PARAMETERS)
                .queryParam("state", "PENDING")
                .queryParam("assetId", "FA-0010")
                .when()
                .get("/v1/profiles")
                .then()
                .statusCode(200)
                .body("items.assetId", contains("FA-00100001"));
    }

    @Test
    @DisplayName(
            "DEP-BR-035, DEP-BR-014 a LAND asset: not depreciated, with no useful life, no rate and no planned end period (DEP-E02-S01 AC11)")
    void aCategoryNotDepreciatedGivesAProfileNotDepreciated_DEP_BR_035_DEP_BR_014() {
        capitalise(LE, "FA-00110001", "LAND", "900000.00", "2025-06-01")
                .body("state", equalTo("NOT_DEPRECIATED"))
                .body("method", equalTo("NONE"))
                .body("$", not(hasKey("usefulLife")))
                .body("$", not(hasKey("decliningBalanceRate")))
                .body("$", not(hasKey("plannedEndPeriod")));
    }

    @Test
    @DisplayName(
            "DEP-BR-101, DEP-BR-014 an asset of cost 0.00 has a depreciable base of 0.00 and is fully depreciated (DEP-E02-S01 AC12)")
    void aZeroCostAssetIsFullyDepreciated_DEP_BR_101_DEP_BR_014() {
        capitalise(LE, "FA-00120001", "ITHW", "0.00", "2025-06-01")
                .body("depreciableBase", equalTo("0.00"))
                .body("state", equalTo("FULLY_DEPRECIATED"));
    }

    @Test
    @DisplayName(
            "DEP-BR-103 an in-service date of 2026-09-15 gives an active profile with in-service period 2026-P09 (DEP-E02-S01 AC13)")
    void aFutureInServiceDateGivesAnActiveProfile_DEP_BR_103() {
        capitalise(LE, "FA-00130001", "ITHW", "5000.00", "2026-09-15")
                .body("state", equalTo("ACTIVE"))
                .body("inServicePeriod", equalTo("2026-P09"));
    }

    @Test
    @DisplayName(
            "DEP-EX-14, DEP-BR-097, DEP-BR-098 the four assets of 2026-05-12: low value for 480.00 and 500.00, the general rules for 520.00 and for the TOOL (DEP-E02-S01 AC14)")
    void lowValueAssetsOfTheExample_DEP_EX_14_DEP_BR_097_DEP_BR_098() {
        String[][] example = {
            {"FA-00140001", "OFFC", "480.00", "true", "2026-P05"},
            {"FA-00140002", "OFFC", "500.00", "true", "2026-P05"},
            {"FA-00140003", "OFFC", "520.00", "false", "2031-P06"},
            {"FA-00140004", "TOOL", "480.00", "false", "2030-P06"}
        };
        for (String[] row : example) {
            capitalise(LE, row[0], row[1], row[2], "2026-05-12")
                    .body("lowValueTreatment", equalTo(Boolean.parseBoolean(row[3])))
                    .body("residualValue", equalTo("0.00"))
                    .body("plannedEndPeriod", equalTo(row[4]));
        }
    }

    @Test
    @DisplayName(
            "DEP-BR-098 a profile created with low-value treatment keeps it when the category stops being eligible (DEP-E02-S01 AC15)")
    void theProfileKeepsItsLowValueDecision_DEP_BR_098() {
        capitalise(LE, "FA-00150001", "FURN", "450.00", "2026-05-12").body("lowValueTreatment", equalTo(true));

        parameters(LE, "FURN", "2026-06-01", "SL", 8, null, "0", false);

        Map<String, Object> profile = awaitProfile(LE, "FA-00150001").extract().path("$");
        assertEquals(true, profile.get("lowValueTreatment"));
        assertEquals("2026-P05", profile.get("plannedEndPeriod"));
        assertEquals(
                List.of("FA-00150001"),
                as(TestTokens.ACCOUNTANT, LE)
                        .queryParam("legalEntityId", LE)
                        .queryParam("assetId", "FA-00150001")
                        .when()
                        .get("/v1/profiles")
                        .then()
                        .extract()
                        .path("items.assetId"));
    }
}
