import React, { useEffect, useMemo, useState } from 'react';
import L from 'leaflet';
import { ArrowUp, ArrowUpLeft, ArrowUpRight, CornerUpLeft, CornerUpRight, Flag, ListOrdered, LocateFixed, MapPin, Navigation, Route, RotateCcw, Signal, Smartphone } from 'lucide-react';
import MapView from '@/shared/map/MapView';
import RoutePolyline from '@/shared/map/RoutePolyline';
import { gpsPosition } from '@/shared/map/fleetTelemetry';
import { distanceLabel, maneuverPosition, navigationRoute, navigationState } from './navigation';
import './driver-navigation.css';

const messages = {
  preview: ['Xem trước hành trình', 'Chỉ dẫn trực tiếp bắt đầu khi có tuyến đã chốt và tín hiệu GPS.'],
  noRoute: ['Đang chờ tuyến đã chốt', 'Liên hệ điều phối để nhận lộ trình của chuyến.'],
  waiting: ['Đang chờ vị trí xe', 'Dùng GPS điện thoại hoặc chờ thiết bị trên xe gửi tọa độ.'],
  stale: ['Tín hiệu GPS đã cũ', 'Đang giữ vị trí cuối. Chỉ dẫn sẽ tiếp tục khi có tọa độ mới.'],
  weak: ['Độ chính xác GPS thấp', 'Chờ tín hiệu rõ hơn trước khi đi theo chỉ dẫn.'],
  ambiguous: ['Chưa xác định được nhánh đường', 'Chỉ dẫn sẽ tiếp tục khi xác định được đoạn đường đang đi.'],
  offRoute: ['Xe đang ngoài tuyến', 'Kiểm tra vị trí và liên hệ điều phối nếu cần đổi lộ trình.'],
  noSteps: ['Theo dõi tuyến đã chốt', 'Nhà cung cấp chưa có chỉ dẫn rẽ cho tuyến này.'],
  lastLeg: ['Tiếp tục tới điểm giao', 'Theo đoạn cuối của tuyến trên bản đồ.'],
  arrival: ['Đã tới cuối tuyến', 'Kiểm tra địa chỉ trước khi bàn giao hàng.']
};

function directionIcon(step) {
  const direction = [step.modifier, step.maneuver, step.message].join(' ').toLowerCase();
  if (/uturn|u_turn|quay đầu/.test(direction)) return RotateCcw;
  if (/roundabout|rotary|vòng xuyến/.test(direction)) return Route;
  if (/slight.left|bear_left|chếch trái/.test(direction)) return ArrowUpLeft;
  if (/slight.right|bear_right|chếch phải/.test(direction)) return ArrowUpRight;
  if (/left|trái/.test(direction)) return CornerUpLeft;
  if (/right|phải/.test(direction)) return CornerUpRight;
  if (/arriv|đến điểm|đến đích/.test(direction)) return Flag;
  return ArrowUp;
}

function NavigationCamera({ map, route, position, camera, onDrag }) {
  useEffect(() => {
    if (!map) return;
    map.on('dragstart', onDrag);
    return () => map.off('dragstart', onDrag);
  }, [map, onDrag]);
  useEffect(() => {
    if (!map || camera.mode === 'free') return;
    if (camera.mode === 'follow' && position) map.setView(position, 16, { animate: false });
    else if (route.length > 1) map.fitBounds(route, { padding: [28, 36], maxZoom: 16, animate: false });
    else if (position) map.setView(position, 15, { animate: false });
  }, [map, camera, route, position]);
  return null;
}

function NavigationPin({ map, position, color, label, radius = 8 }) {
  useEffect(() => {
    if (!map || !position) return;
    const pin = L.circleMarker(position, {
      radius, color: '#fff', weight: 3, fillColor: color, fillOpacity: 1
    }).bindTooltip(label).addTo(map);
    return () => pin.remove();
  }, [map, position, color, label, radius]);
  return null;
}

export default function DriverNavigation({ routeData, trail, approved, snapshot, container, destinationName }) {
  const route = useMemo(() => navigationRoute(routeData.points, routeData.routingMetadataJson), [routeData.points, routeData.routingMetadataJson]);
  const [deviceOn, setDeviceOn] = useState(false);
  const [deviceFix, setDeviceFix] = useState(null);
  const [gpsError, setGpsError] = useState('');
  const [now, setNow] = useState(Date.now);
  const [camera, setCamera] = useState({ mode: 'overview' });
  const [showSteps, setShowSteps] = useState(false);
  const releaseCamera = React.useCallback(() => setCamera({ mode: 'free' }), []);
  useEffect(() => {
    const clock = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(clock);
  }, []);
  useEffect(() => {
    if (!deviceOn) return;
    let active = true;
    const stop = message => {
      if (!active) return;
      setGpsError(message);
      setDeviceFix(null);
      setDeviceOn(false);
    };
    const gps = navigator.geolocation;
    if (!gps) { stop('Trình duyệt chưa hỗ trợ định vị.'); return; }
    const id = gps.watchPosition(reading => {
      if (!active) return;
      const position = gpsPosition(reading.coords.latitude, reading.coords.longitude);
      if (!position) return;
      setGpsError('');
      setDeviceFix({ position, time: reading.timestamp, accuracy: reading.coords.accuracy });
      setNow(Date.now());
    }, error => {
      if (!active) return;
      if (error.code === 1) {
        stop('Chưa được cấp quyền vị trí. Bạn có thể bật quyền trong trình duyệt.');
      } else {
        setDeviceFix(null);
        setGpsError('Đang chờ điện thoại nhận lại tín hiệu GPS.');
      }
    }, {
      enableHighAccuracy: true, maximumAge: 2000, timeout: 10000
    });
    return () => { active = false; gps.clearWatch(id); };
  }, [deviceOn]);

  const vehicleFix = useMemo(() => {
    const pos = gpsPosition(snapshot?.latitude, snapshot?.longitude);
    if (pos) return { position: pos, time: Date.parse(snapshot.lastTelemetryAt) };
    const last = gpsPosition(container.lastLatitude, container.lastLongitude);
    return last ? { position: last, time: NaN } : null;
  }, [snapshot?.latitude, snapshot?.longitude, snapshot?.lastTelemetryAt, container.lastLatitude, container.lastLongitude]);
  const fix = deviceOn ? deviceFix : vehicleFix;
  const nav = useMemo(() => navigationState(route, fix, now, approved), [route, fix, now, approved]);
  const step = route.steps[nav.index];
  const [title, subtitle] = step ? step.message.split(/ · (.*)/s) : messages[nav.mode];
  const Icon = step ? directionIcon(step) : nav.mode === 'arrival' ? Flag : nav.mode === 'preview' ? Route : LocateFixed;
  const alert = ['stale', 'offRoute', 'weak', 'ambiguous'].includes(nav.mode);
  const destination = route.points.at(-1);
  const turnPosition = useMemo(() => maneuverPosition(route, step), [route, step]);
  const km = nav.remaining ?? route.distance;
  return <section className="driver-nav" aria-label="Dẫn đường cho tài xế">
    <header className="dn-head"><span><Navigation size={18} /> Dẫn đường</span><span>{container.containerCode}</span></header>
    <div className={'dn-turn' + (alert ? ' dn-caution' : '')} role="status">
      <span className="dn-turn-icon"><Icon size={38} strokeWidth={2.5} /></span>
      <div>{step && <strong className="dn-range">{distanceLabel(nav.toStep)}</strong>}
        <h2>{title}</h2>{subtitle && <p>{subtitle}</p>}</div>
    </div>
    <div className="dn-map">
      <MapView navigationMode defaultLayer="google_street" default3D defaultPitch={24} height="100%"
        center={route.points[0] || fix?.position} zoom={13}>
        <RoutePolyline positions={route.points} color="#2468dd" weight={6} autoFit={false} showCorridorBuffer={false} />
        {approved && trail?.length > 1 && <RoutePolyline positions={trail} color="#475569" weight={3} dashArray="4 8" showCorridorBuffer={false} autoFit={false} />}
        <NavigationPin position={turnPosition} color="#154d3e" radius={6} label="Thao tác tiếp theo" />
        <NavigationPin position={destination} color="#bf4d36" label="Điểm giao" />
        <NavigationPin position={fix?.position} color={alert ? '#986829' : '#1765de'} radius={9} label="Vị trí ghi nhận" />
        <NavigationCamera route={route.points} position={fix?.position} camera={camera} onDrag={releaseCamera} />
      </MapView>
      <div className="dn-tools">
        <button type="button" disabled={!fix} aria-pressed={camera.mode === 'follow'} onClick={() => setCamera({mode:'follow'})}><LocateFixed size={18} /> Về vị trí xe</button>
        <button type="button" disabled={!route.length} aria-pressed={camera.mode === 'overview'} onClick={() => setCamera({mode:'overview'})}><Route size={17} /> Toàn tuyến</button>
      </div>
    </div>
    <footer className="dn-footer">
      <div className="dn-destination"><MapPin size={22} /><div><small>Điểm giao</small><h3>{destinationName || 'Chưa có tên điểm giao'}</h3></div>
        {km > 0 && <div className="dn-distance"><strong>{distanceLabel(km)}</strong><small>{nav.remaining != null ? 'còn lại' : 'toàn tuyến'}</small></div>}</div>
      <div className="dn-controls">
        <button type="button" aria-pressed={deviceOn} onClick={() => { setGpsError(''); setDeviceFix(null); setDeviceOn(!deviceOn); if (!deviceOn) setCamera({mode:'follow'}); }}>
          <Smartphone size={16} />{deviceOn ? 'Tắt GPS điện thoại' : 'Dùng GPS điện thoại'}</button>
        {route.steps.length > 0 && <button type="button" aria-expanded={showSteps} aria-controls="driver-nav-steps" onClick={() => setShowSteps(!showSteps)}><ListOrdered size={17} />{route.steps.length} bước</button>}
        <span className="dn-source"><Signal size={15} />{approved ? 'Tuyến đã chốt' : 'Tuyến tham khảo'}</span>
      </div>
      {gpsError && <p role="alert">{gpsError}</p>}
      {showSteps && <ol id="driver-nav-steps">{route.steps.map((s,i) => <li key={i} aria-current={nav.index === i ? 'step' : undefined}>{s.message}{Number.isFinite(s.routeOffsetInMeters) && <small>{distanceLabel(s.routeOffsetInMeters)} từ đầu tuyến</small>}</li>)}</ol>}
    </footer>
  </section>;
}
