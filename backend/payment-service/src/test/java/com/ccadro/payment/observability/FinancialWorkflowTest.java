package com.ccadro.payment.observability;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.ccadro.payment.repository.custom.FinancialWorkflowRepositoryCustomImpl;
import com.ccadro.payment.repository.support.FinancialJournal;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.tracing.Tracer;

class FinancialWorkflowTest {
    private final JdbcTemplate business = mock(JdbcTemplate.class);
    private final FinancialJournal journal = mock(FinancialJournal.class);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final FinancialWorkflow workflow = new FinancialWorkflow(
            new FinancialWorkflowRepositoryCustomImpl(journal, business),
            meters,
            mock(Tracer.class),
            "payment-service");

    @AfterEach
    void clean() {
        TransactionSynchronizationManager.clear();
        meters.close();
    }

    @Test
    void rollbackRetainsAttemptButNeverIncrementsCommittedTransitions() {
        var attempt = workflow.begin("PAYOS_WEBHOOK", "PAY-QA");
        workflow.enter(attempt);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        workflow.transition("PAY-QA", "PENDING", "PAID");
        workflow.finish(attempt, false, new IllegalStateException("Rollback fixture"));
        workflow.restore(null);
        assertEquals(
                1,
                meters.get("verdant.financial.transition")
                        .tags("outcome", "ATTEMPTED")
                        .counter()
                        .count());
        assertEquals(
                1,
                meters.get("verdant.financial.transition")
                        .tags("outcome", "ROLLED_BACK")
                        .counter()
                        .count());
        assertNull(meters.find("verdant.financial.transition")
                .tags("outcome", "COMMITTED")
                .counter());
        verify(journal)
                .update(
                        contains("UPDATE financial_operation_attempt SET outcome"),
                        eq("ROLLED_BACK"),
                        anyDouble(),
                        eq("IllegalStateException"),
                        eq(attempt.id));
    }

    @Test
    void duplicateHasNoNewMoneyTransition() {
        var attempt = workflow.begin("PAYOS_WEBHOOK", "PAY-QA");
        workflow.enter(attempt);
        workflow.duplicate();
        workflow.finish(attempt, true, null);
        workflow.restore(null);
        verifyNoInteractions(business);
        assertNull(meters.find("verdant.financial.transition").counter());
        assertEquals(
                1,
                meters.get("verdant.financial.operations")
                        .tags("outcome", "DUPLICATE")
                        .counter()
                        .count());
    }

    @Test
    void committedCounterIsSeparateFromAttemptAndRollback() {
        var attempt = workflow.begin("INVOICE_CREATE", "PAY-QA");
        workflow.enter(attempt);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        workflow.transition("PAY-QA", "NONE", "PENDING");
        workflow.finish(attempt, true, null);
        workflow.restore(null);
        assertEquals(
                1,
                meters.get("verdant.financial.transition")
                        .tags("outcome", "COMMITTED")
                        .counter()
                        .count());
        assertNull(meters.find("verdant.financial.transition")
                .tags("outcome", "ROLLED_BACK")
                .counter());
        verify(business)
                .update(
                        contains("INSERT INTO financial_transition"),
                        any(),
                        eq(attempt.id),
                        eq("PAY-QA"),
                        eq("INVOICE_CREATE"),
                        eq("NONE"),
                        eq("PENDING"),
                        isNull());
    }

    @Test
    void ledgerCannotBeWrittenOutsideTheFinancialTransaction() {
        var attempt = workflow.begin("INVOICE_CREATE", "PAY-QA");
        workflow.enter(attempt);
        assertThrows(IllegalStateException.class, () -> workflow.transition("PAY-QA", "NONE", "PENDING"));
        workflow.restore(null);
        verifyNoInteractions(business);
    }
}
