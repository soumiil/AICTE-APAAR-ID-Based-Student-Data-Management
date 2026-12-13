package com.aicte.apaar.auth.repository;

import com.aicte.apaar.auth.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailBlindIndex(String emailBlindIndex);

    boolean existsByEmailBlindIndex(String emailBlindIndex);

    Optional<User> findByApaarIdBlindIndex(String apaarIdBlindIndex);
}
