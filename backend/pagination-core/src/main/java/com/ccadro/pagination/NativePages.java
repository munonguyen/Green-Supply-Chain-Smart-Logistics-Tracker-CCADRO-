package com.ccadro.pagination;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;

/** Domain-owned SQL only. Bind request values; retain identical predicates in count and data. */
public final class NativePages {
  private NativePages() {}

  /** Internal helper: callers pass compile-time SQL fragments and allowlisted order clauses only. */
  @SuppressWarnings("java:S2077")
  public static <T> PageResult<T> query(
      EntityManager em,
      Class<T> type,
      String sql,
      String order,
      Map<String, Object> parameters,
      PageInput input) {
    input.validate();
    var count = em.createNativeQuery("SELECT count(*) FROM (" + sql + ") page_count");
    var data = em.createNativeQuery(sql + " ORDER BY " + order, type);
    parameters.forEach(
        (key, value) -> {
          count.setParameter(key, value);
          data.setParameter(key, value);
        });
    long total = ((Number) count.getSingleResult()).longValue();
    @SuppressWarnings("unchecked")
    List<T> rows =
        data.setFirstResult(input.offset()).setMaxResults(input.getSize()).getResultList();
    return PageResult.of(rows, input, total);
  }
}
