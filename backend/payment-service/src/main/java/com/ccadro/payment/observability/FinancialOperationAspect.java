package com.ccadro.payment.observability;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.core.*;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.*;

import io.micrometer.tracing.Tracer;

@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
@lombok.RequiredArgsConstructor
public class FinancialOperationAspect {
    private final FinancialWorkflow workflow;
    private final Tracer tracer;

    @Around(value = "@annotation(spec)", argNames = "join,spec")
    public Object observe(ProceedingJoinPoint join, FinancialOperation spec) throws Throwable {
        var span = tracer.nextSpan()
                .name("financial." + spec.value().toLowerCase(java.util.Locale.ROOT))
                .start();
        try (var scope = tracer.withSpan(span)) {
            String ref = join.getArgs().length > 0 && join.getArgs()[0] instanceof String value && value.length() < 100
                    ? value
                    : null;
            var attempt = workflow.begin(spec.value(), ref);
            var previous = workflow.enter(attempt);
            try {
                Object result = join.proceed();
                if (TransactionSynchronizationManager.isSynchronizationActive())
                    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                        public void afterCompletion(int status) {
                            workflow.finish(attempt, status == STATUS_COMMITTED, null);
                        }
                    });
                else workflow.finish(attempt, true, null);
                return result;
            } catch (Throwable error) {
                span.error(error);
                workflow.finish(attempt, false, error);
                throw error;
            } finally {
                workflow.restore(previous);
            }
        } finally {
            span.end();
        }
    }
}
