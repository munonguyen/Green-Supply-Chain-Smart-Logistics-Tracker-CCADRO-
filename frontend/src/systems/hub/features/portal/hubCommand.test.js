import { describe, it, expect, vi } from 'vitest';
import { runHubCommand, readCurrentPosition } from './hubCommand';
describe('authenticated hub commands', () => {
  it('keeps UI unchanged and reports a rejected shift close', async () => {
    const refresh=vi.fn(),notify=vi.fn();
    expect(await runHubCommand(()=>Promise.reject(new Error('Còn COD')),refresh,notify,'Đã kết ca')).toBeNull();
    expect(refresh).not.toHaveBeenCalled();expect(notify).toHaveBeenCalledOnce();expect(notify).toHaveBeenCalledWith('Còn COD');
  });
  it('does not treat an empty response as saved', async () => {
    const refresh=vi.fn(),notify=vi.fn();
    expect(await runHubCommand(async()=>({}),refresh,notify,'saved')).toBeNull();expect(refresh).not.toHaveBeenCalled();
  });
  it('reports pending COD only after server acknowledgement and refresh', async () => {
    const receipt={receiptCode:'R1',confirmationStatus:'PENDING_CONFIRMATION'};
    const refresh=vi.fn().mockResolvedValue(undefined),notify=vi.fn();
    expect(await runHubCommand(async()=>({result:receipt}),refresh,notify,'Chờ xác nhận')).toEqual(receipt);
    expect(refresh).toHaveBeenCalledOnce();expect(notify).toHaveBeenCalledOnce();expect(notify).toHaveBeenCalledWith('Chờ xác nhận');
  });
  it('accepts the real hub data envelope without manufacturing a result field',async()=>{
    const data={confirmationStatus:'PENDING_CONFIRMATION'};
    expect(await runHubCommand(async()=>({code:1000,data}),async()=>undefined,vi.fn(),'pending')).toEqual(data);
  });
  it('distinguishes a committed command from a failed reload', async () => {
    const notify=vi.fn();await runHubCommand(async()=>({result:{id:1}}),async()=>false,notify,'saved');
    expect(notify.mock.calls[0][0]).toContain('Máy chủ đã ghi nhận');expect(notify).not.toHaveBeenCalledWith('saved');
  });
  it('rejects imprecise device locations instead of substituting a destination', async () => {
    Object.defineProperty(navigator,'geolocation',{configurable:true,value:{getCurrentPosition:ok=>ok({coords:{latitude:21,longitude:105,accuracy:150}})}});
    await expect(readCurrentPosition()).rejects.toThrow('35m');
  });
});
