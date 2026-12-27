package com.aicte.apaar.verification.service;

import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.common.exception.ResourceNotFoundException;
import com.aicte.apaar.common.exception.UnauthorizedException;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.entity.Program;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.StudentRecord;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.verification.dto.CredentialResponse;
import com.aicte.apaar.verification.entity.StudentConsent;
import com.aicte.apaar.verification.entity.VerifiableCredential;
import com.aicte.apaar.verification.repository.StudentConsentRepository;
import com.aicte.apaar.verification.repository.VerifiableCredentialRepository;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CredentialService {

    private final VerifiableCredentialRepository credentialRepository;
    private final StudentConsentRepository consentRepository;
    private final StudentRecordRepository studentRecordRepository;
    private final InstitutionRepository institutionRepository;
    private final ProgramRepository programRepository;
    private final RsaKeyProvider rsaKeyProvider;
    private final VerificationCache verificationCache;
    private final AuditLogService auditLogService;

    @Transactional
    public CredentialResponse issueOrGetCredential(UUID studentRecordId, UserPrincipal actor) {
        StudentRecord record = authorizeStudentOrAdmin(studentRecordId, actor);
        if (record.getEnrollmentStatus() != EnrollmentStatus.VERIFIED) {
            throw new BadRequestException("Verifiable credentials can only be issued for VERIFIED students");
        }

        Optional<VerifiableCredential> existingOpt = credentialRepository
                .findFirstByStudentRecordIdAndRevokedFalseOrderByIssuedAtDesc(studentRecordId);
        if (existingOpt.isPresent() && existingOpt.get().getExpiresAt().isAfter(Instant.now())) {
            return toResponse(existingOpt.get());
        }

        Institution institution = institutionRepository.findById(record.getInstitutionId())
                .orElseThrow(() -> new ResourceNotFoundException("Institution not found"));
        Program program = programRepository.findById(record.getProgramId())
                .orElseThrow(() -> new ResourceNotFoundException("Program not found"));

        Instant now = Instant.now();
        Instant expiresAt = now.plus(365, ChronoUnit.DAYS);

        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer("https://aicte-india.org/apaar")
                    .subject(record.getApaarId())
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(expiresAt))
                    .jwtID(UUID.randomUUID().toString())
                    .claim("studentRecordId", record.getId().toString())
                    .claim("apaarId", record.getApaarId())
                    .claim("rollNumber", record.getRollNumber() != null ? record.getRollNumber() : "N/A")
                    .claim("fullName", record.getFullName())
                    .claim("institutionId", institution.getId().toString())
                    .claim("aictePermanentId", institution.getAictePermanentId())
                    .claim("institutionName", institution.getName())
                    .claim("programCode", program.getProgramCode())
                    .claim("programName", program.getProgramName())
                    .claim("academicYear", record.getAcademicYear())
                    .claim("quotaType", record.getQuotaType().name())
                    .claim("enrollmentStatus", record.getEnrollmentStatus().name())
                    .build();

            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .keyID(rsaKeyProvider.getKeyId())
                    .type(JOSEObjectType.JWT)
                    .build();

            SignedJWT signedJWT = new SignedJWT(header, claims);
            signedJWT.sign(rsaKeyProvider.getSigner());
            String jwsToken = signedJWT.serialize();
            String credentialHash = sha256Hex(jwsToken);

            VerifiableCredential saved = credentialRepository.save(VerifiableCredential.builder()
                    .studentRecordId(record.getId())
                    .apaarIdBlindIndex(record.getApaarIdBlindIndex())
                    .credentialHash(credentialHash)
                    .jwsToken(jwsToken)
                    .issuedAt(now)
                    .expiresAt(expiresAt)
                    .revoked(false)
                    .build());

            verificationCache.invalidateAll();

            auditLogService.record(
                    actor != null ? actor.getId() : null,
                    actor != null ? actor.getEmail() : "SYSTEM",
                    actor != null ? actor.getRole().name() : "SYSTEM",
                    record.getInstitutionId(),
                    "VERIFIABLE_CREDENTIAL_ISSUED",
                    "VERIFIABLE_CREDENTIAL",
                    saved.getId().toString(),
                    "Issued RS256 JWS credential hash=" + credentialHash.substring(0, 16)
            );

            return toResponse(saved);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign JWS verifiable credential", ex);
        }
    }

    /**
     * Revokes all active RS256 JWS credentials and DPDP consents tied to a student enrollment record
     * (e.g., when a student is marked TRANSFERRED, DROPPED_OUT, or REJECTED) and clears verification cache.
     */
    @Transactional
    public int revokeCredentialsForStudentRecord(UUID studentRecordId, String reason, UserPrincipal actor) {
        List<VerifiableCredential> activeCreds = credentialRepository.findByStudentRecordIdAndRevokedFalse(studentRecordId);
        for (VerifiableCredential vc : activeCreds) {
            vc.setRevoked(true);
        }
        if (!activeCreds.isEmpty()) {
            credentialRepository.saveAll(activeCreds);
        }

        List<StudentConsent> activeConsents = consentRepository.findByStudentRecordIdAndActiveTrueOrderByGrantedAtDesc(studentRecordId);
        Instant now = Instant.now();
        for (StudentConsent consent : activeConsents) {
            consent.setActive(false);
            consent.setRevokedAt(now);
        }
        if (!activeConsents.isEmpty()) {
            consentRepository.saveAll(activeConsents);
        }

        verificationCache.invalidateAll();

        if (!activeCreds.isEmpty() || !activeConsents.isEmpty()) {
            UUID instId = studentRecordRepository.findById(studentRecordId)
                    .map(StudentRecord::getInstitutionId)
                    .orElse(actor != null ? actor.getInstitutionId() : null);
            auditLogService.record(
                    actor != null ? actor.getId() : null,
                    actor != null ? actor.getEmail() : "SYSTEM",
                    actor != null ? actor.getRole().name() : "SYSTEM",
                    instId,
                    "VERIFIABLE_CREDENTIAL_REVOKED",
                    "STUDENT_RECORD",
                    studentRecordId.toString(),
                    String.format("Revoked %d JWS credential(s) and %d DPDP consent(s): %s",
                            activeCreds.size(), activeConsents.size(),
                            (reason != null && !reason.isBlank()) ? reason : "Enrollment lifecycle change")
            );
        }

        return activeCreds.size();
    }

    @Transactional
    public byte[] generateQrCodePng(UUID studentRecordId, UserPrincipal actor) {
        CredentialResponse cred = issueOrGetCredential(studentRecordId, actor);
        return renderQrPng(cred.getQrPayload(), 260, 260);
    }

    @Transactional
    public byte[] generateCertificatePdf(UUID studentRecordId, UserPrincipal actor) {
        StudentRecord record = authorizeStudentOrAdmin(studentRecordId, actor);
        CredentialResponse cred = issueOrGetCredential(studentRecordId, actor);

        Institution institution = institutionRepository.findById(record.getInstitutionId())
                .orElseThrow(() -> new ResourceNotFoundException("Institution not found"));
        Program program = programRepository.findById(record.getProgramId())
                .orElseThrow(() -> new ResourceNotFoundException("Program not found"));

        byte[] qrBytes = renderQrPng(cred.getQrPayload(), 160, 160);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 42, 42, 48, 42);
            PdfWriter.getInstance(document, out);
            document.open();

            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(15, 41, 74));
            Font subHeaderFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, new Color(234, 88, 12));
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new Color(51, 65, 85));
            Font valueFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.BLACK);
            Font smallMono = FontFactory.getFont(FontFactory.COURIER, 8, new Color(71, 85, 105));

            Paragraph title = new Paragraph("ALL INDIA COUNCIL FOR TECHNICAL EDUCATION (AICTE)", headerFont);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);

            Paragraph sub = new Paragraph("APAAR ID-LINKED VERIFIED ENROLLMENT CERTIFICATE", subHeaderFont);
            sub.setAlignment(Element.ALIGN_CENTER);
            sub.setSpacingBefore(4);
            sub.setSpacingAfter(18);
            document.add(sub);

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{36f, 64f});

            addRow(table, "Student Full Name", record.getFullName(), labelFont, valueFont);
            addRow(table, "APAAR ID (12-Digit)", record.getApaarId(), labelFont, valueFont);
            addRow(table, "Institutional Roll / Reg. No.",
                    record.getRollNumber() != null ? record.getRollNumber() : "PENDING_ROLL", labelFont, valueFont);
            addRow(table, "AICTE Institution",
                    institution.getName() + " (" + institution.getAictePermanentId() + ")", labelFont, valueFont);
            addRow(table, "Affiliating University", institution.getUniversityName(), labelFont, valueFont);
            addRow(table, "Approved Program",
                    program.getProgramCode() + " - " + program.getProgramName() + " (" + program.getLevel() + ")",
                    labelFont, valueFont);
            addRow(table, "Academic Year & Quota",
                    record.getAcademicYear() + " | " + record.getQuotaType().name(), labelFont, valueFont);
            addRow(table, "Verification Status", record.getEnrollmentStatus().name(), labelFont, valueFont);
            addRow(table, "Credential Hash (SHA-256)", cred.getCredentialHash(), labelFont, smallMono);

            document.add(table);

            Image qrImage = Image.getInstance(qrBytes);
            qrImage.setAlignment(Element.ALIGN_CENTER);
            qrImage.setSpacingBefore(20);
            document.add(qrImage);

            Paragraph qrNote = new Paragraph(
                    "Scan QR or verify at /api/v1/verify/" + cred.getCredentialHash()
                            + "\nCryptographically signed with RS256 JWS (Nimbus JOSE+JWT) • DPDP Consent Controlled",
                    smallMono
            );
            qrNote.setAlignment(Element.ALIGN_CENTER);
            qrNote.setSpacingBefore(6);
            document.add(qrNote);

            document.close();

            auditLogService.record(
                    actor != null ? actor.getId() : null,
                    actor != null ? actor.getEmail() : "SYSTEM",
                    actor != null ? actor.getRole().name() : "SYSTEM",
                    record.getInstitutionId(),
                    "ENROLLMENT_CERTIFICATE_PDF_GENERATED",
                    "STUDENT_RECORD",
                    record.getId().toString(),
                    "Generated OpenPDF certificate embedding APAAR ID and Roll Number"
            );

            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate OpenPDF enrollment certificate", ex);
        }
    }

    private void addRow(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, labelFont));
        c1.setBackgroundColor(new Color(241, 245, 249));
        c1.setPadding(7);
        table.addCell(c1);

        PdfPCell c2 = new PdfPCell(new Phrase(value != null ? value : "", valueFont));
        c2.setPadding(7);
        table.addCell(c2);
    }

    private byte[] renderQrPng(String content, int width, int height) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate ZXing QR code", ex);
        }
    }

    private StudentRecord authorizeStudentOrAdmin(UUID studentRecordId, UserPrincipal actor) {
        StudentRecord record = studentRecordRepository.findById(studentRecordId)
                .orElseThrow(() -> new ResourceNotFoundException("Student record not found: " + studentRecordId));
        if (actor == null || actor.getRole() == Role.SUPER_ADMIN) {
            return record;
        }
        if (actor.getRole() == Role.COLLEGE_ADMINISTRATION) {
            if (!record.getInstitutionId().equals(actor.getInstitutionId())) {
                throw new UnauthorizedException("Cannot access student record outside your institution");
            }
            return record;
        }
        if (actor.getRole() == Role.STUDENT) {
            boolean ownsByUser = actor.getId().equals(record.getSubmittedByUserId());
            boolean ownsByApaar = actor.getApaarId() != null
                    && actor.getApaarId().trim().equals(record.getApaarId().trim());
            if (!ownsByUser && !ownsByApaar) {
                throw new UnauthorizedException("Cannot access another student's credential");
            }
            return record;
        }
        throw new UnauthorizedException("Role not permitted to issue or download student credentials");
    }

    private CredentialResponse toResponse(VerifiableCredential vc) {
        return CredentialResponse.builder()
                .id(vc.getId())
                .studentRecordId(vc.getStudentRecordId())
                .credentialHash(vc.getCredentialHash())
                .jwsToken(vc.getJwsToken())
                .qrPayload("AICTE-APAAR|HASH:" + vc.getCredentialHash())
                .issuedAt(vc.getIssuedAt())
                .expiresAt(vc.getExpiresAt())
                .revoked(vc.isRevoked())
                .build();
    }

    private static String sha256Hex(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
    }
}
