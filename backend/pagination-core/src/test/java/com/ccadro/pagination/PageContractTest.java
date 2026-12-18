package com.ccadro.pagination;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class PageContractTest {
    @Test
    void boundsSearchTermsBeforeBuildingMysqlJoins() {
        var page = new PageInput();
        page.setQ("a ".repeat(PageInput.MAX_SEARCH_TERMS));
        assertSame(page, page.validate());
        page.setQ("a ".repeat(PageInput.MAX_SEARCH_TERMS + 1));
        var error = assertThrows(ResponseStatusException.class, page::validate);
        assertEquals(400, error.getStatusCode().value());
        page.setQ(" \t\n ");
        assertSame(page, page.validate());
    }

    @Test
    void validatesBoundsAndDoesNotOverflowOffsets() {
        for (int size : new int[] {0, -1, 101, Integer.MAX_VALUE}) {
            var page = new PageInput();
            page.setSize(size);
            assertThrows(ResponseStatusException.class, page::validate);
        }
        var page = new PageInput();
        page.setPage(-1);
        assertThrows(ResponseStatusException.class, page::validate);
        page.setPage(Integer.MAX_VALUE);
        page.setSize(100);
        assertThrows(ResponseStatusException.class, page::validate);
        page.setPage(0);
        page.setSize(20);
        page.setQ("x".repeat(201));
        assertThrows(ResponseStatusException.class, page::validate);
    }

    @Test
    void countsAndMappingPreserveWholeDatasetTotalsAndLastPage() {
        var input = new PageInput();
        input.setPage(2);
        input.setSize(20);
        var result = PageResult.of(List.of(41, 42), input, 42).map(Object::toString);
        assertEquals(List.of("41", "42"), result.content());
        assertEquals(42, result.totalElements());
        assertEquals(3, result.totalPages());
        assertFalse(result.hasNext());
        input.setPage(0);
        assertTrue(PageResult.of(List.of(1), input, 42).hasNext());
        assertThrows(UnsupportedOperationException.class, () -> result.content().add("43"));
    }

    @Test
    void sliceDoesNotInventTotalsOrLeakLookaheadRow() {
        var input = new PageInput();
        input.setSize(2);
        input.setIncludeTotal(false);
        var result = PageResult.slice(List.of(1, 2, 3), input).map(Object::toString);
        assertEquals(List.of("1", "2"), result.content());
        assertTrue(result.hasNext());
        assertNull(result.totalElements());
        assertNull(result.totalPages());
        assertFalse(result.totalExact());
        assertFalse(PageResult.slice(List.of(1), input).hasNext());
    }

    @Test
    void vietnameseSearchAndWildcardEscapingAreLiteral() {
        assertEquals("dang thi ha noi", JpaPages.normalize("Đặng Thị HÀ NỘI"));
        assertEquals("100!%!_\\", JpaPages.escape("100%_\\"));
        assertEquals("a!!b", JpaPages.escape("a!b"));
    }

    @org.junit.jupiter.api.Test
    void mysqlReadExecutionCapIsRetryableAndDoesNotExposeSql() {
        var error = new org.springframework.dao.DataAccessResourceFailureException(
                "private SQL", new java.sql.SQLException("query interrupted", "HY000", 3024));
        var response = new PageRequestAdvice().database(error);
        org.junit.jupiter.api.Assertions.assertEquals(
                503, response.getStatusCode().value());
        org.junit.jupiter.api.Assertions.assertEquals("1", response.getHeaders().getFirst("Retry-After"));
        org.junit.jupiter.api.Assertions.assertFalse(
                response.getBody().toString().contains("private SQL"));
    }
}
