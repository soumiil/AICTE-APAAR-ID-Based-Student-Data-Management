package com.aicte.apaar.common.seed;

import com.aicte.apaar.analytics.entity.HistoricalEnrollmentBaseline;
import com.aicte.apaar.analytics.repository.HistoricalEnrollmentBaselineRepository;
import com.aicte.apaar.analytics.service.AnomalyDetectionService;
import com.aicte.apaar.apaar.service.MockApaarVerificationService;
import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.entity.User;
import com.aicte.apaar.auth.repository.UserRepository;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.institution.entity.*;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.institution.repository.ProgramQuotaRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import com.aicte.apaar.student.dto.StudentIngestionRequest;
import com.aicte.apaar.student.dto.StudentRecordResponse;
import com.aicte.apaar.student.entity.*;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.student.repository.UploadBatchErrorRepository;
import com.aicte.apaar.student.repository.UploadBatchJobRepository;
import com.aicte.apaar.student.service.StudentIngestionService;
import com.aicte.apaar.verification.dto.GrantConsentRequest;
import com.aicte.apaar.verification.service.ConsentService;
import com.aicte.apaar.verification.service.CredentialService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class DemoDataSeeder implements CommandLineRunner {

    private final InstitutionRepository institutionRepository;
    private final ProgramRepository programRepository;
    private final ProgramQuotaRepository programQuotaRepository;
    private final UserRepository userRepository;
    private final StudentRecordRepository studentRecordRepository;
    private final UploadBatchJobRepository uploadBatchJobRepository;
    private final UploadBatchErrorRepository uploadBatchErrorRepository;
    private final HistoricalEnrollmentBaselineRepository baselineRepository;
    private final StudentIngestionService studentIngestionService;
    private final CredentialService credentialService;
    private final ConsentService consentService;
    private final AnomalyDetectionService anomalyDetectionService;
    private final BlindIndexService blindIndexService;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Override
    public void run(String... args) {
        if (institutionRepository.count() > 0) {
            log.info("DemoDataSeeder: Institutions already exist, skipping initial seed.");
            return;
        }

        log.info("DemoDataSeeder: Seeding AICTE institutions, programs, quotas, demo users, student records, and test anomalies...");

        // 1. Seed 4 AICTE Institutions
        Institution coep = institutionRepository.save(Institution.builder()
                .aictePermanentId("1-101001001")
                .name("COEP Technological University, Pune")
                .state("Maharashtra")
                .district("Pune")
                .universityName("COEP Technological University")
                .institutionType("GOVERNMENT")
                .status("ACTIVE")
                .build());

        Institution rvce = institutionRepository.save(Institution.builder()
                .aictePermanentId("1-202002002")
                .name("RV College of Engineering, Bengaluru")
                .state("Karnataka")
                .district("Bengaluru Urban")
                .universityName("Visvesvaraya Technological University")
                .institutionType("AIDED")
                .status("ACTIVE")
                .build());

        Institution psg = institutionRepository.save(Institution.builder()
                .aictePermanentId("1-303003003")
                .name("PSG College of Technology, Coimbatore")
                .state("Tamil Nadu")
                .district("Coimbatore")
                .universityName("Anna University")
                .institutionType("AIDED")
                .status("ACTIVE")
                .build());

        Institution dtu = institutionRepository.save(Institution.builder()
                .aictePermanentId("1-404004004")
                .name("Delhi Technological University")
                .state("Delhi")
                .district("North West Delhi")
                .universityName("Delhi Technological University")
                .institutionType("GOVERNMENT")
                .status("ACTIVE")
                .build());

        // 2. Seed Programs & Quotas (2026-27)
        Program coepCse = createProgramWithQuotas(coep.getId(), "BTECH-CSE", "B.Tech Computer Science & Engineering",
                ProgramLevel.UG, "2026-27", 12, 10, 2, 2, 2, 2, 1, 1);
        Program coepMtech = createProgramWithQuotas(coep.getId(), "MTECH-DS", "M.Tech Data Science",
                ProgramLevel.PG, "2026-27", 6, 4, 0, 1, 0, 1, 0, 0);
        Program rvceAids = createProgramWithQuotas(rvce.getId(), "BTECH-AIDS", "B.Tech Artificial Intelligence & Data Science",
                ProgramLevel.UG, "2026-27", 10, 8, 1, 1, 1, 1, 0, 0);
        Program psgMech = createProgramWithQuotas(psg.getId(), "DIP-MECH", "Diploma in Mechanical Engineering",
                ProgramLevel.DIPLOMA, "2026-27", 8, 6, 1, 1, 0, 0, 0, 0);
        Program dtuIt = createProgramWithQuotas(dtu.getId(), "BTECH-IT", "B.Tech Information Technology",
                ProgramLevel.UG, "2026-27", 12, 10, 2, 2, 1, 1, 0, 0);

        // 3. Seed Users across all 4 roles
        String aaravApaar = MockApaarVerificationService.generateValidApaarId("10000000001");
        String priyaApaar = MockApaarVerificationService.generateValidApaarId("10000000002");

        seedUserIfAbsent("Dr. Vikram Deshpande (Bureau)", "bureau@aicte-india.org", "Admin@1234",
                "+911129581000", Role.SUPER_ADMIN, null, null, "AICTE Regulation Bureau", true);
        seedUserIfAbsent("Prof. Rajesh Kulkarni (COEP Nodal)", "nodal.coep@aicte-india.org", "College@1234",
                "+912025507000", Role.COLLEGE_ADMINISTRATION, coep.getId(), null, coep.getName(), true);
        seedUserIfAbsent("Dr. Kavitha Rao (RVCE Nodal)", "nodal.rvce@aicte-india.org", "College@1234",
                "+918068188000", Role.COLLEGE_ADMINISTRATION, rvce.getId(), null, rvce.getName(), true);
        User aaravUser = seedUserIfAbsent("Aarav Sharma", "aarav.sharma@student.edu", "Student@1234",
                "+919876500001", Role.STUDENT, coep.getId(), aaravApaar, null, false);
        User priyaUser = seedUserIfAbsent("Priya Nair", "priya.nair@student.edu", "Student@1234",
                "+919876500002", Role.STUDENT, rvce.getId(), priyaApaar, null, false);
        seedUserIfAbsent("Infosys BGV Desk", "verifier@infosys-bgv.com", "Verifier@1234",
                "+918028520261", Role.EXTERNAL_VERIFIER, null, null, "Infosys Background Verification", false);

        // 4. Seed Valid Verified Students via Ingestion Service (passes all 6 rules)
        StudentRecordResponse aaravRec = studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(coep.getId()).programId(coepCse.getId()).academicYear("2026-27")
                .quotaType(QuotaType.GENERAL).rollNumber("26COEP001")
                .apaarId(aaravApaar).fullName("Aarav Sharma")
                .dateOfBirth(LocalDate.of(2005, 4, 15)).gender("MALE")
                .email("aarav.sharma@student.edu").phone("+919876500001")
                .address("Shivajinagar, Pune").domicileState("Maharashtra").nationality("INDIAN")
                .build(), null);

        // Link Aarav's user id so Student Portal lists his record seamlessly
        studentRecordRepository.findById(aaravRec.getId()).ifPresent(rec -> {
            rec.setSubmittedByUserId(aaravUser.getId());
            studentRecordRepository.save(rec);
        });

        studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(coep.getId()).programId(coepCse.getId()).academicYear("2026-27")
                .quotaType(QuotaType.TFW).rollNumber("26COEP002")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000003")).fullName("Rohan Kulkarni")
                .dateOfBirth(LocalDate.of(2004, 11, 9)).gender("MALE")
                .email("rohan.k@student.edu").phone("+919876500003")
                .domicileState("Maharashtra").nationality("INDIAN").build(), null);

        studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(coep.getId()).programId(coepCse.getId()).academicYear("2026-27")
                .quotaType(QuotaType.PMSSS).rollNumber("26COEP003")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000013")).fullName("Tariq Lone")
                .dateOfBirth(LocalDate.of(2005, 7, 11)).gender("MALE")
                .email("tariq.l@student.edu").phone("+919876500013")
                .domicileState("Jammu & Kashmir").nationality("INDIAN").build(), null);

        studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(coep.getId()).programId(coepCse.getId()).academicYear("2026-27")
                .quotaType(QuotaType.FN).rollNumber("26COEP004")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000014")).fullName("Emily Watson")
                .dateOfBirth(LocalDate.of(2004, 9, 28)).gender("FEMALE")
                .email("emily.w@student.edu").phone("+447700900123")
                .domicileState("United Kingdom").nationality("BRITISH").build(), null);

        studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(coep.getId()).programId(coepMtech.getId()).academicYear("2026-27")
                .quotaType(QuotaType.GENERAL).rollNumber("26COEPM01")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000012")).fullName("Neha Gupta")
                .dateOfBirth(LocalDate.of(2001, 10, 8)).gender("FEMALE")
                .email("neha.g@student.edu").phone("+919876500012")
                .domicileState("Delhi").nationality("INDIAN").build(), null);

        // RVCE Verified Students
        StudentRecordResponse priyaRec = studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(rvce.getId()).programId(rvceAids.getId()).academicYear("2026-27")
                .quotaType(QuotaType.GENERAL).rollNumber("26RVCE001")
                .apaarId(priyaApaar).fullName("Priya Nair")
                .dateOfBirth(LocalDate.of(2005, 8, 22)).gender("FEMALE")
                .email("priya.nair@student.edu").phone("+919876500002")
                .domicileState("Karnataka").nationality("INDIAN").build(), null);

        studentRecordRepository.findById(priyaRec.getId()).ifPresent(rec -> {
            rec.setSubmittedByUserId(priyaUser.getId());
            studentRecordRepository.save(rec);
        });

        // PSG Verified Student
        studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(psg.getId()).programId(psgMech.getId()).academicYear("2026-27")
                .quotaType(QuotaType.EWS).rollNumber("26PSG001")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000004")).fullName("Sneha Iyer")
                .dateOfBirth(LocalDate.of(2005, 1, 30)).gender("FEMALE")
                .email("sneha.i@student.edu").phone("+919876500004")
                .domicileState("Tamil Nadu").nationality("INDIAN").build(), null);

        // DTU Verified Students (triggers Z-score spike vs 3-year baseline of [1, 1, 2])
        studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(dtu.getId()).programId(dtuIt.getId()).academicYear("2026-27")
                .quotaType(QuotaType.GENERAL).rollNumber("26DTU001")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000005")).fullName("Vikramaditya Singh")
                .dateOfBirth(LocalDate.of(2004, 6, 18)).gender("MALE")
                .domicileState("Delhi").nationality("INDIAN").build(), null);
        studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(dtu.getId()).programId(dtuIt.getId()).academicYear("2026-27")
                .quotaType(QuotaType.GENERAL).rollNumber("26DTU002")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000007")).fullName("Arjun Reddy")
                .dateOfBirth(LocalDate.of(2003, 3, 12)).gender("MALE")
                .domicileState("Telangana").nationality("INDIAN").build(), null);
        studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(dtu.getId()).programId(dtuIt.getId()).academicYear("2026-27")
                .quotaType(QuotaType.GENERAL).rollNumber("26DTU003")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000009")).fullName("Aditya Verma")
                .dateOfBirth(LocalDate.of(2002, 7, 25)).gender("MALE")
                .domicileState("Uttar Pradesh").nationality("INDIAN").build(), null);
        studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(dtu.getId()).programId(dtuIt.getId()).academicYear("2026-27")
                .quotaType(QuotaType.EWS).rollNumber("26DTU004")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000015")).fullName("Karan Malhotra")
                .dateOfBirth(LocalDate.of(2005, 3, 7)).gender("MALE")
                .domicileState("Punjab").nationality("INDIAN").build(), null);

        // 5. Seed Pending Student Self-Service Submission at COEP (ready for Nodal Officer Approval Queue)
        studentRecordRepository.save(StudentRecord.builder()
                .institutionId(coep.getId()).programId(coepCse.getId()).academicYear("2026-27")
                .quotaType(QuotaType.EWS).rollNumber("26COEP009")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000010"))
                .apaarIdBlindIndex(blindIndexService.computeApaarIndex(MockApaarVerificationService.generateValidApaarId("10000000010")))
                .fullName("Ananya Banerjee")
                .normalizedName("ananya banerjee")
                .dateOfBirth(LocalDate.of(2005, 2, 14)).gender("FEMALE")
                .email("ananya.b@student.edu")
                .emailBlindIndex(blindIndexService.computeEmailIndex("ananya.b@student.edu"))
                .domicileState("West Bengal").nationality("INDIAN")
                .enrollmentStatus(EnrollmentStatus.PENDING_INSTITUTION_APPROVAL)
                .ingestionSource(IngestionSource.STUDENT_SELF_SERVICE)
                .validationSummary("Awaiting institution verification")
                .build());

        // 6. Deliberate Invalid / Duplicate Cases (Batch with Errors + Quarantined Record)
        UploadBatchJob demoErrorBatch = uploadBatchJobRepository.save(UploadBatchJob.builder()
                .institutionId(rvce.getId())
                .fileName("rvce_2026_intake_demo_with_anomalies.csv")
                .sourceType("CSV")
                .status("COMPLETED_WITH_ERRORS")
                .totalRows(5)
                .validRows(1)
                .invalidRows(4)
                .warningRows(0)
                .startedAt(Instant.now().minusSeconds(120))
                .completedAt(Instant.now().minusSeconds(115))
                .build());

        uploadBatchErrorRepository.saveAll(List.of(
                UploadBatchError.builder()
                        .batchJobId(demoErrorBatch.getId()).rowNumber(2)
                        .apaarIdMasked("XXXXXXXX0018").studentName("Aarav Sharma")
                        .ruleCode("RULE_4_CONCURRENT_ENROLLMENT").severity("ERROR").fieldName("apaarId")
                        .errorMessage("Cross-institution concurrent full-time enrollment detected in AICTE institution " + coep.getId() + " for 2026-27")
                        .suggestedFix("Complete transfer/dropout clearance at the prior institution before re-enrolling.")
                        .build(),
                UploadBatchError.builder()
                        .batchJobId(demoErrorBatch.getId()).rowNumber(3)
                        .apaarIdMasked("XXXXXXXX0067").studentName("Meera Deshmukh WrongName")
                        .ruleCode("RULE_2_DEMOGRAPHIC_MISMATCH").severity("ERROR").fieldName("fullName/dateOfBirth/gender")
                        .errorMessage("Name mismatch with APAAR registry (expected 'Meera Deshmukh')")
                        .suggestedFix("Align student Name, DOB, and Gender with official APAAR/ABC registry attributes.")
                        .build(),
                UploadBatchError.builder()
                        .batchJobId(demoErrorBatch.getId()).rowNumber(4)
                        .apaarIdMasked("XXXXXXXX0083").studentName("Kavya Menon")
                        .ruleCode("RULE_3_QUOTA_CAP_EXCEEDED").severity("ERROR").fieldName("quotaType")
                        .errorMessage("Quota OCI is not sanctioned for program BTECH-AIDS (cap=0)")
                        .suggestedFix("Configure sanctioned seats or choose an approved quota.")
                        .build(),
                UploadBatchError.builder()
                        .batchJobId(demoErrorBatch.getId()).rowNumber(5)
                        .apaarIdMasked("XXXXXXXX0116").studentName("Siddharth Joshi")
                        .ruleCode("RULE_6_DATA_INTEGRITY").severity("ERROR").fieldName("quotaType/domicileState")
                        .errorMessage("Contradictory quota flag: Indian nationality and Indian state domicile ('Gujarat') cannot be enrolled under NRI quota.")
                        .suggestedFix("Reassign to GENERAL/EWS/TFW quota or verify NRI documentation.")
                        .build()
        ));

        // Also ingest one deliberate invalid manual record so QUARANTINED status shows up immediately
        studentIngestionService.ingestManual(StudentIngestionRequest.builder()
                .institutionId(coep.getId()).programId(coepCse.getId()).academicYear("2026-27")
                .quotaType(QuotaType.NRI).rollNumber("26COEP_ERR")
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000011")).fullName("Siddharth Joshi")
                .dateOfBirth(LocalDate.of(2004, 5, 19)).gender("MALE")
                .email("sid.j@student.edu").domicileState("Gujarat").nationality("INDIAN")
                .build(), null);

        // 7. Seed 3-Year Historical Enrollment Baselines & Run Anomaly Scan
        seedBaselines(coep.getId(), 5, 6, 5);
        seedBaselines(rvce.getId(), 2, 3, 2);
        seedBaselines(psg.getId(), 2, 2, 1);
        seedBaselines(dtu.getId(), 1, 1, 1); // Current = 4 -> Z-score spike!

        anomalyDetectionService.runAnomalyScan("2026-27");

        // 8. Seed RS256 JWS Verifiable Credential & DPDP Consent for Aarav Sharma
        credentialService.issueOrGetCredential(aaravRec.getId(), null);
        GrantConsentRequest consentReq = new GrantConsentRequest();
        consentReq.setStudentRecordId(aaravRec.getId());
        consentReq.setVerifierScope("PUBLIC_QR");
        consentReq.setExpiresInDays(90);
        consentService.grantConsent(consentReq, null);

        auditLogService.record(
                null, "DEMO_SEEDER", "SYSTEM", null,
                "DEMO_DATA_SEEDED", "PLATFORM", "2026-27",
                "Seeded 4 AICTE institutions, 5 programs, 6 users, verified/pending/quarantined records, baselines, and JWS credentials"
        );

        log.info("DemoDataSeeder: Initial demo dataset seeded successfully.");
    }

    private Program createProgramWithQuotas(
            UUID instId, String code, String name, ProgramLevel level, String year,
            int intake, int gen, int tfw, int ews, int pmsss, int nri, int oci, int fn
    ) {
        Program prog = programRepository.save(Program.builder()
                .institutionId(instId)
                .programCode(code)
                .programName(name)
                .level(level)
                .academicYear(year)
                .approvedIntake(intake)
                .build());

        saveQuotaIfPositive(prog.getId(), QuotaType.GENERAL, gen);
        saveQuotaIfPositive(prog.getId(), QuotaType.TFW, tfw);
        saveQuotaIfPositive(prog.getId(), QuotaType.EWS, ews);
        saveQuotaIfPositive(prog.getId(), QuotaType.PMSSS, pmsss);
        saveQuotaIfPositive(prog.getId(), QuotaType.NRI, nri);
        saveQuotaIfPositive(prog.getId(), QuotaType.OCI, oci);
        saveQuotaIfPositive(prog.getId(), QuotaType.FN, fn);
        return prog;
    }

    private void saveQuotaIfPositive(UUID programId, QuotaType type, int seats) {
        if (seats > 0) {
            programQuotaRepository.save(ProgramQuota.builder()
                    .programId(programId)
                    .quotaType(type)
                    .sanctionedSeats(seats)
                    .filledSeats(0)
                    .build());
        }
    }

    private User seedUserIfAbsent(
            String fullName, String email, String rawPassword, String phone,
            Role role, UUID institutionId, String apaarId, String orgName, boolean mfaEnabled
    ) {
        String normEmail = email.trim().toLowerCase(Locale.ROOT);
        String emailBlind = blindIndexService.computeEmailIndex(normEmail);
        return userRepository.findByEmailBlindIndex(emailBlind).orElseGet(() -> userRepository.save(User.builder()
                .fullName(fullName)
                .email(normEmail)
                .emailBlindIndex(emailBlind)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .phone(phone)
                .phoneBlindIndex(blindIndexService.computePhoneIndex(phone))
                .role(role)
                .institutionId(institutionId)
                .apaarId(apaarId)
                .apaarIdBlindIndex(blindIndexService.computeApaarIndex(apaarId))
                .organizationName(orgName)
                .mfaEnabled(mfaEnabled)
                .mfaSecret(mfaEnabled ? UUID.randomUUID().toString() : null)
                .active(true)
                .build()));
    }

    private void seedBaselines(UUID institutionId, int y1, int y2, int y3) {
        baselineRepository.save(HistoricalEnrollmentBaseline.builder()
                .institutionId(institutionId).academicYear("2023-24").verifiedEnrollments(y1).build());
        baselineRepository.save(HistoricalEnrollmentBaseline.builder()
                .institutionId(institutionId).academicYear("2024-25").verifiedEnrollments(y2).build());
        baselineRepository.save(HistoricalEnrollmentBaseline.builder()
                .institutionId(institutionId).academicYear("2025-26").verifiedEnrollments(y3).build());
    }
}
