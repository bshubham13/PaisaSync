package com.paisasync.api.common.config;

import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Provides the active user ID for all domain operations.
 * Returns the fixed single-user development UUID until authentication is introduced.
 */
@Component
public class CurrentUserProvider {

    public static final UUID DEV_USER_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000001");

    public UUID getCurrentUserId() {
        return DEV_USER_ID;
    }
}
