import { haversineDistanceMeters } from '@/services/roadRoutingService';
import { gpsPosition } from '@/shared/map/fleetTelemetry';

import { MAX_FIX_AGE_MS } from '@/shared/map/gpsFreshness';
export { MAX_FIX_AGE_MS };
const CORRIDOR_METERS = 50;

const maneuvers = {
  depart: 'Xuất phát', arrive: 'Đến điểm giao', turn: 'Rẽ', 'end of road': 'Rẽ',
  merge: 'Nhập làn', 'on ramp': 'Vào đường nhánh', 'off ramp': 'Ra đường nhánh',
  fork: 'Theo nhánh', roundabout: 'Vào vòng xuyến', rotary: 'Vào vòng xuyến',
  'exit roundabout': 'Ra khỏi vòng xuyến', 'exit rotary': 'Ra khỏi vòng xuyến'
};
const directions = {
  left: 'trái', right: 'phải', straight: 'thẳng', 'slight left': 'chếch trái',
  'slight right': 'chếch phải', 'sharp left': 'ngoặt trái', 'sharp right': 'ngoặt phải'
};

export function previewInstructions(steps) {
  let offset = 0;
  const instructions = [];
  for (const step of steps) {
    if (!Number.isFinite(step.distance) || step.distance < 0) return [];
    const { type, modifier, exit } = step.maneuver || {};
    const action = modifier === 'uturn' ? 'Quay đầu' : [maneuvers[type] || 'Tiếp tục', directions[modifier]].filter(Boolean).join(' ');
    instructions.push({
      message: [action, step.name, exit && `lối ra ${exit}`].filter(Boolean).join(' · '),
      routeOffsetInMeters: offset, maneuver: type, modifier
    });
    offset += step.distance;
  }
  return instructions;
}

export function navigationRoute(points, metadata) {
  let data;
  try { data = typeof metadata === 'string' ? JSON.parse(metadata) : metadata; } catch { data = null; }
  const offsets = [0];
  for (let i = 1; i < points.length; i++) {
    offsets.push(offsets[i - 1] + haversineDistanceMeters(...points[i - 1], ...points[i]));
  }
  const length = offsets.at(-1);
  const raw = data?.guidance?.instructions;
  const steps = Array.isArray(raw) ? raw.filter(s => typeof s?.message === 'string' && s.message.trim()) : [];
  // Routing providers measure along the road. Convert geometric progress into that distance system.
  const last = steps.at(-1);
  const endsAtDestination = last?.maneuver === 'arrive' || last?.instructionType === 'LOCATION_ARRIVAL'
    || last?.maneuver === 'ARRIVE' || /^đến (điểm )?đích/i.test(last?.message || '');
  const measured = data?.summary?.lengthInMeters || (endsAtDestination && last?.routeOffsetInMeters);
  const distance = Number.isFinite(measured) && measured > 0 ? measured : length;
  const positioned = steps.length > 0 && steps.every((s, i) => Number.isFinite(s.routeOffsetInMeters)
    && s.routeOffsetInMeters >= 0 && s.routeOffsetInMeters <= distance + 1
    && (!i || s.routeOffsetInMeters >= steps[i - 1].routeOffsetInMeters));
  return { points, offsets, length, distance, steps, positioned };
}

export function navigationState(route, fix, now, approved) {
  if (route.length <= 0) return { mode: 'noRoute' };
  if (!approved) return { mode: 'preview' };
  if (!fix || !gpsPosition(...fix.position)) return { mode: 'waiting' };
  const age = now - fix.time;
  if (!Number.isFinite(age) || age > MAX_FIX_AGE_MS || age < -5000) return { mode: 'stale' };
  if (fix.accuracy > CORRIDOR_METERS) return { mode: 'weak' };

  const [lat, lon] = fix.position;
  const scaleX = Math.cos(lat * Math.PI / 180) * 111195;
  let bestDistance = Infinity;
  const matches = [];
  for (let i = 1; i < route.points.length; i++) {
    const a = route.points[i - 1], b = route.points[i];
    const ax = (a[1] - lon) * scaleX, ay = (a[0] - lat) * 111195;
    const dx = (b[1] - a[1]) * scaleX, dy = (b[0] - a[0]) * 111195;
    const square = dx * dx + dy * dy;
    if (!square) continue;
    const t = Math.max(0, Math.min(1, -(ax * dx + ay * dy) / square));
    const deviation = Math.hypot(ax + t * dx, ay + t * dy);
    if (deviation > CORRIDOR_METERS) continue;
    bestDistance = Math.min(bestDistance, deviation);
    matches.push({ deviation, offset: route.offsets[i - 1] + t * (route.offsets[i] - route.offsets[i - 1]) });
  }
  if (!matches.length) return { mode: 'offRoute' };
  const best = matches.find(match => match.deviation === bestDistance);
  if (matches.some(match => match.deviation <= bestDistance + Math.max(5, fix.accuracy || 0)
    && Math.abs(match.offset - best.offset) > 100)) return { mode: 'ambiguous' };
  const progress = best.offset / route.length * route.distance;
  const remaining = Math.max(0, route.distance - progress);
  if (remaining <= 12 && haversineDistanceMeters(lat, lon, ...route.points.at(-1)) <= 15) return { mode: 'arrival', remaining };
  if (!route.positioned) return { mode: 'noSteps', remaining };
  const index = route.steps.findIndex(step => step.routeOffsetInMeters >= progress && step.routeOffsetInMeters > 0);
  if (index < 0) return { mode: 'lastLeg', remaining };
  return { mode: 'guiding', remaining, index, toStep: route.steps[index].routeOffsetInMeters - progress };
}

export function maneuverPosition(route, step) {
  if (!step || !route.distance) return null;
  const offset = step.routeOffsetInMeters / route.distance * route.length;
  const end = route.offsets.findIndex(value => value >= offset);
  if (end <= 0) return end === 0 ? route.points[0] : route.points.at(-1);
  const fraction = (offset - route.offsets[end - 1]) / (route.offsets[end] - route.offsets[end - 1]);
  return route.points[end].map((coord, axis) => {
    const start = route.points[end - 1][axis];
    return start + (coord - start) * fraction;
  });
}

export function distanceLabel(meters) {
  return meters >= 1000 ? `${(meters / 1000).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} km`
    : `${Math.round(meters)} m`;
}
