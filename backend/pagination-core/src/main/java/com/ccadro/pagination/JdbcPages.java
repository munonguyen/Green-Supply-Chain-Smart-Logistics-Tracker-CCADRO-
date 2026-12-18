package com.ccadro.pagination;

import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** SQL and selected columns are owned by the domain. Values are always bound parameters. */
public final class JdbcPages {
    private JdbcPages() {}

    public static PageResult<Map<String, Object>> query(
            JdbcTemplate jdbc, String select, String stableOrder, Map<String, ?> values, PageInput input) {
        input.validate();
        var named = new NamedParameterJdbcTemplate(jdbc);
        var params = new HashMap<String, Object>(values);
        Long total = input.isIncludeTotal()
                ? named.queryForObject("SELECT count(*) FROM (" + select + ") page_count", params, Long.class)
                : null;
        params.put("_pageLimit", input.getSize() + (input.isIncludeTotal() ? 0 : 1));
        params.put("_pageOffset", input.offset());
        var rows = named.queryForList(
                select + " ORDER BY " + stableOrder + " LIMIT :_pageLimit OFFSET :_pageOffset", params);
        return input.isIncludeTotal()
                ? PageResult.of(rows, input, total == null ? 0 : total)
                : PageResult.slice(rows, input);
    }
}
