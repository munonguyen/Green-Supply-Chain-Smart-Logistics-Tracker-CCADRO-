package com.ccadro.asset.repository.projection;

public enum TransportHistoryOwner {
    CONTAINER("h.container_id"),
    DRIVER("h.driver_id");
    private final String column;

    TransportHistoryOwner(String column) {
        this.column = column;
    }

    public String column() {
        return column;
    }
}
