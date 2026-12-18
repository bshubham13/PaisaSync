package com.paisasync.android.data.remote.dto;

public class CreateCategoryRequestDto {
    public final String name;
    public final String type;
    public final String iconKey;
    public final String accentClass;

    public CreateCategoryRequestDto(String name, String type, String iconKey, String accentClass) {
        this.name = name;
        this.type = type;
        this.iconKey = iconKey;
        this.accentClass = accentClass;
    }
}
