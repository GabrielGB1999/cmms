package com.grash.advancedsearch;

import com.grash.model.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Ported from grashjs/cmms SearchFieldPolicyTest, adapted to the fork: {@code User} is {@code OwnUser},
 * there is no {@code ApiKey}, and unknown or non-allow-listed paths are rejected rather than let through.
 */
class SearchFieldPolicyTest {

    private static void rejected(Class<?> entity, String field) {
        assertThrows(InvalidSearchFieldException.class, () -> SearchFieldPolicy.validate(entity, field),
                entity + " " + field);
    }

    private static void accepted(Class<?> entity, String field) {
        assertDoesNotThrow(() -> SearchFieldPolicy.validate(entity, field), entity + " " + field);
    }

    @Test
    void validate_regularField_shouldNotThrow() {
        accepted(OwnUser.class, "email");
        accepted(OwnUser.class, "firstName");
        accepted(OwnUser.class, "company.id");
        accepted(WorkOrder.class, "parentRequest.createdBy");
    }

    @Test
    void validate_password_shouldBeRejected() {
        rejected(OwnUser.class, "password");
    }

    @Test
    void validate_nestedPassword_shouldBeRejected() {
        rejected(WorkOrder.class, "assignedTo.password");
        rejected(WorkOrder.class, "createdBy.password"); // createdBy is a Long id, not a relation
        rejected(OwnUser.class, "company.users.password");
        rejected(OwnUser.class, "role.users.password");
    }

    @Test
    void validate_otherSensitiveProperties_shouldBeRejected() {
        rejected(OwnUser.class, "secret");
        rejected(WorkOrder.class, "token");
        rejected(OwnUser.class, "company.secret");
        rejected(null, "password");
    }

    @Test
    void validate_userFieldsOutsideAllowList_shouldBeRejected() {
        for (String f : List.of("username", "userSettings", "superAccountRelations", "parentSuperAccount",
                "ssoProviderId", "paddleUserId", "utmSource", "gclid", "ownsCompany", "workOrders")) {
            rejected(OwnUser.class, f);
            rejected(WorkOrder.class, "primaryUser." + f);
            rejected(WorkOrder.class, "assignedTo." + f);
            rejected(Team.class, "users." + f);
        }
    }

    @Test
    void validate_pathNestedUnderDisallowedField_shouldBeRejected() {
        rejected(OwnUser.class, "userSettings.id");
        rejected(OwnUser.class, "superAccountRelations.childUser");
        rejected(WorkOrder.class, "asset.primaryUser.userSettings");
        rejected(WorkOrder.class, "team.users.userSettings");
    }

    @Test
    void validate_unknownOrMalformedField_shouldBeRejected() {
        rejected(WorkOrder.class, "anyField");
        rejected(WorkOrder.class, "noSuchField.userSettings");
        rejected(WorkOrder.class, "title.length"); // scalar is not traversable
        rejected(WorkOrder.class, "asset..name");
        rejected(WorkOrder.class, "asset.");
        rejected(OwnUser.class, null);
        rejected(OwnUser.class, "  ");
    }

    @Test
    void validate_nullEntity_shouldUseBlocklistOnly() {
        accepted(null, "name");
        accepted(null, "userSettings");
    }

    @Test
    void validate_nestedUserRelation_shouldAllowAllowListedPath() {
        accepted(WorkOrder.class, "primaryUser.email");
        accepted(WorkOrder.class, "assignedTo.email");
        accepted(WorkOrder.class, "team.users.firstName");
        accepted(WorkOrder.class, "asset.primaryUser.email");
    }

    @Test
    void validate_mapAndSetRelations_shouldUnwrapToElementClass() {
        rejected(TestSearchEntity.class, "userMap.userSettings");
        rejected(TestSearchEntity.class, "userSet.password");
        accepted(TestSearchEntity.class, "userMap.email");
        accepted(TestSearchEntity.class, "userSet.firstName");
    }

    @Test
    void validate_nonParameterizedOrNestedGenericCollection_shouldNotBeTraversable() {
        rejected(TestSearchEntity.class, "rawList.userSettings");
        rejected(TestSearchEntity.class, "userListMap.appStats");
        accepted(TestSearchEntity.class, "rawList");
    }

    /**
     * Every filter, quick-search and sort field the web app (frontend/src) and the services send.
     * If this fails after a frontend change, extend the entity or the allow-list deliberately.
     * Left out because the entity has no such attribute, so they already fail on main:
     * Asset "team", WorkOrder "customer", Request sort "status", sorts on Meter/Part "customId", Customer "companyName".
     */
    @Test
    void validate_everyFieldTheAppSends_shouldBeAccepted() {
        List<String> common = List.of("company", "createdBy", "id", "createdAt", "updatedAt");
        Map<Class<?>, List<String>> used = Map.ofEntries(
                Map.entry(WorkOrder.class, List.of("priority", "status", "archived", "parentPreventiveMaintenance",
                        "asset", "category", "team", "primaryUser", "location", "completedBy",
                        "assignedTo", "completedOn", "title", "description", "feedback", "parentRequest.createdBy",
                        "dueDate", "asset.name", "category.name", "customId", "files", "location.name",
                        "primaryUser.firstName")),
                Map.entry(Asset.class, List.of("archived", "category", "location", "area", "model",
                        "primaryUser", "assignedTo", "customers", "vendors", "name", "description",
                        "additionalInfos", "barCode", "assignedTo.firstName", "category.name", "customId", "image",
                        "location.name", "parentAsset.name", "primaryUser.firstName", "status", "teams.name",
                        "vendors.name")),
                Map.entry(PreventiveMaintenance.class, List.of("priority", "title", "description", "name",
                        "asset.name", "assignedTo", "category.name", "customId", "location.name",
                        "primaryUser.firstName", "schedule.startsOn")),
                Map.entry(Request.class, List.of("priority", "title", "description", "customId", "dueDate")),
                Map.entry(OwnUser.class, List.of("firstName", "lastName", "email", "phone", "jobTitle", "rate",
                        "role.name", "enabled", "id", "company", "createdAt")),
                Map.entry(Team.class, List.of("name", "description", "users.firstName")),
                Map.entry(Vendor.class, List.of("name", "vendorType", "companyName", "description", "email",
                        "phone", "rate", "website")),
                Map.entry(Customer.class, List.of("name", "customerType", "billingName", "billingAddress",
                        "billingAddress2", "billingCurrency.name", "email", "phone", "website")),
                Map.entry(Meter.class, List.of("name", "unit", "asset.name", "location.name", "users")),
                Map.entry(Part.class, List.of("name", "description", "additionalInfos", "category", "cost",
                        "minQuantity", "quantity")),
                Map.entry(PurchaseOrder.class, List.of("name", "shippingAdditionalDetail", "shippingShipToName",
                        "shippingCompanyName", "shippingAddress", "shippingCity")),
                Map.entry(Location.class, List.of("name", "address", "customId")),
                Map.entry(File.class, List.of("name", "hidden")),
                Map.entry(Notification.class, List.of("user", "id", "createdAt"))
        );
        List<Executable> checks = new java.util.ArrayList<>();
        used.forEach((entity, fields) -> {
            fields.forEach(f -> checks.add(() -> accepted(entity, f)));
            // users and notifications are not CompanyAudit, so the common company/createdBy filters never apply
            if (entity != OwnUser.class && entity != Notification.class) {
                common.forEach(f -> checks.add(() -> accepted(entity, f)));
            }
        });
        assertAll(checks);
    }

    @SuppressWarnings({"unused", "rawtypes"})
    private static class TestSearchEntity {
        private final Map<String, OwnUser> userMap = new java.util.HashMap<>();
        private final java.util.Set<OwnUser> userSet = new java.util.HashSet<>();
        private final List rawList = new java.util.ArrayList();
        private final Map<String, List<OwnUser>> userListMap = new java.util.HashMap<>();
    }
}
