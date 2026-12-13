package com.ccadro.pagination;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;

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
    input.validate();
    var count = em.createNativeQuery("SELECT count(*) FROM (" + sql + ") page_count");
    var data = em.createNativeQuery(sql + " ORDER BY " + order, type);
    parameters.forEach(
        (key, value) -> {
          count.setParameter(key, value);
          data.setParameter(key, value);
        });
    Long total = input.isIncludeTotal() ? ((Number) count.getSingleResult()).longValue() : null;
    @SuppressWarnings("unchecked")
    List<T> rows =
        data.setFirstResult(input.offset())
            .setMaxResults(input.getSize() + (input.isIncludeTotal() ? 0 : 1))
            .getResultList();
    return input.isIncludeTotal()
        ? PageResult.of(rows, input, total)
        : PageResult.slice(rows, input);
  }
}
