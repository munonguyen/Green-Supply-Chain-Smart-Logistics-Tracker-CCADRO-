import { describe, expect, it } from 'vitest';
import { MAX_FIX_AGE_MS, navigationRoute, navigationState, previewInstructions } from '../systems/driver/features/terminal/navigation';

const now = Date.UTC(2026, 1, 1);
const points = [[10,106], [10.001,106], [10.002,106]];
const steps = previewInstructions([
  { distance: 110, maneuver: { type: 'depart' } },
  { distance: 110, name: 'Đường B', maneuver: { type: 'turn', modifier: 'right' } },
  { distance: 0, maneuver: { type: 'arrive' } }
]);
const route = navigationRoute(points, { guidance: { instructions: steps } });
const fix = (lat,lon=106) => ({ position: [lat,lon], time: now, accuracy: 4 });

describe('Cabin road guidance', () => {
  it('uses cumulative provider offsets and passes each maneuver along the road', () => {
    expect(steps.map(s => s.routeOffsetInMeters)).toEqual([0,110,220]);
    const next = navigationState(route,fix(10.0005),now,true);
    expect(next.mode).toBe('guiding');
    expect(next.index).toBe(1);
    expect(next.toStep).toBeCloseTo(55);
    expect(steps[next.index].message).toBe('Rẽ phải · Đường B');
    expect(navigationState(route,fix(10.0011),now,true).index).toBe(2);
    expect(navigationState(route,fix(10.002),now,true).mode).toBe('arrival');
  });

  it('pauses turns for preview routes, outdated or imprecise fixes, and off-route travel', () => {
    expect(navigationState(route,fix(10),now,false).mode).toBe('preview');
    expect(navigationState(route,fix(10),now+MAX_FIX_AGE_MS+1,true).mode).toBe('stale');
    expect(navigationState(route,{...fix(10),accuracy:100},now,true).mode).toBe('weak');
    expect(navigationState(route,fix(10.001,106.005),now,true).mode).toBe('offRoute');
  });

  it('pauses when the same position matches two distant parts of the route', () => {
    const loop = navigationRoute([...points,[10.001,106],[10,106]],null);
    expect(navigationState(loop,fix(10.0005),now,true).mode).toBe('ambiguous');
  });

  it('handles legacy route versions with missing or unordered steps', () => {
    for (const metadata of ['invalid', null, {guidance:{instructions:[steps[1],steps[0]]}}]) {
      expect(navigationState(navigationRoute(points,metadata),fix(10),now,true).mode).toBe('noSteps');
    }
    expect(navigationState(navigationRoute([],null),null,now,false).mode).toBe('noRoute');
  });
});
