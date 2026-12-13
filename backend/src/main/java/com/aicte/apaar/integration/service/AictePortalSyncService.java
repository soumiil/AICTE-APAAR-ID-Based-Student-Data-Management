package com.aicte.apaar.integration.service;

import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.integration.dto.AicteSyncResponse;

import java.util.UUID;

/**
 * Port interface for bi-directional synchronization with the AICTE Approval & Enrollment Portal.
 */
public interface AictePortalSyncService {

    AicteSyncResponse pullApprovedInstitutionsAndIntakes(String academicYear, UserPrincipal actor);

    AicteSyncResponse pushEnrollmentSummary(UUID institutionId, String academicYear, UserPrincipal actor);
}
