package com.ccadro.asset.utils;

public final class AssetTextUtils {
    private AssetTextUtils() {}

    public static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
