import { useEffect } from 'react';
import L from 'leaflet';
import {
  Box,
  Building2,
  CreditCard,
  FileCheck2,
  FileSignature,
  LayoutDashboard,
  MapPin,
  Navigation,
  Package,
  PlusCircle,
  Truck,
  Users
} from 'lucide-react';
import { MAP_NODES } from '../../../public/shared/landingContent';
import {
  STANDARD_FLEET_CATALOG,
  SMART_CONTAINER_CATALOG,
  generateContainerIsoCode,
  generateESealNumber
} from '../../../../services/logisticsReferenceData';

export const USER_SHIPMENTS_STORAGE_KEY = 'ccadro_user_shipments_realtime_v2';

export const NODE_COORDINATES = {
  vsip: [10.9242, 106.7145],
  songthan: [10.8925, 106.7428],
  tanbinh: [10.8184, 106.6286],
  catlai: [10.7623, 106.7824],
  nhontrach: [10.7352, 106.8954],
  hiepphuoc: [10.6354, 106.7522],
  caimep: [10.5256, 107.0225],
  vsip2: [11.0542, 106.6987],
  amata: [10.9412, 106.8821],
  longhau: [10.6285, 106.7124],
  phuoclong: [10.8245, 106.7689],
  tantao: [10.7512, 106.5824]
};

export const NODE_ADDRESSES = {
  vsip: 'Số 8 Đại lộ Hữu Nghị, KCN VSIP 1, Thuận An, Bình Dương',
  songthan: 'Khu phố Bình Đường 3, P. An Bình, Dĩ An, Bình Dương',
  tanbinh: 'Đường Tây Thạnh, KCN Tân Bình, Q. Tân Phú, TP. HCM',
  catlai: '1295B Nguyễn Thị Định, P. Cát Lái, TP. Thủ Đức, TP. HCM',
  nhontrach: 'Đường Tôn Đức Thắng (25B), KCN Nhơn Trạch, Đồng Nai',
  hiepphuoc: 'Khu B, Đường số 1, KCN Hiệp Phước, Nhà Bè, TP. HCM',
  caimep: 'Khu phố Tân Lộc, P. Phước Hòa, Phú Mỹ, Bà Rịa – Vũng Tàu',
  vsip2: 'Đường Dân Chủ, KCN VSIP 2, Phường Hòa Phú, TP. Thủ Dầu Một, Bình Dương',
  amata: 'Quốc lộ 1A, Phường Long Bình, TP. Biên Hòa, Đồng Nai',
  longhau: 'Ấp 3, Xã Long Hậu, Huyện Cần Giuộc, Long An',
  phuoclong: 'Km 9 Xa lộ Hà Nội, P. Phước Long A, TP. Thủ Đức, TP. HCM',
  tantao: 'Quốc lộ 1A, P. Tân Tạo A, Quận Bình Tân, TP. HCM'
};

/**
 * 5 Danh mục Container thực tế mẫu của doanh nghiệp (3 Đang đi, 2 Đã tới)
 * Tích hợp toàn diện thông tin Container ISO 6346, Hộp đen IoT, Khóa E-Seal và Người lái
 */
export const DEFAULT_SEED_SHIPMENTS = [
  {
    id: 'seed-ship-001',
    shipmentCode: 'SHP-2026-8192',
    customerId: 'DOANH_NGHIEP_B2B',
    customerName: 'Tập Đoàn Thủy Hải Sản Minh Phú • Đối Tác B2B',
    createdByUsername: 'customer',
    originId: 'catlai',
    destinationId: 'songthan',
    originName: 'Cảng Cát Lái, TP. Thủ Đức',
    destinationName: 'ICD Sóng Thần, Dĩ An, Bình Dương',
    originCoords: [10.7626, 106.7956],
    destCoords: [10.9082, 106.7452],
    distanceKm: 18.6,
    status: 'IN_TRANSIT',
    statusLabel: 'Đang di chuyển trên Xa lộ Hà Nội',
    currentLocation: 'Đoạn ngã 4 Thủ Đức • Tốc độ 52 km/h',
    speedKmh: 52,
    progress: 54.0,
    traveledKm: 10.0,
    remainingKm: 8.6,
    initialEtaMinutes: 28,
    etaMinutes: 12,
    cargoType: 'Chuỗi lạnh thủy hải sản xuất khẩu (-18°C)',
    cargoWeightTons: 18.5,
    containerCode: 'TCKU-781920-4',
    containerTypeId: '40_REEFER',
    containerTypeLabel: 'Container Lạnh 40ft High Cube (Smart Reefer)',
    isoType: '45R1',
    containerOwner: 'Tân Cảng Sài Gòn (SNP Logistics)',
    tareWeightKg: 4480,
    maxPayloadKg: 29520,
    cubicCapacityM3: 67.9,
    eSealNumber: 'VN-CUST-819204',
    eSealStatus: 'LOCKED_SECURE',
    eSealIntegrityPct: 100,
    shockG: 0.24,
    supplyAirTempC: -18.4,
    returnAirTempC: -17.9,
    humidityPct: 88,
    solarPowerWatts: 42,
    iotUnitModel: 'Carrier DataCOLD 600 / Nexxiot Globehopper Edge 3',
    cellularNetwork: '4G LTE-M / 18 GNSS Sats (Roaming)',
    powertrainId: 'ev',
    vehicleType: 'Xe đầu kéo điện (EV) • Heavy-Duty BEV',
    licensePlate: '51C-888.99',
    driverName: 'Nguyễn Văn Tài',
    driverPhone: '0903 812 456',
    driverLicense: 'GPLX Hạng FC • 9 năm kinh nghiệm',
    driverSafetyScore: 4.95,
    co2SavedKg: 12.8,
    co2ReductionPct: 40.0,
    estimatedCostVnd: 1850000,
    createdAt: '12/11/2026, 08:30:00'
  },
  {
    id: 'seed-ship-002',
    shipmentCode: 'SHP-2026-4920',
    customerId: 'DOANH_NGHIEP_B2B',
    customerName: 'Công Ty Điện Tử Samsung Vina • Đối Tác B2B',
    createdByUsername: 'customer',
    originId: 'catlai',
    destinationId: 'caimep',
    originName: 'Cảng Cát Lái, TP. Thủ Đức',
    destinationName: 'Cụm Cảng Cái Mép – Thị Vải, BR-VT',
    originCoords: [10.7626, 106.7956],
    destCoords: [10.5182, 107.0215],
    distanceKm: 67.4,
    status: 'IN_TRANSIT',
    statusLabel: 'Đang di chuyển trên Cao tốc Long Thành - Dầu Giây',
    currentLocation: 'Đoạn nút giao Vành đai 3 • Tốc độ 60 km/h',
    speedKmh: 60,
    progress: 68.0,
    traveledKm: 45.8,
    remainingKm: 21.6,
    initialEtaMinutes: 85,
    etaMinutes: 26,
    cargoType: 'Linh kiện điện tử & bán dẫn giá trị cao',
    cargoWeightTons: 14.0,
    containerCode: 'MSKU-492018-7',
    containerTypeId: '40_DRY_HC',
    containerTypeLabel: 'Container Khô 40ft High Cube IoT (Dry Box)',
    isoType: '45G1',
    containerOwner: 'Maersk Line A/S',
    tareWeightKg: 3900,
    maxPayloadKg: 28600,
    cubicCapacityM3: 76.4,
    eSealNumber: 'VN-CUST-901423',
    eSealStatus: 'LOCKED_SECURE',
    eSealIntegrityPct: 100,
    shockG: 0.21,
    supplyAirTempC: 26.2,
    returnAirTempC: 26.8,
    humidityPct: 52,
    solarPowerWatts: 45,
    iotUnitModel: 'Orbcomm CT 3500 Solar Asset Tracker',
    cellularNetwork: '4G LTE-M / GPS Galileo Multi-Constellation',
    powertrainId: 'ev',
    vehicleType: 'Xe đầu kéo điện (EV) • 40T BEV',
    licensePlate: '51C-704.33',
    driverName: 'Lê Minh Khôi',
    driverPhone: '0908 551 209',
    driverLicense: 'GPLX Hạng FC • 7 năm kinh nghiệm',
    driverSafetyScore: 4.9,
    co2SavedKg: 46.5,
    co2ReductionPct: 38.4,
    estimatedCostVnd: 3450000,
    createdAt: '12/11/2026, 09:10:00'
  },
  {
    id: 'seed-ship-003',
    shipmentCode: 'SHP-2026-8219',
    customerId: 'DOANH_NGHIEP_B2B',
    customerName: 'Unilever Việt Nam • Đối Tác Logistics B2B',
    createdByUsername: 'customer',
    originId: 'tanbinh',
    destinationId: 'vsip',
    originName: 'KCN Tân Bình, Q. Tân Phú',
    destinationName: 'KCN VSIP 1, Thuận An, Bình Dương',
    originCoords: [10.8124, 106.6278],
    destCoords: [10.9312, 106.6974],
    distanceKm: 24.2,
    status: 'IN_TRANSIT',
    statusLabel: 'Đang di chuyển trên Quốc lộ 13',
    currentLocation: 'Đoạn ngã 4 Bình Phước • Tốc độ 46 km/h',
    speedKmh: 46,
    progress: 30.0,
    traveledKm: 7.3,
    remainingKm: 16.9,
    initialEtaMinutes: 36,
    etaMinutes: 24,
    cargoType: 'Hàng tiêu dùng nhanh & bao bì đóng gói',
    cargoWeightTons: 20.0,
    containerCode: 'CMAU-821903-2',
    containerTypeId: '40_DRY_HC',
    containerTypeLabel: 'Container Khô 40ft High Cube IoT (Dry Box)',
    isoType: '45G1',
    containerOwner: 'CMA CGM Group',
    tareWeightKg: 3900,
    maxPayloadKg: 28600,
    cubicCapacityM3: 76.4,
    eSealNumber: 'VN-CUST-774102',
    eSealStatus: 'LOCKED_SECURE',
    eSealIntegrityPct: 100,
    shockG: 0.28,
    supplyAirTempC: 28.0,
    returnAirTempC: 28.5,
    humidityPct: 60,
    solarPowerWatts: 38,
    iotUnitModel: 'Orbcomm CT 3500 Solar Asset Tracker',
    cellularNetwork: '4G LTE-M / Roaming VNPT-Viettel',
    powertrainId: 'euro5',
    vehicleType: 'Xe tải chuẩn Euro 5 SCR',
    licensePlate: '51D-662.18',
    driverName: 'Trần Hoàng Nam',
    driverPhone: '0914 720 881',
    driverLicense: 'GPLX Hạng FC • 11 năm kinh nghiệm',
    driverSafetyScore: 4.98,
    co2SavedKg: 13.6,
    co2ReductionPct: 26.0,
    estimatedCostVnd: 2100000,
    createdAt: '12/11/2026, 10:00:00'
  },
  {
    id: 'seed-ship-004',
    shipmentCode: 'SHP-2026-6192',
    customerId: 'DOANH_NGHIEP_B2B',
    customerName: 'Vinamilk Mega Market • Chuỗi Cung Ứng Lạnh',
    createdByUsername: 'customer',
    originId: 'hiepphuoc',
    destinationId: 'nhontrach',
    originName: 'Cảng Container Hiệp Phước, Nhà Bè',
    destinationName: 'KCN Nhơn Trạch, Đồng Nai',
    originCoords: [10.6385, 106.7482],
    destCoords: [10.7241, 106.9182],
    distanceKm: 39.8,
    status: 'COMPLETED',
    statusLabel: 'Đã cập bến • Hoàn tất bàn giao ePOD',
    currentLocation: 'Kho ngoại quan KCN Nhơn Trạch • Hạ bãi thành công',
    speedKmh: 0,
    progress: 100.0,
    traveledKm: 39.8,
    remainingKm: 0.0,
    initialEtaMinutes: 55,
    etaMinutes: 0,
    completedAt: '09:15 Sáng nay',
    epodRecipient: 'Nguyễn Văn Thanh (Trưởng kho Nhơn Trạch)',
    epodSignature: 'Đã ký số Token SHA-256',
    cargoType: 'Thịt bò & bơ sữa nhập khẩu (-18°C)',
    cargoWeightTons: 22.0,
    containerCode: 'CCLU-619284-5',
    containerTypeId: '40_REEFER',
    containerTypeLabel: 'Container Lạnh 40ft High Cube (Smart Reefer)',
    isoType: '45R1',
    containerOwner: 'CCADRO Green Alliance',
    tareWeightKg: 4480,
    maxPayloadKg: 29520,
    cubicCapacityM3: 67.9,
    eSealNumber: 'VN-CUST-619284',
    eSealStatus: 'UNLOCKED_AUTHORIZED',
    eSealIntegrityPct: 100,
    shockG: 0.18,
    supplyAirTempC: -18.2,
    returnAirTempC: -17.8,
    humidityPct: 86,
    solarPowerWatts: 44,
    iotUnitModel: 'Carrier DataCOLD 600 / Nexxiot Edge',
    cellularNetwork: '4G LTE-M / Vệ tinh LEO',
    powertrainId: 'euro5',
    vehicleType: 'Xe tải chuẩn Euro 5',
    licensePlate: '61C-419.52',
    driverName: 'Phạm Quốc Tuấn',
    driverPhone: '0989 341 612',
    driverLicense: 'GPLX Hạng C/FC • 8 năm kinh nghiệm',
    driverSafetyScore: 4.92,
    co2SavedKg: 21.4,
    co2ReductionPct: 24.4,
    estimatedCostVnd: 2450000,
    createdAt: '12/11/2026, 06:15:00'
  },
  {
    id: 'seed-ship-005',
    shipmentCode: 'SHP-2026-3301',
    customerId: 'DOANH_NGHIEP_B2B',
    customerName: 'Yazaki EDS Vietnam • KCN VSIP 2',
    createdByUsername: 'customer',
    originId: 'caimep',
    destinationId: 'vsip2',
    originName: 'Cụm Cảng Cái Mép – Thị Vải',
    destinationName: 'KCN VSIP 2 & TP. Mới Bình Dương',
    originCoords: [10.5182, 107.0215],
    destCoords: [11.0512, 106.6985],
    distanceKm: 82.1,
    status: 'COMPLETED',
    statusLabel: 'Đã cập bến • Hoàn tất bàn giao ePOD',
    currentLocation: 'Bãi giao nhận Nhà máy Yazaki VSIP 2',
    speedKmh: 0,
    progress: 100.0,
    traveledKm: 82.1,
    remainingKm: 0.0,
    initialEtaMinutes: 115,
    etaMinutes: 0,
    completedAt: '07:45 Sáng nay',
    epodRecipient: 'Trần Thị Thu Thảo (Điều phối kho)',
    epodSignature: 'Đã ký số Token SHA-256',
    cargoType: 'Hạt nhựa công nghiệp nguyên sinh (Bao 25kg)',
    cargoWeightTons: 25.0,
    containerCode: 'TGHU-330198-1',
    containerTypeId: '20_STANDARD',
    containerTypeLabel: 'Container 20ft Tiêu Chuẩn IoT (Smart Standard 20ft)',
    isoType: '22G1',
    containerOwner: 'Textainer Group / Hapag-Lloyd',
    tareWeightKg: 2200,
    maxPayloadKg: 28280,
    cubicCapacityM3: 33.2,
    eSealNumber: 'VN-CUST-330198',
    eSealStatus: 'UNLOCKED_AUTHORIZED',
    eSealIntegrityPct: 100,
    shockG: 0.22,
    supplyAirTempC: 29.0,
    returnAirTempC: 29.5,
    humidityPct: 50,
    solarPowerWatts: 36,
    iotUnitModel: 'Sensitech TempTale GEO / CalAmp TTU-2830',
    cellularNetwork: '4G LTE-M / Roaming Viettel-Vinaphone',
    powertrainId: 'diesel',
    vehicleType: 'Xe diesel tối ưu lộ trình xanh',
    licensePlate: '51D-402.11',
    driverName: 'Võ Thành Đạt',
    driverPhone: '0937 618 904',
    driverLicense: 'GPLX Hạng FC • 6 năm kinh nghiệm',
    driverSafetyScore: 4.88,
    co2SavedKg: 16.4,
    co2ReductionPct: 8.0,
    estimatedCostVnd: 3850000,
    createdAt: '12/11/2026, 05:00:00'
  }
];

/**
 * Load real shipments created by users, normalizing with full container & driver telematics.
 */
export function loadStoredUserShipments() {
  try {
    const raw = window.localStorage.getItem(USER_SHIPMENTS_STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed) && parsed.length > 0) {
        return parsed.map((item, idx) => {
          const fleet =
            STANDARD_FLEET_CATALOG.find((f) => f.powertrainId === item.powertrainId) ||
            STANDARD_FLEET_CATALOG[idx % STANDARD_FLEET_CATALOG.length];
          const cont =
            SMART_CONTAINER_CATALOG.find((c) => c.typeId === item.containerTypeId) ||
            SMART_CONTAINER_CATALOG[0];
          return {
            ...item,
            containerCode:
              item.containerCode ||
              generateContainerIsoCode(item.containerTypeId === '40_REEFER' ? 'TCKU' : 'MSKU'),
            containerTypeLabel: item.containerTypeLabel || cont.label,
            isoType: item.isoType || cont.isoType,
            containerOwner:
              item.containerOwner ||
              (item.containerTypeId === '40_REEFER'
                ? 'Tân Cảng Sài Gòn (SNP Logistics)'
                : 'Maersk Line A/S'),
            tareWeightKg: item.tareWeightKg || cont.tareWeightKg,
            maxPayloadKg: item.maxPayloadKg || cont.maxPayloadKg,
            cubicCapacityM3: item.cubicCapacityM3 || cont.cubicCapacityM3,
            eSealNumber: item.eSealNumber || generateESealNumber(),
            eSealStatus:
              item.eSealStatus ||
              (item.status === 'COMPLETED' ? 'UNLOCKED_AUTHORIZED' : 'LOCKED_SECURE'),
            eSealIntegrityPct: item.eSealIntegrityPct ?? 100,
            driverName: item.driverName || fleet.driverName,
            driverPhone: item.driverPhone || fleet.driverPhone,
            driverLicense: item.driverLicense || fleet.driverLicense,
            driverSafetyScore:
              item.driverSafetyScore || Number((4.95 - (idx % 3) * 0.05).toFixed(2)),
            supplyAirTempC:
              item.supplyAirTempC ?? (item.containerTypeId === '40_REEFER' ? -18.4 : 26.5),
            returnAirTempC:
              item.returnAirTempC ?? (item.containerTypeId === '40_REEFER' ? -17.9 : 27.1),
            humidityPct: item.humidityPct ?? (item.containerTypeId === '40_REEFER' ? 88 : 55),
            shockG: item.shockG ?? 0.24,
            solarPowerWatts: item.solarPowerWatts ?? 42,
            iotUnitModel: item.iotUnitModel || cont.telematicsUnit,
            cellularNetwork: item.cellularNetwork || '4G LTE-M / Vệ tinh LEO Direct'
          };
        });
      }
    }
  } catch (_) {
    // ignore
  }
  return DEFAULT_SEED_SHIPMENTS;
}

export function saveStoredUserShipments(list) {
  try {
    window.localStorage.setItem(USER_SHIPMENTS_STORAGE_KEY, JSON.stringify(list));
  } catch (_) {
    // ignore
  }
}

/* ── Hub pins rendered on the 3D Map when viewing the network ── */
export function LogisticsHubMarkers({ map }) {
  useEffect(() => {
    if (!map) return undefined;
    const markers = MAP_NODES.map((node) => {
      const coords = NODE_COORDINATES[node.id] || [10.7623, 106.7824];
      const icon = L.divIcon({
        className: 'ccadro-customer-hub-pin',
        html: `
          <div style="position:relative;width:28px;height:28px;display:flex;align-items:center;justify-content:center;">
            <div style="
              position:absolute;
              top:-24px;
              left:50%;
              transform:translateX(-50%);
              white-space:nowrap;
              background:rgba(15,23,42,0.88);
              border:1px solid rgba(16,185,129,0.5);
              color:#e2e8f0;
              font-size:9.5px;
              font-weight:700;
              padding:2px 7px;
              border-radius:999px;
              box-shadow:0 4px 10px rgba(0,0,0,0.45);
            ">${node.label}</div>
            <div style="
              width:11px;
              height:11px;
              border-radius:50%;
              background:#10b981;
              border:2px solid #ffffff;
              box-shadow:0 0 10px #10b981;
            "></div>
          </div>
        `,
        iconSize: [28, 28],
        iconAnchor: [14, 14]
      });

      const m = L.marker(coords, { icon }).addTo(map);
      m.bindTooltip(
        `<div style="font-size:11.5px;font-weight:600;line-height:1.4;">
          <strong>${node.label}</strong><br/>
          <span>${NODE_ADDRESSES[node.id] || ''}</span>
        </div>`,
        { direction: 'top', offset: [0, -18] }
      );
      return m;
    });

    return () => {
      markers.forEach((m) => map.removeLayer(m));
    };
  }, [map]);

  return null;
}

export const DRIVERS_STORAGE_KEY = 'ccadro_drivers_directory_v1';

export const INITIAL_DRIVERS_DIRECTORY = [
  {
    id: 'drv-001',
    driverCode: 'DRV-FC-001',
    fullName: 'Nguyễn Văn Tài',
    phone: '0903 812 456',
    email: 'tai.nguyen@ccadro-fleet.vn',
    dateOfBirth: '14/05/1988',
    nationalId: '0790 8800 4129',
    hometown: 'TP. Thủ Đức, TP. Hồ Chí Minh',
    licenseClass: 'FC',
    licenseNumber: '7901-8842-9012',
    licenseExpiryDate: '18/10/2029',
    experienceYears: 9,
    status: 'ON_TRIP',
    rating: 4.95,
    totalTrips: 418,
    onTimeRate: 99.4,
    ecoScore: 97,
    greenKmTotal: 42860,
    violationsCount: 0,
    hosContinuousMin: 118,
    hosDailyMin: 275,
    preTripPassed: true,
    preTripTime: '06:45 Sáng nay',
    assignedVehiclePlate: '51C-888.99',
    assignedVehicleType: 'Xe đầu kéo điện (EV) • Heavy-Duty BEV',
    safetyCerts: ['Eco-Driving GLEC v3', 'Chuỗi Lạnh -25°C', 'An Toàn Cảng Biển'],
    recentReviews: [
      {
        id: 'rev-1',
        author: 'Minh Phú Seafood',
        rating: 5,
        date: 'Hôm nay',
        comment: 'Nhiệt độ cont lạnh giữ ổn định -18.4°C, tài xế cập cảng rất đúng giờ.'
      },
      {
        id: 'rev-2',
        author: 'Samsung Vina',
        rating: 5,
        date: '2 ngày trước',
        comment: 'Thao tác khóa niêm phong E-Seal chuẩn xác, thái độ chuyên nghiệp.'
      }
    ]
  },
  {
    id: 'drv-002',
    driverCode: 'DRV-FC-002',
    fullName: 'Lê Minh Khôi',
    phone: '0908 551 209',
    email: 'khoi.le@ccadro-fleet.vn',
    dateOfBirth: '22/09/1991',
    nationalId: '0790 9101 5832',
    hometown: 'Quận 7, TP. Hồ Chí Minh',
    licenseClass: 'FC',
    licenseNumber: '7901-9124-5501',
    licenseExpiryDate: '04/03/2030',
    experienceYears: 7,
    status: 'ON_TRIP',
    rating: 4.9,
    totalTrips: 312,
    onTimeRate: 98.7,
    ecoScore: 95,
    greenKmTotal: 36420,
    violationsCount: 0,
    hosContinuousMin: 145,
    hosDailyMin: 310,
    preTripPassed: true,
    preTripTime: '07:10 Sáng nay',
    assignedVehiclePlate: '51C-704.33',
    assignedVehicleType: 'Xe đầu kéo điện (EV) • 40T BEV',
    safetyCerts: ['Eco-Driving GLEC v3', 'Vận Chuyển Hàng Điện Tử', 'Sơ Cấp Cứu Đường Bộ'],
    recentReviews: [
      {
        id: 'rev-3',
        author: 'Samsung Electronics',
        rating: 5,
        date: 'Hôm nay',
        comment: 'Gia tốc kế < 0.25G suốt hành trình cao tốc, bảo vệ linh kiện cực tốt.'
      }
    ]
  },
  {
    id: 'drv-003',
    driverCode: 'DRV-FC-003',
    fullName: 'Trần Hoàng Nam',
    phone: '0914 720 881',
    email: 'nam.tran@ccadro-fleet.vn',
    dateOfBirth: '03/11/1985',
    nationalId: '0740 8500 2271',
    hometown: 'TP. Dĩ An, Bình Dương',
    licenseClass: 'FC',
    licenseNumber: '7401-8511-2271',
    licenseExpiryDate: '29/08/2028',
    experienceYears: 11,
    status: 'ON_TRIP',
    rating: 4.98,
    totalTrips: 589,
    onTimeRate: 99.8,
    ecoScore: 98,
    greenKmTotal: 61540,
    violationsCount: 0,
    hosContinuousMin: 95,
    hosDailyMin: 220,
    preTripPassed: true,
    preTripTime: '08:00 Sáng nay',
    assignedVehiclePlate: '51D-662.18',
    assignedVehicleType: 'Xe tải chuẩn Euro 5 SCR',
    safetyCerts: ['Tài Xế Vàng 5 Năm', 'Eco-Driving GLEC v3', 'PCCC & Hóa Chất Nhẹ'],
    recentReviews: [
      {
        id: 'rev-4',
        author: 'Unilever VN',
        rating: 5,
        date: 'Hôm qua',
        comment: 'Tài xế kinh nghiệm dày dạn, xử lý ùn tắc QL13 rất linh hoạt.'
      }
    ]
  },
  {
    id: 'drv-004',
    driverCode: 'DRV-FC-004',
    fullName: 'Phạm Quốc Tuấn',
    phone: '0989 341 612',
    email: 'tuan.pham@ccadro-fleet.vn',
    dateOfBirth: '19/02/1989',
    nationalId: '0750 8900 7743',
    hometown: 'TP. Biên Hòa, Đồng Nai',
    licenseClass: 'FC',
    licenseNumber: '7501-8900-7743',
    licenseExpiryDate: '12/12/2029',
    experienceYears: 8,
    status: 'AVAILABLE',
    rating: 4.92,
    totalTrips: 364,
    onTimeRate: 99.1,
    ecoScore: 94,
    greenKmTotal: 39180,
    violationsCount: 0,
    hosContinuousMin: 0,
    hosDailyMin: 185,
    preTripPassed: true,
    preTripTime: '05:50 Sáng nay',
    assignedVehiclePlate: '61C-419.52',
    assignedVehicleType: 'Xe tải chuẩn Euro 5',
    safetyCerts: ['Chuỗi Lạnh -25°C', 'Eco-Driving GLEC v3'],
    recentReviews: [
      {
        id: 'rev-5',
        author: 'Vinamilk Mega',
        rating: 5,
        date: 'Hôm nay',
        comment: 'Bàn giao ePOD đầy đủ chứng từ và mở seal đúng quy trình tại Nhơn Trạch.'
      }
    ]
  },
  {
    id: 'drv-005',
    driverCode: 'DRV-FC-005',
    fullName: 'Võ Thành Đạt',
    phone: '0937 618 904',
    email: 'dat.vo@ccadro-fleet.vn',
    dateOfBirth: '28/07/1992',
    nationalId: '0790 9203 1904',
    hometown: 'Quận Bình Tân, TP. Hồ Chí Minh',
    licenseClass: 'FC',
    licenseNumber: '7902-9203-1904',
    licenseExpiryDate: '15/06/2031',
    experienceYears: 6,
    status: 'AVAILABLE',
    rating: 4.88,
    totalTrips: 245,
    onTimeRate: 98.0,
    ecoScore: 92,
    greenKmTotal: 27900,
    violationsCount: 0,
    hosContinuousMin: 0,
    hosDailyMin: 160,
    preTripPassed: true,
    preTripTime: '04:40 Sáng nay',
    assignedVehiclePlate: '51D-402.11',
    assignedVehicleType: 'Xe diesel tối ưu lộ trình xanh',
    safetyCerts: ['Eco-Driving GLEC v3', 'An Toàn Cảng Cái Mép'],
    recentReviews: [
      {
        id: 'rev-6',
        author: 'Yazaki EDS VN',
        rating: 5,
        date: 'Hôm nay',
        comment: 'Nhiệt tình hỗ trợ hạ cont và chụp biên bản hiện trường.'
      }
    ]
  },
  {
    id: 'drv-006',
    driverCode: 'DRV-C-006',
    fullName: 'Đặng Hữu Phước',
    phone: '0975 440 218',
    email: 'phuoc.dang@ccadro-fleet.vn',
    dateOfBirth: '10/01/1986',
    nationalId: '0770 8600 3318',
    hometown: 'TX. Phú Mỹ, Bà Rịa - Vũng Tàu',
    licenseClass: 'C',
    licenseNumber: '7701-8600-3318',
    licenseExpiryDate: '20/04/2028',
    experienceYears: 10,
    status: 'INACTIVE',
    rating: 4.91,
    totalTrips: 402,
    onTimeRate: 98.9,
    ecoScore: 93,
    greenKmTotal: 45120,
    violationsCount: 0,
    hosContinuousMin: 0,
    hosDailyMin: 0,
    preTripPassed: false,
    preTripTime: 'Đang nghỉ bù HOS sau ca đêm',
    assignedVehiclePlate: '72C-195.80',
    assignedVehicleType: 'Xe tải nhẹ Hybrid/EV 15T',
    safetyCerts: ['Eco-Driving GLEC v3', 'An Toàn Depot Cái Mép'],
    recentReviews: [
      {
        id: 'rev-7',
        author: 'Phú Mỹ Logistics',
        rating: 5,
        date: '3 ngày trước',
        comment: 'Tuân thủ tuyệt đối giờ giấc và tốc độ an toàn.'
      }
    ]
  }
];

export function loadStoredDriversDirectory() {
  try {
    const raw = window.localStorage.getItem(DRIVERS_STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed) && parsed.length > 0) return parsed;
    }
  } catch (_) {
    // ignore storage errors
  }
  return INITIAL_DRIVERS_DIRECTORY;
}

export function saveStoredDriversDirectory(list) {
  try {
    window.localStorage.setItem(DRIVERS_STORAGE_KEY, JSON.stringify(list));
  } catch (_) {
    // ignore storage errors
  }
}

export const SIDEBAR_SECTIONS = [
  {
    group: 'BÀN LÀM VIỆC & GIÁM SÁT',
    items: [
      {
        id: 'overview',
        label: 'Tổng Quan & Sơ Đồ Thống Kê',
        shortLabel: 'Tổng Quan',
        icon: LayoutDashboard,
        badge: null
      },
      {
        id: 'tracking',
        label: 'Bản Đồ 3D Giám Sát Real-Time',
        shortLabel: 'Bản Đồ 3D',
        icon: Navigation,
        badge: 'LIVE'
      },
      {
        id: 'containers',
        label: 'Danh Sách & Viễn Thông Container',
        shortLabel: 'DS Container',
        icon: Box,
        badge: 'cont'
      },
      {
        id: 'drivers',
        label: 'Quản Lý Đội Ngũ Người Lái Xe',
        shortLabel: 'QL Tài Xế',
        icon: Users,
        badge: 'drv'
      }
    ]
  },
  {
    group: 'NGHIỆP VỤ THUÊ VẬN TẢI',
    items: [
      {
        id: 'booking',
        label: 'Đặt Thuê Xe & Tối Ưu Lộ Trình',
        shortLabel: 'Đặt Thuê Xe',
        icon: PlusCircle,
        badge: null
      },
      {
        id: 'orders',
        label: 'Quản Lý Vận Đơn & Hợp Đồng',
        shortLabel: 'Quản Lý Đơn',
        icon: Package,
        badge: 'count'
      },
      {
        id: 'contracts',
        label: 'Hợp Đồng B2B & Đối Soát SLA',
        shortLabel: 'Hợp Đồng & SLA',
        icon: FileSignature,
        badge: 'ctr'
      },
      {
        id: 'payments',
        label: 'Thanh Toán & Hóa Đơn VAT',
        shortLabel: 'Thanh Toán',
        icon: CreditCard,
        badge: 'pay'
      }
    ]
  },
  {
    group: 'HẠ TẦNG & DANH MỤC LOGISTICS',
    items: [
      {
        id: 'hubs',
        label: 'Danh Mục Cảng & Trạm Sạc Xanh',
        shortLabel: 'Hạ Tầng Cảng',
        icon: MapPin,
        badge: '7 HUB'
      },
      {
        id: 'fleet',
        label: 'Danh Mục Đội Xe & Chuẩn GLEC',
        shortLabel: 'Đội Xe Chuẩn',
        icon: Truck,
        badge: null
      }
    ]
  },
  {
    group: 'KIỂM TOÁN CARBON & HỒ SƠ',
    items: [
      {
        id: 'carbon',
        label: 'Báo cáo CO₂ tham khảo',
        shortLabel: 'CO₂ khai báo',
        icon: FileCheck2,
        badge: null
      },
      {
        id: 'profile',
        label: 'Hồ Sơ Doanh Nghiệp & Cảnh Báo',
        shortLabel: 'Hồ Sơ B2B',
        icon: Building2,
        badge: null
      }
    ]
  }
];
