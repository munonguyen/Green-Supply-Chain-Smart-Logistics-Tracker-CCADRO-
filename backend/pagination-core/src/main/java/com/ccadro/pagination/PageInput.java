package com.ccadro.pagination;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Shared wire contract. Page numbers are zero based and every query is bounded. */
public class PageInput {
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    public static final int MAX_SEARCH_TERMS = 32;
    private boolean includeTotal = true;

    public boolean isIncludeTotal() {
        return includeTotal;
    }

    public void setIncludeTotal(boolean value) {
        includeTotal = value;
    }

    private int page = 0;
    private int size = DEFAULT_SIZE;
    private String q;
    private boolean includeDeleted;
    private boolean deletedOnly;

    public int getPage() {
        return page;
    }

    public void setPage(int value) {
        page = value;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int value) {
        size = value;
    }

    public String getQ() {
        return q;
    }

    public void setQ(String value) {
        q = value;
    }

    public boolean isIncludeDeleted() {
        return includeDeleted;
    }

    public void setIncludeDeleted(boolean value) {
        includeDeleted = value;
    }

    public boolean isDeletedOnly() {
        return deletedOnly;
    }

    public void setDeletedOnly(boolean value) {
        deletedOnly = value;
    }

    public PageInput validate() {
        if (page < 0
                || size < 1
                || size > MAX_SIZE
                || (long) page * size > Integer.MAX_VALUE
                || (q != null && (q.length() > 200 || q.strip().split("\\s+").length > MAX_SEARCH_TERMS)))
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Trang không âm, kích thước 1–100 và từ khóa tối đa 200 ký tự, 32 từ.");
        return this;
    }

    public int offset() {
        validate();
        return page * size;
    }
}
