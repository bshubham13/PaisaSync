package com.paisasync.api.category;

import java.util.Set;

/**
 * Approved category icon keys and accent styling presets matching the frontend catalog.
 */
public final class CategoryStyling {

    public static final Set<String> VALID_ICON_KEYS = Set.of(
            "receipt",
            "landmark",
            "clapperboard",
            "utensils",
            "fuel",
            "shopping_cart",
            "heart_pulse",
            "shield_check",
            "trending_up",
            "sparkles",
            "house",
            "shopping_bag",
            "car",
            "plane",
            "graduation_cap",
            "gift",
            "repeat",
            "banknote",
            "briefcase",
            "building",
            "laptop",
            "percent",
            "rotate_ccw",
            "receipt_text",
            "badge_percent",
            "wallet",
            "circle_dollar"
    );

    public static final Set<String> VALID_ACCENT_CLASSES = Set.of(
            "bg-info/10 text-info",
            "bg-chart-coral/10 text-chart-coral",
            "bg-chart-lilac/10 text-chart-lilac",
            "bg-accent/10 text-accent",
            "bg-warn/10 text-warn",
            "bg-pos/10 text-pos",
            "bg-chart-sky/10 text-chart-sky",
            "bg-muted/15 text-muted"
    );

    private CategoryStyling() {
    }

    public static String defaultIconKey(CategoryType type) {
        return type == CategoryType.income ? "circle_dollar" : "banknote";
    }

    public static String defaultAccentClass(CategoryType type) {
        return type == CategoryType.income ? "bg-pos/10 text-pos" : "bg-accent/10 text-accent";
    }
}
