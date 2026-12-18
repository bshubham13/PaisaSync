package com.paisasync.android.data.remote.dto;

public class AccountRequestDto {
    public final String name;
    public final String type;
    public final long openingBalancePaise;

    public AccountRequestDto(String name, String type, long openingBalancePaise) {
        this.name = name;
        this.type = type;
        this.openingBalancePaise = openingBalancePaise;
    }
}
