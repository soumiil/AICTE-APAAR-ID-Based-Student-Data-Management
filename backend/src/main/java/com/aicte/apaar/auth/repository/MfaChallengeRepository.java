package com.aicte.apaar.auth.repository;

import com.aicte.apaar.auth.entity.MfaChallenge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MfaChallengeRepository extends JpaRepository<MfaChallenge, UUID> {

    Optional<MfaChallenge> findByChallengeToken(String challengeToken);
}
