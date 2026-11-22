package com.emanuelepaiano.amelielib.config;

import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.model.User;
import com.emanuelepaiano.amelielib.repository.UserRepository;
import com.emanuelepaiano.amelielib.service.PasswordHasher;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * FE9: seed dell'utente di default `admin`/`admin` (una sola volta,
 * al primo avvio quando la tabella users è vuota).
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;

    public DataSeeder(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() == 0) {
            String salt = PasswordHasher.randomSalt();
            User admin = new User("admin", salt, PasswordHasher.hash("admin", salt), Role.ADMIN);
            userRepository.save(admin);
        }
    }
}
