package com.ccadro.pagination;

import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;

/** Domain-owned SQL only. Bind request values; retain identical predicates in count and data. */
public final class NativePages {
    private NativePages() {}

    public static <T> PageResult<T> query(
            EntityManager em,
            Class<T> type,
            String sql,
            String order,
            Map<String, Object> parameters,
            PageInput input) {
        return query(em, type, sql, order, parameters, input, input.offset());
    }

    /** A domain may supply zero offset after binding a seek predicate in its SQL. */
    public static <T> PageResult<T> query(
            EntityManager em,
            Class<T> type,
            String sql,
            String order,
            Map<String, Object> parameters,
            PageInput input,
            int dataOffset) {
        input.validate();
        var count = em.createNativeQuery("SELECT count(*) FROM (" + sql + ") page_count");
        var data = em.createNativeQuery(sql + " ORDER BY " + order, type);
        parameters.forEach((key, value) -> {
            count.setParameter(key, value);
            data.setParameter(key, value);
        });
        Long total = input.isIncludeTotal() ? ((Number) count.getSingleResult()).longValue() : null;
        @SuppressWarnings("unchecked")
        List<T> rows = data.setFirstResult(dataOffset)
                .setMaxResults(input.getSize() + (input.isIncludeTotal() ? 0 : 1))
                .getResultList();
        return input.isIncludeTotal() ? PageResult.of(rows, input, total) : PageResult.slice(rows, input);
    }
}
