package com.grash.repository;

import com.grash.dto.analytics.workOrders.WOCosts;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Needs the Postgres of DB_URL, so "mvn test" skips it: run "mvn test -Dtest=WorkOrderRepositoryIT". Rolls back its data.
 */
@SpringBootTest
@Transactional
class WorkOrderRepositoryIT {
    // negative ids can't clash with rows of an existing database
    private static final long COMPANY = -1, OTHER_COMPANY = -2;
    private static final int OPEN = 0, COMPLETE = 3;
    private static final Date START = Timestamp.valueOf("2026-06-01 00:00:00");
    private static final Date END = Timestamp.valueOf("2026-06-30 00:00:00");
    private static final String IN_RANGE = "2026-06-10 12:00:00", OUT_OF_RANGE = "2026-07-10 12:00:00";

    @Autowired
    private WorkOrderRepository workOrderRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeEach
    void setUp() {
        for (long company : new long[]{COMPANY, OTHER_COMPANY}) {
            jdbc.update("INSERT INTO company (id, created_at, updated_at, name, employees_count, demo) " +
                    "VALUES (?, now(), now(), 'c', 1, false)", company);
            jdbc.update("INSERT INTO asset (id, created_at, updated_at, name, company_id, status, archived, is_demo) " +
                    "VALUES (?, now(), now(), 'a', ?, 0, false, false)", company, company);
            jdbc.update("INSERT INTO part (id, created_at, updated_at, name, company_id, cost, min_quantity, quantity, " +
                    "non_stock, is_demo) VALUES (?, now(), now(), 'p', ?, 2.5, 0, 0, false, false)", company, company);
        }
        workOrder(-1, COMPANY, COMPLETE, IN_RANGE);
        workOrder(-2, COMPANY, OPEN, IN_RANGE);
        workOrder(-3, COMPANY, COMPLETE, OUT_OF_RANGE);
        workOrder(-4, OTHER_COMPANY, COMPLETE, IN_RANGE);
    }

    private void workOrder(long id, long company, int status, String date) {
        jdbc.update("INSERT INTO work_order (id, created_at, updated_at, completed_on, title, company_id, asset_id, " +
                        "status, estimated_duration, required_signature, archived, is_demo) " +
                        "VALUES (?, ?::timestamp, now(), ?::timestamp, 'w', ?, ?, ?, 0, false, false, false)",
                id, date, date, company, company, status);
        // 100 * 50 / 3600 is 1.38, floored to 1 per labor
        for (int i = 0; i < 2; i++)
            jdbc.update("INSERT INTO labor (id, created_at, updated_at, duration, hourly_rate, include_to_total_time, " +
                    "logged, company_id, work_order_id, is_demo) VALUES (?, now(), now(), 100, 50, true, false, ?, ?, " +
                    "false)", id * 10 - i, company, id);
        jdbc.update("INSERT INTO part_quantity (id, created_at, updated_at, quantity, company_id, part_id, " +
                "work_order_id, is_demo) VALUES (?, now(), now(), 3, ?, ?, ?, false)", id, company, company, id);
        jdbc.update("INSERT INTO additional_cost (id, created_at, updated_at, cost, include_to_total_cost, " +
                "work_order_id, is_demo) VALUES (?, now(), now(), 4.2, true, ?, false)", id, id);
    }

    private static void assertOnlyOwnCompleteWorkOrderInRange(List<WOCosts> costs) {
        assertEquals(1, costs.size());
        WOCosts cost = costs.get(0);
        assertEquals(COMPANY, cost.getAssetId());
        assertEquals(200, cost.getLaborTime());
        assertEquals(2, cost.getLaborCost());
        assertEquals(7.5, cost.getPartCost());
        assertEquals(4.2, cost.getAdditionalCost());
    }

    @Test
    void costQueriesReturnOnlyTheCompanysCompleteWorkOrdersInRange() {
        assertOnlyOwnCompleteWorkOrderInRange(
                workOrderRepository.findCompleteWOCostsByCompletedOn(COMPANY, START, END));
        assertOnlyOwnCompleteWorkOrderInRange(
                workOrderRepository.findCompleteAssetWOCostsByCreatedAt(COMPANY, START, END));
    }

    @Test
    void incompleteQueryReturnsOnlyTheCompanysOpenWorkOrdersInRange() {
        List<Object[]> rows = workOrderRepository.findIncompleteAssetWOCreationDates(COMPANY, START, END);

        assertEquals(1, rows.size());
        assertEquals(COMPANY, rows.get(0)[0]);
        assertEquals(Timestamp.valueOf(IN_RANGE).getTime(), ((Date) rows.get(0)[1]).getTime());
    }

    // see the comment in application.yml: a default batch size makes lists fail for users linked to a super account
    @Test
    void entitiesAreNotBatchFetchedByDefault() {
        assertTrue(entityManagerFactory.unwrap(SessionFactoryImplementor.class).getSessionFactoryOptions()
                .getDefaultBatchFetchSize() <= 1);
    }
}
