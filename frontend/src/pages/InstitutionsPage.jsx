import { useEffect, useState } from 'react';
import {
  Building2,
  RefreshCw,
  Search,
  Plus,
  CheckCircle2,
  AlertCircle,
  UploadCloud,
  DownloadCloud,
  GraduationCap,
} from 'lucide-react';
import { institutionApi } from '../api/institutionApi';
import { useAuth } from '../context/AuthContext';
import EmptyState from '../components/EmptyState';
import LoadingSkeleton from '../components/LoadingSkeleton';
import { DEFAULT_ACADEMIC_YEAR } from '../utils/constants';

/**
 * Manages AICTE institutions, approved programs, seat quotas,
 * AICTE portal synchronization, and APAAR/ABC registry lookups.
 */
export default function InstitutionsPage() {
  const { user } = useAuth();
  const isSuperAdmin = user?.role === 'SUPER_ADMIN';

  const [institutions, setInstitutions] = useState([]);
  const [selectedInstId, setSelectedInstId] = useState('');
  const [programs, setPrograms] = useState([]);
  const [syncResult, setSyncResult] = useState(null);
  const [apaarInput, setApaarInput] = useState('100000000016');
  const [apaarResult, setApaarResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [loadingPrograms, setLoadingPrograms] = useState(false);

  const [showNewInst, setShowNewInst] = useState(false);
  const [instForm, setInstForm] = useState({
    aictePermanentId: '',
    name: '',
    state: '',
    district: '',
    universityName: '',
    institutionType: 'PRIVATE_UNAIDED',
  });

  const [showNewProg, setShowNewProg] = useState(false);
  const [progForm, setProgForm] = useState({
    programCode: '',
    programName: '',
    level: 'UG',
    academicYear: DEFAULT_ACADEMIC_YEAR,
    approvedIntake: 60,
    generalSeats: 54,
    ewsSeats: 6,
    tfwSeats: 3,
    pmsssSeats: 2,
    nriSeats: 2,
  });

  const loadInstitutions = async () => {
    setLoading(true);
    try {
      const response = await institutionApi.listInstitutions();
      const list = response.data || [];
      setInstitutions(list);
      const preferred =
        user?.role === 'COLLEGE_ADMINISTRATION' && user?.institutionId
          ? user.institutionId
          : list[0]?.id || '';
      setSelectedInstId(preferred);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to load institutions');
    } finally {
      setLoading(false);
    }
  };

  const loadPrograms = async (instId) => {
    if (!instId) return;
    setLoadingPrograms(true);
    try {
      const response = await institutionApi.listPrograms(instId);
      setPrograms(response.data || []);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to load programs');
    } finally {
      setLoadingPrograms(false);
    }
  };

  useEffect(() => {
    loadInstitutions();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (selectedInstId) loadPrograms(selectedInstId);
  }, [selectedInstId]);

  const handleAictePull = async () => {
    setError('');
    try {
      const response = await institutionApi.pullFromAicte(DEFAULT_ACADEMIC_YEAR);
      setSyncResult(response.data);
      await loadInstitutions();
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'AICTE pull failed');
    }
  };

  const handleAictePush = async () => {
    if (!selectedInstId) return;
    setError('');
    try {
      const response = await institutionApi.pushToAicte(selectedInstId, DEFAULT_ACADEMIC_YEAR);
      setSyncResult(response.data);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'AICTE push failed');
    }
  };

  const handleApaarLookup = async (event) => {
    event.preventDefault();
    setError('');
    setApaarResult(null);
    try {
      const response = await institutionApi.lookupApaar(apaarInput);
      setApaarResult(response.data);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'APAAR lookup failed');
    }
  };

  const handleCreateInstitution = async (event) => {
    event.preventDefault();
    setError('');
    try {
      const response = await institutionApi.createInstitution(instForm);
      setShowNewInst(false);
      setInstForm({
        aictePermanentId: '',
        name: '',
        state: '',
        district: '',
        universityName: '',
        institutionType: 'PRIVATE_UNAIDED',
      });
      await loadInstitutions();
      setSelectedInstId(response.data.id);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to create institution');
    }
  };

  const handleCreateProgram = async (event) => {
    event.preventDefault();
    setError('');
    try {
      const quotas = [
        { quotaType: 'GENERAL', sanctionedSeats: Number(progForm.generalSeats) },
        { quotaType: 'EWS', sanctionedSeats: Number(progForm.ewsSeats) },
        { quotaType: 'TFW', sanctionedSeats: Number(progForm.tfwSeats) },
        { quotaType: 'PMSSS', sanctionedSeats: Number(progForm.pmsssSeats) },
        { quotaType: 'NRI', sanctionedSeats: Number(progForm.nriSeats) },
      ].filter((quota) => quota.sanctionedSeats > 0);

      await institutionApi.createProgram(selectedInstId, {
        programCode: progForm.programCode,
        programName: progForm.programName,
        level: progForm.level,
        academicYear: progForm.academicYear,
        approvedIntake: Number(progForm.approvedIntake),
        quotas,
      });
      setShowNewProg(false);
      await loadPrograms(selectedInstId);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to create program');
    }
  };

  const selectedInst = institutions.find((institution) => institution.id === selectedInstId);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold text-white">
            AICTE Institutions, Programs & External Adapters
          </h1>
          <p className="text-sm text-slate-400">
            Manage approved intakes, General/TFW/EWS/PMSSS/NRI/OCI/FN quotas, AICTE Portal sync, and APAAR registry lookup.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          {isSuperAdmin && (
            <>
              <button
                type="button"
                onClick={handleAictePull}
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600/90 px-3.5 py-2 text-xs font-semibold text-white ring-1 ring-white/20 transition hover:bg-blue-500"
              >
                <DownloadCloud className="h-4 w-4" />
                Pull AICTE Portal Sync
              </button>
              <button
                type="button"
                onClick={() => setShowNewInst(!showNewInst)}
                className="inline-flex items-center gap-1.5 rounded-lg bg-aicte-blue px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-blue-600"
              >
                <Plus className="h-4 w-4" />
                Add Institution
              </button>
            </>
          )}
          {selectedInstId && (
            <button
              type="button"
              onClick={handleAictePush}
              className="inline-flex items-center gap-1.5 rounded-lg border border-white/15 bg-white/10 px-3.5 py-2 text-xs font-semibold text-slate-200 transition hover:bg-white/15 hover:text-white"
            >
              <UploadCloud className="h-4 w-4" />
              Push Summary to AICTE
            </button>
          )}
        </div>
      </div>

      {error && (
        <div className="flex items-center gap-2 rounded-lg bg-red-500/15 p-3 text-xs text-red-200 ring-1 ring-red-400/30">
          <AlertCircle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {syncResult && (
        <div className="rounded-xl bg-emerald-500/15 p-4 text-xs text-emerald-200 ring-1 ring-emerald-400/30">
          <div className="flex items-center gap-2 font-bold">
            <CheckCircle2 className="h-4 w-4 text-emerald-400" />
            <span>{syncResult.message}</span>
          </div>
          <ul className="mt-2 list-disc pl-5 space-y-0.5">
            {(syncResult.details || []).map((d, i) => (
              <li key={i}>{d}</li>
            ))}
          </ul>
        </div>
      )}

      {showNewInst && isSuperAdmin && (
        <form onSubmit={handleCreateInstitution} className="glass-panel rounded-xl p-5">
          <h3 className="mb-3 text-sm font-bold text-white">Register New AICTE Institution</h3>
          <div className="grid gap-3 md:grid-cols-3">
            <input
              required
              placeholder="AICTE Permanent ID (e.g. 1-505005005)"
              value={instForm.aictePermanentId}
              onChange={(e) => setInstForm({ ...instForm, aictePermanentId: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <input
              required
              placeholder="Institution Name"
              value={instForm.name}
              onChange={(e) => setInstForm({ ...instForm, name: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <input
              required
              placeholder="State"
              value={instForm.state}
              onChange={(e) => setInstForm({ ...instForm, state: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <input
              required
              placeholder="District"
              value={instForm.district}
              onChange={(e) => setInstForm({ ...instForm, district: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <input
              required
              placeholder="Affiliating University"
              value={instForm.universityName}
              onChange={(e) => setInstForm({ ...instForm, universityName: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <select
              value={instForm.institutionType}
              onChange={(e) => setInstForm({ ...instForm, institutionType: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            >
              <option value="GOVERNMENT">GOVERNMENT</option>
              <option value="AIDED">AIDED</option>
              <option value="PRIVATE_UNAIDED">PRIVATE_UNAIDED</option>
            </select>
          </div>
          <div className="mt-3 flex justify-end gap-2">
            <button type="button" onClick={() => setShowNewInst(false)} className="rounded-lg px-3 py-1.5 text-xs text-slate-300 hover:text-white">
              Cancel
            </button>
            <button type="submit" className="rounded-lg bg-aicte-blue px-4 py-1.5 text-xs font-semibold text-white hover:bg-blue-600">
              Save Institution
            </button>
          </div>
        </form>
      )}

      <div className="grid gap-6 lg:grid-cols-3">
        {/* Institution Selector + APAAR Adapter Tester */}
        <div className="space-y-4">
          <div className="glass-card rounded-xl p-4">
            <div className="mb-3 flex items-center justify-between">
              <h2 className="flex items-center gap-2 text-sm font-bold text-white">
                <Building2 className="h-4 w-4 text-blue-400" />
                Institutions ({institutions.length})
              </h2>
              <button type="button" onClick={loadInstitutions} aria-label="Refresh institutions" className="text-slate-400 hover:text-white">
                <RefreshCw className="h-3.5 w-3.5" />
              </button>
            </div>
            {loading ? (
              <LoadingSkeleton variant="cards" count={3} className="md:grid-cols-1" />
            ) : institutions.length === 0 ? (
              <EmptyState
                icon={Building2}
                title="No institutions found"
                subtitle="Register an AICTE institution or pull the latest portal sync to get started."
              />
            ) : (
              <div className="space-y-2">
                {institutions.map((inst) => (
                  <button
                    key={inst.id}
                    type="button"
                    disabled={user?.role === 'COLLEGE_ADMINISTRATION' && inst.id !== user.institutionId}
                    onClick={() => setSelectedInstId(inst.id)}
                    className={`w-full rounded-lg border p-3 text-left transition ${
                      selectedInstId === inst.id
                        ? 'border-blue-400/50 bg-blue-500/15 ring-1 ring-blue-400/30'
                        : 'border-white/10 bg-white/[0.03] hover:bg-white/[0.07]'
                    } disabled:opacity-50`}
                  >
                    <p className="text-xs font-bold text-white">{inst.name}</p>
                    <p className="mt-0.5 text-[11px] text-slate-400">
                      {inst.aictePermanentId} • {inst.state}
                    </p>
                  </button>
                ))}
              </div>
            )}
          </div>

          <div className="glass-card rounded-xl p-4">
            <h3 className="text-sm font-bold text-white">APAAR / ABC Registry Adapter Test</h3>
            <p className="mt-0.5 text-xs text-slate-400">
              12-digit Luhn checksum + synthetic registry verification (e.g. 100000000016)
            </p>
            <form onSubmit={handleApaarLookup} className="mt-3 flex gap-2">
              <input
                type="text"
                maxLength={12}
                value={apaarInput}
                onChange={(e) => setApaarInput(e.target.value)}
                placeholder="12-digit APAAR ID"
                className="glass-input flex-1 rounded-lg px-3 py-1.5 font-mono text-xs"
              />
              <button
                type="submit"
                className="inline-flex items-center gap-1 rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-blue-500"
              >
                <Search className="h-3.5 w-3.5" />
                Lookup
              </button>
            </form>
            {apaarResult && (
              <div className="mt-3 rounded-lg border border-white/10 bg-white/[0.04] p-3 text-xs">
                <p className="font-bold text-white">{apaarResult.fullName}</p>
                <p className="text-slate-300">
                  DOB: {apaarResult.dateOfBirth} • Gender: {apaarResult.gender}
                </p>
                <p className="text-slate-300">
                  Domicile: {apaarResult.domicileState} • Status:{' '}
                  <span className="font-semibold text-emerald-300">{apaarResult.status}</span>
                </p>
              </div>
            )}
          </div>
        </div>

        {/* Programs & Quotas */}
        <div className="lg:col-span-2 space-y-4">
          <div className="glass-card rounded-xl p-5">
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-white/10 pb-3">
              <div>
                <h2 className="text-base font-bold text-white">
                  {selectedInst ? selectedInst.name : 'Select an Institution'}
                </h2>
                {selectedInst && (
                  <p className="text-xs text-slate-400">
                    AICTE ID: {selectedInst.aictePermanentId} • {selectedInst.universityName} • {selectedInst.district}, {selectedInst.state}
                  </p>
                )}
              </div>
              {selectedInst && (
                <button
                  type="button"
                  onClick={() => setShowNewProg(!showNewProg)}
                  className="inline-flex items-center gap-1 rounded-lg bg-aicte-blue px-3 py-1.5 text-xs font-semibold text-white hover:bg-blue-600"
                >
                  <Plus className="h-3.5 w-3.5" />
                  Add Program
                </button>
              )}
            </div>

            {showNewProg && (
              <form onSubmit={handleCreateProgram} className="my-4 rounded-xl bg-white/[0.04] p-4 ring-1 ring-white/10">
                <h4 className="mb-3 text-xs font-bold uppercase text-slate-300">New Approved Program & Quotas</h4>
                <div className="grid gap-2.5 md:grid-cols-4">
                  <input
                    required
                    placeholder="Code (e.g. BTECH-ECE)"
                    value={progForm.programCode}
                    onChange={(e) => setProgForm({ ...progForm, programCode: e.target.value })}
                    className="glass-input rounded px-2.5 py-1.5 text-xs"
                  />
                  <input
                    required
                    placeholder="Program Name"
                    value={progForm.programName}
                    onChange={(e) => setProgForm({ ...progForm, programName: e.target.value })}
                    className="glass-input md:col-span-2 rounded px-2.5 py-1.5 text-xs"
                  />
                  <select
                    value={progForm.level}
                    onChange={(e) => setProgForm({ ...progForm, level: e.target.value })}
                    className="glass-input rounded px-2.5 py-1.5 text-xs"
                  >
                    <option value="UG">UG</option>
                    <option value="PG">PG</option>
                    <option value="DIPLOMA">DIPLOMA</option>
                  </select>
                  <input
                    required
                    placeholder="Academic Year"
                    value={progForm.academicYear}
                    onChange={(e) => setProgForm({ ...progForm, academicYear: e.target.value })}
                    className="glass-input rounded px-2.5 py-1.5 text-xs"
                  />
                  <input
                    type="number"
                    placeholder="Approved Intake"
                    value={progForm.approvedIntake}
                    onChange={(e) => setProgForm({ ...progForm, approvedIntake: e.target.value })}
                    className="glass-input rounded px-2.5 py-1.5 text-xs"
                  />
                  <input
                    type="number"
                    placeholder="GENERAL Seats"
                    value={progForm.generalSeats}
                    onChange={(e) => setProgForm({ ...progForm, generalSeats: e.target.value })}
                    className="glass-input rounded px-2.5 py-1.5 text-xs"
                  />
                  <input
                    type="number"
                    placeholder="TFW Seats"
                    value={progForm.tfwSeats}
                    onChange={(e) => setProgForm({ ...progForm, tfwSeats: e.target.value })}
                    className="glass-input rounded px-2.5 py-1.5 text-xs"
                  />
                </div>
                <div className="mt-3 flex justify-end gap-2">
                  <button type="button" onClick={() => setShowNewProg(false)} className="text-xs text-slate-300 hover:text-white">
                    Cancel
                  </button>
                  <button type="submit" className="rounded bg-aicte-emerald px-3 py-1.5 text-xs font-semibold text-white hover:bg-emerald-600">
                    Create Program
                  </button>
                </div>
              </form>
            )}

            <div className="mt-4 space-y-4">
              {loadingPrograms ? (
                <LoadingSkeleton variant="cards" count={2} className="md:grid-cols-1" />
              ) : programs.length === 0 ? (
                <EmptyState
                  icon={GraduationCap}
                  title="No programs configured yet"
                  subtitle="Add an approved UG, PG, or Diploma program with seat quotas for this institution."
                />
              ) : (
                programs.map((prog) => (
                  <div key={prog.id} className="rounded-xl border border-white/10 bg-white/[0.04] p-4">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div>
                        <span className="rounded bg-blue-500/20 px-2 py-0.5 font-mono text-xs font-bold text-blue-300 ring-1 ring-blue-400/30">
                          {prog.programCode}
                        </span>
                        <span className="ml-2 text-sm font-bold text-white">{prog.programName}</span>
                      </div>
                      <span className="text-xs font-semibold text-slate-300">
                        {prog.level} • {prog.academicYear} • Approved Intake: {prog.approvedIntake}
                      </span>
                    </div>

                    <div className="mt-3 overflow-x-auto">
                      <div className="grid min-w-[520px] grid-cols-4 gap-2 lg:min-w-0 lg:grid-cols-7">
                        {(prog.quotas || []).map((q) => (
                          <div key={q.id} className="rounded-lg bg-white/[0.05] p-2 text-center ring-1 ring-white/10">
                            <p className="text-[10px] font-bold uppercase text-slate-400">{q.quotaType}</p>
                            <p className="mt-0.5 text-xs font-bold text-white">
                              {q.filledSeats} / {q.sanctionedSeats}
                            </p>
                            <p className="text-[10px] text-emerald-300">{q.remainingSeats} left</p>
                          </div>
                        ))}
                      </div>
                    </div>
                  </div>
                ))
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
