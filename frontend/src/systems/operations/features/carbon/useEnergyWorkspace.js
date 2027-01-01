import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../../../../services/api';
import { useAuth } from '../../../../context/AuthContext';
import { useRemoteList, useListPage } from '../../../../hooks/usePagedList';
import {
  unwrap,
  newSegment,
  localDate,
  status,
  createScenarioRequest,
  createProfileRequest,
  createObservationRequest
} from './energyModel';

export default function useEnergyWorkspace(fixedTripId = null) {
  const { user } = useAuth();
  const roleNames = [
    user?.role,
    ...(user?.roles || []).map((r) => (typeof r === 'string' ? r : r.name))
  ];
  const canSubmit = roleNames.some((role) =>
    ['ADMIN', 'OPERATOR', 'DISPATCHER', 'DRIVER'].includes(role)
  );
  const canAudit = roleNames.some((r) => ['ADMIN', 'ESG_AUDITOR'].includes(r));
  const [tab, setTab] = useState(fixedTripId ? 'measurements' : 'overview');
  const [overview, setOverview] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const profileRemote = useRemoteList('energyProfiles', {});
  const profileList = useListPage(profileRemote.items, profileRemote, []);
  const observationRemote = useRemoteList('energyObservations', { tripId: fixedTripId });
  const observations = useListPage(observationRemote.items, observationRemote, [fixedTripId]);
  const vehicleRemote = useRemoteList('vehicles', {}, { enabled: tab === 'profiles' });
  const vehicles = useListPage(vehicleRemote.items, vehicleRemote, []);
  const tripRemote = useRemoteList(
    'trips',
    { status: 'COMPLETED' },
    { enabled: tab === 'measurements' }
  );
  const trips = useListPage(tripRemote.items, tripRemote, []);
  const [selectedProfile, setSelectedProfile] = useState('');
  const selected = profileList.items.find((p) => p.id === selectedProfile) || profileList.items[0];
  const [vehicleId, setVehicleId] = useState('');
  const [parameters, setParameters] = useState({});
  const [evidence, setEvidence] = useState('');
  const [scenarioSegments, setScenarioSegments] = useState([newSegment()]);
  const [observationSegments, setObservationSegments] = useState([newSegment()]);
  const segments = tab === 'measurements' ? observationSegments : scenarioSegments;
  const setSegments = tab === 'measurements' ? setObservationSegments : setScenarioSegments;
  const [payloadTons, setPayloadTons] = useState('');
  const [estimateResult, setEstimateResult] = useState(null);
  const scenarioKey = JSON.stringify([selected?.id, payloadTons, scenarioSegments]);
  const estimate = estimateResult?.inputKey === scenarioKey ? estimateResult.data : null;
  const setEstimate = (data) =>
    setEstimateResult(data == null ? null : { inputKey: scenarioKey, data });
  const [observedTrip, setObservedTrip] = useState(fixedTripId || '');
  const [measurement, setMeasurement] = useState({
    method: 'CAN_CONSUMED_COUNTER',
    start: '',
    end: '',
    refueled: '0',
    removed: '0',
    from: '',
    to: '',
    auxStart: '',
    auxEnd: '',
    actualPayloadKg: '',
    payloadEvidenceReference: '',
    reference: ''
  });
  const [review, setReview] = useState(null);
  const [reviewReference, setReviewReference] = useState('');
  const overviewRequest = useRef(null);
  const load = useCallback(async () => {
    overviewRequest.current?.abort();
    const request = new AbortController();
    overviewRequest.current = request;
    try {
      const response = await api.getEnergyOverview({ signal: request.signal });
      if (!request.signal.aborted) {
        setOverview(unwrap(response));
        setError('');
      }
    } catch (error) {
      if (!request.signal.aborted) {
        setOverview(null);
        setError(error.message);
      }
    }
  }, []);
  useEffect(() => {
    void load();
    return () => overviewRequest.current?.abort();
  }, [load]);
  const run = async (action) => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await action();
    } catch (e) {
      setError(e.message || 'Không hoàn tất yêu cầu.');
    } finally {
      setBusy(false);
    }
  };
  const refresh = () => {
    void load();
    profileRemote.reload();
    observationRemote.reload();
  };
  const chooseVehicle = (id) => {
    setVehicleId(id);
    const saved = profileList.items.find((p) => p.vehicle_id === id);
    setParameters(saved?.parameters || {});
    setEvidence('');
  };
  const saveProfile = (e) => {
    e.preventDefault();
    void run(async () => {
      const source = vehicles.items.find((v) => v.id === vehicleId);
      const existing = profileList.items.find((p) => p.vehicle_id === vehicleId);
      if (!source) throw new Error('Chọn xe trong trang danh sách đang hiển thị.');
      await api.saveEnergyProfile(
        vehicleId,
        createProfileRequest(source, parameters, evidence, existing?.revision ?? -1)
      );
      setNotice(
        'Đã lưu phiên bản hồ sơ mới. Kết quả kiểm chứng của phiên bản cũ không tự áp dụng.'
      );
      refresh();
    });
  };
  const calculate = (e) => {
    e.preventDefault();
    void run(async () => {
      if (!selected) throw new Error('Cần khai báo hồ sơ xe trước.');
      const response = await api.estimateEnergy(
        createScenarioRequest(selected.id, payloadTons, scenarioSegments)
      );
      setEstimate(unwrap(response));
    });
  };
  const chooseTrip = (id) => {
    setObservedTrip(id);
    const t = trips.items.find((x) => x.id === id);
    setMeasurement((m) => ({ ...m, from: localDate(t?.startTime), to: localDate(t?.endTime) }));
    const p = profileList.items.find((x) => x.vehicle_id === t?.vehicleId);
    if (p) setSelectedProfile(p.id);
  };
  const submit = (e) => {
    e.preventDefault();
    void run(async () => {
      if (!selected || !observedTrip) throw new Error('Chọn chuyến hoàn tất và đúng hồ sơ xe.');
      await api.submitEnergyObservation(
        createObservationRequest(observedTrip, selected.id, measurement, observationSegments)
      );
      setNotice('Đã nhận phép đo. Chưa tính là số liệu được duyệt trước khi người khác thẩm định.');
      refresh();
    });
  };
  const openReview = (id) =>
    run(async () => {
      setReview(unwrap(await api.getEnergyObservation(id)));
      setReviewReference('');
    });
  const reviewSave = (approve) =>
    run(async () => {
      if (reviewReference.trim().length < 10)
        throw new Error('Ghi căn cứ đối chiếu ít nhất 10 ký tự.');
      await api.reviewEnergyObservation(review.id, { approve, evidenceReference: reviewReference });
      setReview(null);
      setNotice(
        approve
          ? 'Đã thẩm định phép đo; CO₂ TTW được tính từ nhiên liệu với hệ số có nguồn.'
          : 'Đã từ chối phép đo.'
      );
      refresh();
    });
  const validation = () =>
    run(async () => {
      if (!selected) throw new Error('Chọn hồ sơ xe trước.');
      const r = unwrap(await api.validateEnergyProfile(selected.id));
      setNotice(status[r.report?.status] || 'Đã lưu kết quả đối chiếu.');
      refresh();
    });
  const observationField = (key, value) => setMeasurement((m) => ({ ...m, [key]: value }));
  return {
    user,
    canAudit,
    canSubmit,
    tab,
    setTab,
    overview,
    error,
    notice,
    busy,
    profileRemote,
    profileList,
    observationRemote,
    observations,
    vehicles,
    trips,
    selected,
    setSelectedProfile,
    vehicleId,
    parameters,
    setParameters,
    evidence,
    setEvidence,
    segments,
    setSegments,
    payloadTons,
    setPayloadTons,
    estimate,
    setEstimate,
    observedTrip,
    measurement,
    setMeasurement,
    review,
    setReview,
    reviewReference,
    setReviewReference,
    refresh,
    chooseVehicle,
    saveProfile,
    calculate,
    chooseTrip,
    submit,
    openReview,
    reviewSave,
    validation,
    observationField,
    fixedTripId
  };
}
