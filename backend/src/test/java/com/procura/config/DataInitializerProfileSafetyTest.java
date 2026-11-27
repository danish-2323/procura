package com.procura.config;

import com.procura.department.repo.DepartmentRepository;
import com.procura.department.repo.WarehouseRepository;
import com.procura.user.repo.RoleRepository;
import com.procura.user.repo.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class DataInitializerProfileSafetyTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withBean(UserRepository.class, () -> mock(UserRepository.class))
        .withBean(RoleRepository.class, () -> mock(RoleRepository.class))
        .withBean(DepartmentRepository.class, () -> mock(DepartmentRepository.class))
        .withBean(WarehouseRepository.class, () -> mock(WarehouseRepository.class))
        .withBean(PasswordEncoder.class, () -> mock(PasswordEncoder.class))
        .withBean(com.procura.payment.repo.PaymentApprovalPolicyRepository.class, () -> mock(com.procura.payment.repo.PaymentApprovalPolicyRepository.class))
        .withUserConfiguration(DataInitializer.class);

    @Test
    @DisplayName("1. 'dev' activates the initializer")
    void devActivatesInitializer() {
        contextRunner.withPropertyValues("spring.profiles.active=dev")
            .run(context -> {
                assertThat(context).hasSingleBean(DataInitializer.class);
            });
    }

    @Test
    @DisplayName("2. 'demo' activates the initializer")
    void demoActivatesInitializer() {
        contextRunner.withPropertyValues("spring.profiles.active=demo")
            .run(context -> {
                assertThat(context).hasSingleBean(DataInitializer.class);
            });
    }

    @Test
    @DisplayName("3. 'test' activates the initializer")
    void testActivatesInitializer() {
        contextRunner.withPropertyValues("spring.profiles.active=test")
            .run(context -> {
                assertThat(context).hasSingleBean(DataInitializer.class);
            });
    }

    @Test
    @DisplayName("4. 'prod' does not activate the initializer")
    void prodDoesNotActivateInitializer() {
        contextRunner.withPropertyValues("spring.profiles.active=prod")
            .run(context -> {
                assertThat(context).doesNotHaveBean(DataInitializer.class);
            });
    }

    @Test
    @DisplayName("5. 'production' does not activate the initializer")
    void productionDoesNotActivateInitializer() {
        contextRunner.withPropertyValues("spring.profiles.active=production")
            .run(context -> {
                assertThat(context).doesNotHaveBean(DataInitializer.class);
            });
    }

    @Test
    @DisplayName("6a. Mixed 'dev,prod' profile does not activate the initializer bean")
    void mixedDevProdDoesNotActivateBean() {
        contextRunner.withPropertyValues("spring.profiles.active=dev,prod")
            .run(context -> {
                assertThat(context).doesNotHaveBean(DataInitializer.class);
            });
    }

    @Test
    @DisplayName("6b. Mixed 'dev,prod' profile runtime safeguard prevents demo data seeding")
    void mixedDevProdDoesNotSeedDemoData() {
        UserRepository userRepo = mock(UserRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        DepartmentRepository deptRepo = mock(DepartmentRepository.class);
        WarehouseRepository whRepo = mock(WarehouseRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        Environment env = mock(Environment.class);
        com.procura.payment.repo.PaymentApprovalPolicyRepository policyRepo = mock(com.procura.payment.repo.PaymentApprovalPolicyRepository.class);

        when(env.getActiveProfiles()).thenReturn(new String[]{"dev", "prod"});

        DataInitializer initializer = new DataInitializer(userRepo, roleRepo, deptRepo, whRepo, encoder, env, policyRepo);
        initializer.run();

        verifyNoInteractions(userRepo, roleRepo, deptRepo, whRepo, encoder);
    }

    @Test
    @DisplayName("7a. Missing profile configuration does not activate the initializer bean")
    void missingProfileDoesNotActivateBean() {
        contextRunner.run(context -> {
            assertThat(context).doesNotHaveBean(DataInitializer.class);
        });
    }

    @Test
    @DisplayName("7b. Missing profile configuration runtime safeguard prevents demo data seeding")
    void missingProfileDoesNotSeedDemoData() {
        UserRepository userRepo = mock(UserRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        DepartmentRepository deptRepo = mock(DepartmentRepository.class);
        WarehouseRepository whRepo = mock(WarehouseRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        Environment env = mock(Environment.class);
        com.procura.payment.repo.PaymentApprovalPolicyRepository policyRepo = mock(com.procura.payment.repo.PaymentApprovalPolicyRepository.class);

        when(env.getActiveProfiles()).thenReturn(new String[]{});

        DataInitializer initializer = new DataInitializer(userRepo, roleRepo, deptRepo, whRepo, encoder, env, policyRepo);
        initializer.run();

        verifyNoInteractions(userRepo, roleRepo, deptRepo, whRepo, encoder);
    }

    @Test
    @DisplayName("8. Mixed 'demo,production' profile does not activate the initializer bean")
    void mixedDemoProductionDoesNotActivateBean() {
        contextRunner.withPropertyValues("spring.profiles.active=demo,production")
            .run(context -> {
                assertThat(context).doesNotHaveBean(DataInitializer.class);
            });
    }
}
