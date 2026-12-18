package com.paisasync.api.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paisasync.api.account.AccountRepository;
import com.paisasync.api.budget.BudgetRepository;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.transaction.TransactionRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;

class DemoSeedServiceTest {

    @Test
    void rejectsWhenDisabled() {
        DemoSeedService service = createService(false, new String[]{"dev"}, CurrentUserProvider.DEV_USER_ID);
        assertThatThrownBy(service::seedDemoData)
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(de.getCode()).isEqualTo("demo-seed-disabled");
                });
    }

    @Test
    void rejectsProdAndProductionProfiles() {
        DemoSeedService prodService = createService(true, new String[]{"prod"}, CurrentUserProvider.DEV_USER_ID);
        assertThatThrownBy(prodService::seedDemoData)
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("demo-seed-forbidden");
                });

        DemoSeedService productionService = createService(true, new String[]{"PRODUCTION"}, CurrentUserProvider.DEV_USER_ID);
        assertThatThrownBy(productionService::seedDemoData)
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("demo-seed-forbidden");
                });
    }

    @Test
    void rejectsNonDevUser() {
        DemoSeedService service = createService(true, new String[]{"dev"}, UUID.randomUUID());
        assertThatThrownBy(service::seedDemoData)
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("demo-seed-forbidden");
                });
    }

    private static DemoSeedService createService(boolean enabled, String[] profiles, UUID activeUserId) {
        AccountRepository accountRepo = mock(AccountRepository.class);
        CategoryRepository categoryRepo = mock(CategoryRepository.class);
        TransactionRepository txRepo = mock(TransactionRepository.class);
        BudgetRepository budgetRepo = mock(BudgetRepository.class);
        CurrentUserProvider userProvider = mock(CurrentUserProvider.class);
        when(userProvider.getCurrentUserId()).thenReturn(activeUserId);

        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profiles);

        return new DemoSeedService(accountRepo, categoryRepo, txRepo, budgetRepo, userProvider, env, enabled);
    }
}
