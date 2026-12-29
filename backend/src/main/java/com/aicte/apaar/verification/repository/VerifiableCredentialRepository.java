package com.aicte.apaar.verification.repository;

import com.aicte.apaar.verification.entity.VerifiableCredential;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface VerifiableCredentialRepository extends JpaRepository<VerifiableCredential, UUID> {

    Optional<VerifiableCredential> findByCredentialHash(String credentialHash);

    Optional<VerifiableCredential> findFirstByStudentRecordIdAndRevokedFalseOrderByIssuedAtDesc(UUID studentRecordId);

    Optional<VerifiableCredential> findFirstByApaarIdBlindIndexAndRevokedFalseOrderByIssuedAtDesc(String apaarIdBlindIndex);
}
