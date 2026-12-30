import { describe, it, expect, vi } from 'vitest';
import { completeContainerDelivery } from '../services/deliveryWorkflow';

const input = { tripId: 'trip-1', shipmentId: 'shipment-1', containerCode: 'C-1', recipientName: 'Receiver', signature: 'data:image/png;base64,validated-by-server', notes: '' };
describe('acknowledged container delivery', () => {
  it('uses the server GPS/payload and waits for POD before releasing the container', async () => {
    const api = { submitCarbonPod: vi.fn().mockResolvedValue({ code: 1000, result: { tripId: 'trip-1' } }), submitContainerEpod: vi.fn().mockResolvedValue({ code: 1000, result: { containerCode: 'C-1', status: 'DELIVERED' } }) };
    const result = await completeContainerDelivery(api, input);
    expect(result.container.status).toBe('DELIVERED');
    expect(api.submitCarbonPod.mock.invocationCallOrder[0]).toBeLessThan(api.submitContainerEpod.mock.invocationCallOrder[0]);
    expect(api.submitCarbonPod.mock.calls[0][0]).not.toHaveProperty('actualDistanceKm');
    expect(api.submitCarbonPod.mock.calls[0][0]).not.toHaveProperty('cargoPayloadTons');
    expect(api.submitCarbonPod.mock.calls[0][0]).not.toHaveProperty('fuelType');
  });
  it('never calls container completion after a failed or unacknowledged POD', async () => {
    const api = { submitCarbonPod: vi.fn().mockRejectedValue(new Error('GPS not verified')), submitContainerEpod: vi.fn() };
    await expect(completeContainerDelivery(api, input)).rejects.toMatchObject({ podCommitted: false });
    expect(api.submitContainerEpod).not.toHaveBeenCalled();
    api.submitCarbonPod.mockResolvedValue({ code: 1000, result: { tripId: 'another-trip' } });
    await expect(completeContainerDelivery(api, input)).rejects.toMatchObject({ podCommitted: false });
    expect(api.submitContainerEpod).not.toHaveBeenCalled();
  });
  it('reports a committed POD separately when the container confirmation needs retry', async () => {
    const api = { submitCarbonPod: vi.fn().mockResolvedValue({ code: 1000, result: { tripId: 'trip-1' } }), submitContainerEpod: vi.fn().mockRejectedValue(Object.assign(new Error('Temporary failure'), { traceId: 'trace-1' })) };
    await expect(completeContainerDelivery(api, input)).rejects.toMatchObject({ podCommitted: true, traceId: 'trace-1' });
  });
});
