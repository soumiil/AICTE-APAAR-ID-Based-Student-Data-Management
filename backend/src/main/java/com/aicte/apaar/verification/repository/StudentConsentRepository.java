package com.aicte.apaar.verification.repository;

import com.aicte.apaar.verification.entity.StudentConsent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudentConsentRepository extends JpaRepository<StudentConsent, UUID> {

    List<StudentConsent> findByStudentUserIdOrderByGrantedAtDesc(UUID studentUserId);

    List<StudentConsent> findByStudentRecordIdOrderByGrantedAtDesc(UUID studentRecordId);

    List<StudentConsent> findByStudentRecordIdAndActiveTrueOrderByGrantedAtDesc(UUID studentRecordId);

    List<StudentConsent> findByApaarIdBlindIndexOrderByGrantedAtDesc(String apaarIdBlindIndex);

    List<StudentConsent> findByApaarIdBlindIndexAndActiveTrueOrderByGrantedAtDesc(String apaarIdBlindIndex);

    Optional<StudentConsent> findByConsentTokenAndActiveTrue(String consentToken);
}
