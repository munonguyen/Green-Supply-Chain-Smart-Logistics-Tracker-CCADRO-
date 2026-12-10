import { useCallback, useEffect, useState } from 'react';
import { api } from '../../../../services/api';
import { useAuth } from '../../../../context/AuthContext';
import { useRemoteList, useListPage } from '../../../../hooks/usePagedList';
import { unwrap, fields, newSegment, localDate, segmentsPayload, status } from './energyModel';

export default function useEnergyWorkspace(fixedTripId = null) {
  const { user } = useAuth();
  const roleNames = [
    user?.role,
    ...(user?.roles || []).map((r) => (typeof r === 'string' ? r : r.name))
  ];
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
  const [segments, setSegments] = useState([newSegment()]);
  const [payloadTons, setPayloadTons] = useState('');
  const [estimate, setEstimate] = useState(null);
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
  const load = useCallback(
    () =>
      api
        .getEnergyOverview()
        .then((r) => {
          setOverview(unwrap(r));
        })
        .catch((e) => setError(e.message)),
    []
  );
  useEffect(() => {
    load();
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
    load();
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
    run(async () => {
      const source = vehicles.items.find((v) => v.id === vehicleId);
      const existing = profileList.items.find((p) => p.vehicle_id === vehicleId);
      if (!source) throw new Error('Chọn xe trong trang danh sách đang hiển thị.');
      await api.saveEnergyProfile(vehicleId, {
        parameters: {
          fuelType: String(source.fuelType).toUpperCase(),
          ...Object.fromEntries(fields.map(([key]) => [key, Number(parameters[key])]))
        },
        evidenceReference: evidence,
        expectedRevision: existing?.revision ?? -1
      });
      setNotice(
        'Đã lưu phiên bản hồ sơ mới. Kết quả kiểm chứng của phiên bản cũ không tự áp dụng.'
      );
      refresh();
    });
  };
  const calculate = (e) => {
    e.preventDefault();
    run(async () => {
      if (!selected) throw new Error('Cần khai báo hồ sơ xe trước.');
      setEstimate(
        unwrap(
          await api.estimateEnergy({
            profileId: selected.id,
            payloadKg: Number(payloadTons) * 1000,
            segments: segmentsPayload(segments)
          })
        )
      );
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
    run(async () => {
      if (!selected || !observedTrip) throw new Error('Chọn chuyến hoàn tất và đúng hồ sơ xe.');
      await api.submitEnergyObservation({
        tripId: observedTrip,
        profileId: selected.id,
        measuredFrom: new Date(measurement.from).toISOString(),
        measuredTo: new Date(measurement.to).toISOString(),
        method: measurement.method,
        counterOrTankStart: Number(measurement.start),
        counterOrTankEnd: Number(measurement.end),
        refueledLiters: Number(measurement.refueled),
        removedLiters: Number(measurement.removed),
        actualPayloadKg:
          measurement.actualPayloadKg === '' ? null : Number(measurement.actualPayloadKg),
        payloadEvidenceReference: measurement.payloadEvidenceReference,
        auxiliaryCounterStart: measurement.auxStart === '' ? null : Number(measurement.auxStart),
        auxiliaryCounterEnd: measurement.auxEnd === '' ? null : Number(measurement.auxEnd),
        segments: segmentsPayload(segments),
        evidenceReference: measurement.reference
      });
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
