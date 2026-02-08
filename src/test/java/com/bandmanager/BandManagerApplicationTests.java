package com.bandmanager;

import com.bandmanager.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class BandManagerApplicationTests {

    @Autowired
    private UserRepository userRepository;

    @Test
    void contextLoads() {
        // Verifies that the Spring context loads successfully,
        // Liquibase migrations ran, and DB connection works.
        assertThat(userRepository).isNotNull();
        assertThat(userRepository.count()).isGreaterThanOrEqualTo(0);
    }
}
