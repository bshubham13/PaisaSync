package com.paisasync.android.data.mapper;

import com.paisasync.android.data.remote.dto.AccountResponseDto;
import com.paisasync.android.domain.model.Account;
import java.util.ArrayList;
import java.util.List;

public final class AccountMapper {

    private AccountMapper() {
    }

    public static Account fromDto(AccountResponseDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Account response item is null");
        }
        if (isBlank(dto.id) || isBlank(dto.name) || isBlank(dto.type)) {
            throw new IllegalArgumentException("Account response is missing required fields");
        }
        return new Account(
                dto.id,
                dto.name,
                dto.type,
                dto.openingBalancePaise,
                dto.balancePaise,
                dto.transactionCount
        );
    }

    public static List<Account> fromDtoList(List<AccountResponseDto> dtos) {
        if (dtos == null) {
            return new ArrayList<>();
        }
        List<Account> result = new ArrayList<>(dtos.size());
        for (AccountResponseDto dto : dtos) {
            result.add(fromDto(dto));
        }
        return result;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
