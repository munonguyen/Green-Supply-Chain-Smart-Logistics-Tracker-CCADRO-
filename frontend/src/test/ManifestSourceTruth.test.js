import { describe, it, expect } from 'vitest';
import { getManifestProducts } from '../systems/operations/features/containers/cargoProductCatalog';
describe('Manifest product source integrity', () => {
  it.each([
    { itemCode: 'AUDIT-NO-SKU', parcelCount: 10, weightKg: 200 },
    { itemCode: 'AUDIT-MISSING', parcelCount: 0, weightKg: 0 },
    { itemCode: 'WB-VSIP-8219-01', parcelCount: 1, weightKg: 1 }
  ])('does not synthesize SKU, lot or counted claims from aggregates: %o', (item) => {
    expect(getManifestProducts(item)).toEqual([]);
  });
  it('preserves supplied quantities and unknown units without mutating the source', () => {
    const products = [{ skuCode: 'WMS-A', quantity: 0, weightKg: null, lotNumber: null }];
    const result = getManifestProducts({ products, parcelCount: 20, weightKg: 30 });
    expect(result).toEqual(products);
    expect(result[0]).not.toBe(products[0]);
    expect(result[0].status).toBeUndefined();
  });
  it('honours an explicit empty product response rather than falling back to another list', () => {
    expect(getManifestProducts({ products: [], skuList: [{ skuCode: 'OLD' }] })).toEqual([]);
  });
});
