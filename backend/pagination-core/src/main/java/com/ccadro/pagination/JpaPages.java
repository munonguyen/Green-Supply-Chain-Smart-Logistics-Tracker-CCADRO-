package com.ccadro.pagination;

import java.text.Normalizer;
import java.util.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.*;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Only domain code supplies entity property names. No request value becomes SQL or a sort column.
 */
public final class JpaPages {
    public enum TextPresence {
        EMPTY,
        PRESENT
    }

    private JpaPages() {}

    public static <T> PageResult<T> query(EntityManager em, Class<T> type, PageInput input, Map<String, ?> filters) {
        return query(em, type, input, filters, "createdAt", true);
    }

    public static <T> PageResult<T> query(
            EntityManager em,
            Class<T> type,
            PageInput input,
            Map<String, ?> filters,
            String orderedAt,
            boolean softDelete) {
        return query(em, type, input, filters, orderedAt, softDelete, null);
    }

    public static <T> PageResult<T> query(
            EntityManager em,
            Class<T> type,
            PageInput input,
            Map<String, ?> filters,
            String orderedAt,
            boolean softDelete,
            java.util.function.BiFunction<Root<T>, CriteriaBuilder, Predicate> extra) {
        input.validate();
        var cb = em.getCriteriaBuilder();
        var data = cb.createQuery(type);
        var root = data.from(type);
        boolean distinct = filters.keySet().stream().anyMatch(k -> k.contains("."));
        data.select(root).distinct(distinct).where(where(cb, root, input, filters, softDelete, extra));
        data.orderBy(cb.desc(root.get(orderedAt)), cb.desc(root.get("id")));
        List<T> rows = em.createQuery(data)
                .setFirstResult(input.offset())
                .setMaxResults(input.getSize() + (input.isIncludeTotal() ? 0 : 1))
                .getResultList();
        if (!input.isIncludeTotal()) return PageResult.slice(rows, input);
        var count = cb.createQuery(Long.class);
        var counted = count.from(type);
        count.select(distinct ? cb.countDistinct(counted.get("id")) : cb.count(counted))
                .where(where(cb, counted, input, filters, softDelete, extra));
        return PageResult.of(rows, input, em.createQuery(count).getSingleResult());
    }

    public static <T> long count(
            EntityManager em,
            Class<T> type,
            PageInput input,
            Map<String, ?> filters,
            java.util.function.BiFunction<Root<T>, CriteriaBuilder, Predicate> extra) {
        input.validate();
        var cb = em.getCriteriaBuilder();
        var query = cb.createQuery(Long.class);
        var root = query.from(type);
        query.select(cb.count(root)).where(where(cb, root, input, filters, true, extra));
        return em.createQuery(query).getSingleResult();
    }

    private static <T> Predicate[] where(
            CriteriaBuilder cb,
            Root<T> root,
            PageInput input,
            Map<String, ?> filters,
            boolean softDelete,
            java.util.function.BiFunction<Root<T>, CriteriaBuilder, Predicate> extra) {
        List<Predicate> terms = new ArrayList<>();
        if (softDelete && input.isDeletedOnly()) terms.add(cb.isTrue(root.get("isDeleted")));
        else if (softDelete && !input.isIncludeDeleted()) terms.add(cb.isFalse(root.get("isDeleted")));
        if (input.getQ() != null && !input.getQ().isBlank()) {
            for (String token : normalize(input.getQ()).strip().split("\\s+"))
                terms.add(cb.like(root.get("searchDocument"), "%" + escape(token) + "%", '!'));
        }
        for (var filter : filters.entrySet()) {
            Object value = filter.getValue();
            if (value == null || value instanceof String s && s.isBlank()) continue;
            Path<?> path = root;
            for (String segment : filter.getKey().split("\\.")) {
                Path<?> candidate = path.get(segment);
                path = Collection.class.isAssignableFrom(candidate.getJavaType()) && path instanceof From<?, ?> from
                        ? from.join(segment)
                        : candidate;
            }
            if (value instanceof TextPresence presence) {
                var empty = cb.or(cb.isNull(path), cb.equal(cb.trim(path.as(String.class)), ""));
                terms.add(presence == TextPresence.EMPTY ? empty : cb.not(empty));
                continue;
            }
            if (path.getJavaType().isEnum() && value instanceof String s) {
                try {
                    value = enumValue(path.getJavaType(), s);
                } catch (IllegalArgumentException e) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bộ lọc không hợp lệ");
                }
            }
            terms.add(value instanceof Collection<?> values ? path.in(values) : cb.equal(path, value));
        }
        if (extra != null) terms.add(extra.apply(root, cb));
        return terms.toArray(Predicate[]::new);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(Class<?> type, String text) {
        return Enum.valueOf((Class<? extends Enum>) type, text.toUpperCase(Locale.ROOT));
    }

    public static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replace('đ', 'd');
    }

    public static String escape(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    public static Map<String, Object> filters(Object... pairs) {
        Map<String, Object> filters = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2)
            if (pairs[i + 1] != null && !(pairs[i + 1] instanceof String text && text.isBlank()))
                filters.put(pairs[i].toString(), pairs[i + 1]);
        return filters;
    }
}
