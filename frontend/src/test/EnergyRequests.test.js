import { describe, it, expect } from 'vitest';
import {
  createScenarioRequest,
  createObservationRequest,
  newSegment,
  isSameActor
} from '../systems/operations/features/carbon/energyModel';
const segment = () => ({
  ...newSegment(),
  distanceKm: '40',
  movingMinutes: '60',
  idleMinutes: '30',
  offMinutes: '0'
});
describe('Energy request boundaries', () => {
  it('rejects fractional stop counts rather than silently truncating them at the API', () => {
    expect(() =>
      createScenarioRequest('p', '15', [{ ...segment(), stopStartCount: '1.5' }])
    ).toThrow(/số nguyên/);
  });
  it('preserves unknown operating features as unknown and keeps signed wind/grade', () => {
    const request = createScenarioRequest('profile', '15', [segment()]);
    expect(request.payloadKg).toBe(15000);
    expect(request.segments[0]).toMatchObject({
      distanceMeters: 40000,
      movingSeconds: 3600,
      idleEngineOnSeconds: 1800,
      gradePercent: null,
      headwindMetersPerSecond: null,
      stopStartCount: null
    });
    expect(
      createScenarioRequest('p', '0', [
        { ...segment(), gradePercent: '-4', headwindMetersPerSecond: '-8', stopStartCount: '0' }
      ]).segments[0]
    ).toMatchObject({ gradePercent: -4, headwindMetersPerSecond: -8, stopStartCount: 0 });
  });
  it('does not turn missing required values or nonfinite inputs into zero fuel features', () => {
    expect(() => createScenarioRequest('p', '', [segment()])).toThrow(/khối lượng/);
    expect(() => createScenarioRequest('p', '15', [{ ...segment(), distanceKm: '' }])).toThrow(
      /quãng đường/
    );
    expect(() =>
      createScenarioRequest('p', '15', [{ ...segment(), gradePercent: 'Infinity' }])
    ).toThrow(/hữu hạn/);
  });
  it('keeps optional fuel/payload unknown while retaining measured zero and timezone offsets', () => {
    const measurement = {
      from: '2026-12-01T08:00:00+07:00',
      to: '2026-12-01T09:30:00+07:00',
      method: 'CAN_CONSUMED_COUNTER',
      start: '100',
      end: '112',
      refueled: '0',
      removed: '0',
      actualPayloadKg: '',
      auxStart: '0',
      auxEnd: '0',
      reference: 'Meter evidence'
    };
    const request = createObservationRequest('trip', 'profile', measurement, [segment()]);
    expect(request.measuredFrom).toBe('2026-12-01T01:00:00.000Z');
    expect(request.actualPayloadKg).toBeNull();
    expect(request.auxiliaryCounterStart).toBe(0);
    expect(() =>
      createObservationRequest('t', 'p', { ...measurement, start: '' }, [segment()])
    ).toThrow(/chỉ số đầu/);
  });
  it('matches reviewer identity regardless of account letter case', () => {
    expect(isSameActor('Admin', 'admin')).toBe(true);
    expect(isSameActor('auditor', 'admin')).toBe(false);
    expect(isSameActor(null, null)).toBe(false);
  });
});
