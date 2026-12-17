package com.paisasync.api.category;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "categories")
public class CategoryEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID id;

    @Column(name = "user_id", updatable = false, columnDefinition = "BINARY(16)")
    private UUID userId;

    @Column(name = "code", updatable = false, length = 64)
    private String code;

    @Column(name = "name", nullable = false, length = 40)
    private String name;

    @Column(name = "name_normalized", nullable = false, length = 40)
    private String nameNormalized;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 16)
    private CategoryType type;

    @Column(name = "is_built_in", nullable = false, updatable = false)
    private boolean builtIn;

    @Column(name = "is_archived", nullable = false)
    private boolean archived;

    @Column(name = "icon_key", nullable = false, length = 32)
    private String iconKey;

    @Column(name = "accent_class", nullable = false, length = 64)
    private String accentClass;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CategoryEntity() {
    }

    public CategoryEntity(
            UUID id,
            UUID userId,
            String code,
            String name,
            String nameNormalized,
            CategoryType type,
            boolean builtIn,
            boolean archived,
            String iconKey,
            String accentClass
    ) {
        this.id = id;
        this.userId = userId;
        this.code = code;
        this.name = name;
        this.nameNormalized = nameNormalized;
        this.type = type;
        this.builtIn = builtIn;
        this.archived = archived;
        this.iconKey = iconKey;
        this.accentClass = accentClass;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getNameNormalized() {
        return nameNormalized;
    }

    public CategoryType getType() {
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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void rename(String name, String nameNormalized) {
        this.name = name;
        this.nameNormalized = nameNormalized;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }
}
