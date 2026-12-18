package com.paisasync.api.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CurrentUserProviderTest {

    @Test
    void returnsFixedDevelopmentUserUuid() {
        CurrentUserProvider provider = new CurrentUserProvider();
        assertThat(provider.getCurrentUserId())
                .isEqualTo(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    }
}
