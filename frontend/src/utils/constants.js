/**
 * Shared application route paths.
 */
export const ROUTES = {
  HOME: '/',
  LOGIN: '/login',
  VERIFY: '/verify',
  WORKSPACE: '/workspace',
  INSTITUTIONS: '/institutions',
  STUDENTS_INGESTION: '/students-ingestion',
  STUDENT_PORTAL: '/student-portal',
  INSTITUTION_ANALYTICS: '/institution-analytics',
  BUREAU_ANALYTICS: '/bureau-analytics',
  AUDIT_TRAIL: '/audit-trail',
  SECURITY_PROFILE: '/security-profile',
};

/**
 * Default pagination settings for table views.
 */
export const PAGINATION = {
  DEFAULT_PAGE: 0,
  AUDIT_PAGE_SIZE: 15,
};

/**
 * Default academic year used across analytics and ingestion forms.
 */
export const DEFAULT_ACADEMIC_YEAR = '2026-27';

/**
 * Human-readable labels for RBAC user roles.
 */
export const ROLE_LABELS = {
  SUPER_ADMIN: 'AICTE Regulation Bureau',
  COLLEGE_ADMINISTRATION: 'Institution Nodal Officer',
  STUDENT: 'Enrolled Student',
  EXTERNAL_VERIFIER: 'External Verifier',
};

/**
 * Backend enrollment status enum values.
 */
export const ENROLLMENT_STATUS = {
  VERIFIED: 'VERIFIED',
  PENDING_INSTITUTION_APPROVAL: 'PENDING_INSTITUTION_APPROVAL',
  QUARANTINED: 'QUARANTINED',
};

/**
 * Display labels for student enrollment statuses.
 */
export const ENROLLMENT_STATUS_LABELS = {
  VERIFIED: 'Verified',
  PENDING_INSTITUTION_APPROVAL: 'Pending Institution Approval',
  QUARANTINED: 'Quarantined',
};

/**
 * Display labels for batch job statuses.
 */
export const BATCH_STATUS_LABELS = {
  COMPLETED: 'Completed',
  PROCESSING: 'Processing',
  FAILED: 'Failed',
};

/**
 * Display labels for DPDP consent states.
 */
export const CONSENT_STATUS_LABELS = {
  ACTIVE: 'ACTIVE',
  REVOKED: 'REVOKED',
};

/**
 * Supported AICTE seat quota categories.
 */
export const QUOTA_TYPES = ['GENERAL', 'TFW', 'EWS', 'PMSSS', 'NRI', 'OCI', 'FN'];

/**
 * Supported gender options for student records.
 */
export const GENDER_OPTIONS = ['MALE', 'FEMALE', 'OTHER'];

/**
 * Display labels for disclosed verification attributes.
 */
export const VERIFICATION_ATTRIBUTE_LABELS = {
  apaarId: 'APAAR ID',
  rollNumber: 'Roll Number',
  fullName: 'Full Name',
  institutionName: 'Institution',
  aictePermanentId: 'AICTE Permanent ID',
  programCode: 'Program Code',
  programName: 'Program Name',
  academicYear: 'Academic Year',
  quotaType: 'Quota Category',
  enrollmentStatus: 'Enrollment Status',
};
