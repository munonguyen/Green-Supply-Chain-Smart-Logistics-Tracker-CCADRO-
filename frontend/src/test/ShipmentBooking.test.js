import { beforeEach, afterEach, it, expect, vi } from 'vitest';
import { api } from '../services/api';
import { pendingBooking, submitShipmentBooking } from '../services/shipmentBooking';
const payload = { shipmentCode: 'TEST-ONE', customerId: 'QA-A', cargoWeightTons: 5 };
beforeEach(() => sessionStorage.clear());
afterEach(() => vi.restoreAllMocks());
it('keeps the exact request after a lost response and retries its same key across reloads', async () => {
  const create = vi.spyOn(api, 'createShipment').mockRejectedValueOnce(new Error('response lost'))
    .mockResolvedValueOnce({ result: { id: 'server-id', shipmentCode: 'TEST-ONE', status: 'DRAFT' } });
  await expect(submitShipmentBooking('alice', payload)).rejects.toThrow('response lost');
  const key = pendingBooking('alice').key;
  expect(pendingBooking('alice').payload).toEqual(payload);
  // A reloaded component may provide new defaults; the unresolved request stays immutable.
  await expect(submitShipmentBooking('alice', { ...payload, cargoWeightTons: 12 })).resolves.toMatchObject({ id: 'server-id', status: 'DRAFT' });
  expect(create.mock.calls).toEqual([[payload, key], [payload, key]]);
  expect(pendingBooking('alice')).toBeNull();
});
it('does not mark a missing server result as persisted', async () => {
  vi.spyOn(api, 'createShipment').mockResolvedValue({});
  await expect(submitShipmentBooking('alice', payload)).rejects.toThrow('Chưa nhận được');
  expect(pendingBooking('alice')).not.toBeNull();
});
it('clears a definite validation rejection so corrected data can use a new request', async () => {
  const create = vi.spyOn(api, 'createShipment').mockRejectedValueOnce(Object.assign(new Error('invalid'), { status: 422 }))
    .mockResolvedValueOnce({ result: { id: 'valid' } });
  await expect(submitShipmentBooking('alice', payload)).rejects.toThrow('invalid');
  expect(pendingBooking('alice')).toBeNull();
  await submitShipmentBooking('alice', { ...payload, cargoWeightTons: 8 });
  expect(create.mock.calls[1][1]).not.toBe(create.mock.calls[0][1]);
  expect(create.mock.calls[1][0].cargoWeightTons).toBe(8);
});
it('keeps pending request drafts isolated by authenticated username', async () => {
  vi.spyOn(api, 'createShipment').mockRejectedValue(new Error('offline'));
  await expect(submitShipmentBooking('alice', payload)).rejects.toThrow('offline');
  expect(pendingBooking('bob')).toBeNull();
});
