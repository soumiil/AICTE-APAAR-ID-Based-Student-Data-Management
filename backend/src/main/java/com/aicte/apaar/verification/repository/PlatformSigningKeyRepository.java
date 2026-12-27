package com.aicte.apaar.verification.repository;

import com.aicte.apaar.verification.entity.PlatformSigningKey;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlatformSigningKeyRepository extends JpaRepository<PlatformSigningKey, String> {
}
