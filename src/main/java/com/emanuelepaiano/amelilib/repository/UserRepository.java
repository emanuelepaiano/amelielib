package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    Optional<User> findByUsername(String username);

    // AM2 (TAM2.5): conteggio ADMIN per il guard "ultimo Administrator"
    long countByRole(Role role);
}
