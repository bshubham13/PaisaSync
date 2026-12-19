package com.paisasync.android.domain.model;

/** Immutable domain model for a built-in or custom category. */
public final class Category {
    private final String id;
    private final String code;
    private final String name;
    private final String type;
    private final boolean builtIn;
    private final boolean archived;
    private final String iconKey;
    private final String accentClass;
    private final boolean inUse;

    public Category(
            String id,
            String code,
            String name,
            String type,
            boolean builtIn,
            boolean archived,
            String iconKey,
            String accentClass,
            boolean inUse
    ) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.type = type;
        this.builtIn = builtIn;
        this.archived = archived;
        this.iconKey = iconKey;
        this.accentClass = accentClass;
        this.inUse = inUse;
    }

    public String getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public boolean isBuiltIn() {
        return builtIn;
    }

    public boolean isArchived() {
        return archived;
    }

    public String getIconKey() {
        return iconKey;
    }

    public String getAccentClass() {
        return accentClass;
    }

    public boolean isInUse() {
        return inUse;
    }

    public boolean canDelete() {
        return !builtIn && !inUse;
    }
}
