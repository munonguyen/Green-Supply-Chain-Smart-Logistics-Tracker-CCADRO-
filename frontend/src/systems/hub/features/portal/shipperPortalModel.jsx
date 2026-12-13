import { Building2, Compass, Lock, ShieldCheck, Truck, Users, Wallet } from 'lucide-react';
import {
  DINHBANG_HANDOVER,
  DINHBANG_HUB,
  DINHBANG_MANIFEST_ITEMS,
  DINHBANG_SHIPPERS
} from '../../shared/hubShipperSeedData';

export const EARTH_RADIUS_KM = 6371.0;

export function calculateHaversineKm(lat1, lng1, lat2, lng2) {
  const toRad = (deg) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return EARTH_RADIUS_KM * c;
}

export const INITIAL_DISTRIBUTION_HUBS = [
  DINHBANG_HUB,
  {
    id: '55555555-5555-4555-8555-555555550001',
    hubCode: 'HUB-AMATA-BH',
    shortName: 'Trụ sở Amata • Biên Hòa',
    hubName: 'Trụ sở Giao nhận Khu vực Amata • Biên Hòa',
    companyName: 'Kerry Cold Chain 3PL',
    externalSystemName: 'Kerry SmartWMS v4 (Hub Biên Hòa)',
    webhookEndpoint: 'https://api.kerry-wms.example.vn/v2/webhooks/ccadro/handover',
    address: 'Đại lộ Amata, P. Long Bình, TP. Biên Hòa, Đồng Nai',
    districtZone: 'Cụm KCN Amata - Long Bình - Tam Hiệp',
    centerLat: 10.9465,
    centerLng: 106.892,
    coverageRadiusKm: 6.5
  },
  {
    id: '55555555-5555-4555-8555-555555550002',
    hubCode: 'HUB-SHTP-Q9',
    shortName: 'Trụ sở SHTP • Quận 9',
    hubName: 'Trụ sở Điều phối Khu Công Nghệ Cao Quận 9 (SHTP)',
    companyName: 'Samsung SDS Logistics WMS',
    externalSystemName: 'SAP EWM 9.5 SHTP Hub',
    webhookEndpoint: 'https://ewm-gateway.sds-vn.example.com/api/inbound/container',
    address: 'Lô I-3B Đường D1, Khu Công Nghệ Cao, TP. Thủ Đức',
    districtZone: 'Cụm SHTP - Tân Phú - Long Thạnh Mỹ',
    centerLat: 10.8552,
    centerLng: 106.785,
    coverageRadiusKm: 6.0
  },
  {
    id: '55555555-5555-4555-8555-555555550003',
    hubCode: 'HUB-VSIP1-BD',
    shortName: 'Trụ sở VSIP 1 • Bình Dương',
    hubName: 'Trụ sở Bưu cục Trung tâm VSIP 1 • Thuận An',
    companyName: 'Gemadept Distribution 3PL',
    externalSystemName: 'Gemadept SmartPort DMS',
    webhookEndpoint: 'https://connect.gemadept.example.vn/webhook/container-arrived',
    address: 'Số 8 Hữu Nghị, KCN VSIP 1, TP. Thuận An, Bình Dương',
    districtZone: 'Cụm VSIP 1 - Bình Hòa - An Phú',
    centerLat: 10.928,
    centerLng: 106.713,
    coverageRadiusKm: 6.0
  },
  {
    id: '55555555-5555-4555-8555-555555550004',
    hubCode: 'HUB-NT2-DN',
    shortName: 'Trụ sở Nhơn Trạch 2 • Đồng Nai',
    hubName: 'Trụ sở Kho Lạnh & Giao nhận Nhơn Trạch 2',
    companyName: 'ViettelPost Cold Chain Hub',
    externalSystemName: 'VTP Fulfillment Core DMS',
    webhookEndpoint: 'https://partner-gw.viettelpost.example.vn/ccadro/epod-sync',
    address: 'Đường 25B, KCN Nhơn Trạch 2, H. Nhơn Trạch, Đồng Nai',
    districtZone: 'Cụm Nhơn Trạch 1 - Nhơn Trạch 2 - Hiệp Phước',
    centerLat: 10.736,
    centerLng: 106.879,
    coverageRadiusKm: 7.0
  }
];

export const INITIAL_HUB_LOCAL_SHIPPERS = [
  ...DINHBANG_SHIPPERS,
  {
    id: '66666666-6666-4666-8666-666666660101',
    shipperCode: 'SHP-BH-101',
    hubCode: 'HUB-AMATA-BH',
    fullName: 'Đặng Quốc Bảo',
    phone: '0902 418 229',
    vehicleType: 'Xe Van Lạnh EV 1.5T',
    vehiclePlate: '60C-192.45',
    assignedZoneName: 'Phân khu Bắc KCN Amata & Kho Lạnh Long Bình',
    assignedLat: 10.952,
    assignedLng: 106.8965,
    coverageRadiusKm: 2.2,
    currentLat: 10.9508,
    currentLng: 106.8952,
    coldChainCapable: true,
    maxCapacityKg: 1500,
    currentLoadKg: 240,
    activeItemCount: 1,
    shiftStatus: 'AVAILABLE',
    rating: 4.96
  },
  {
    id: '66666666-6666-4666-8666-666666660102',
    shipperCode: 'SHP-BH-102',
    hubCode: 'HUB-AMATA-BH',
    fullName: 'Võ Minh Khang',
    phone: '0908 773 910',
    vehicleType: 'Xe Van Lạnh EV 1.5T',
    vehiclePlate: '60C-338.12',
    assignedZoneName: 'Phân khu Nam Amata & Cụm Thương Mại Tam Hiệp',
    assignedLat: 10.9385,
    assignedLng: 106.8845,
    coverageRadiusKm: 2.4,
    currentLat: 10.9396,
    currentLng: 106.8858,
    coldChainCapable: true,
    maxCapacityKg: 1500,
    currentLoadKg: 180,
    activeItemCount: 1,
    shiftStatus: 'AVAILABLE',
    rating: 4.91
  },
  {
    id: '66666666-6666-4666-8666-666666660103',
    shipperCode: 'SHP-BH-103',
    hubCode: 'HUB-AMATA-BH',
    fullName: 'Huỳnh Gia Huy',
    phone: '0933 612 804',
    vehicleType: 'Xe Tải Nhẹ EV 2.0T',
    vehiclePlate: '60C-510.88',
    assignedZoneName: 'Phân khu Đông Amata & Khu Công Nghiệp Loteco',
    assignedLat: 10.944,
    assignedLng: 106.906,
    coverageRadiusKm: 2.5,
    currentLat: 10.9451,
    currentLng: 106.9044,
    coldChainCapable: false,
    maxCapacityKg: 2000,
    currentLoadKg: 320,
    activeItemCount: 1,
    shiftStatus: 'AVAILABLE',
    rating: 4.88
  },
  {
    id: '66666666-6666-4666-8666-666666660201',
    shipperCode: 'SHP-Q9-201',
    hubCode: 'HUB-SHTP-Q9',
    fullName: 'Trương Hoàng Phúc',
    phone: '0919 304 512',
    vehicleType: 'Xe Van Chống Tĩnh Điện & Lạnh 1.5T',
    vehiclePlate: '51D-819.20',
    assignedZoneName: 'Phân khu Bán dẫn & Điện tử Lõi SHTP (Đường D1 - D2)',
    assignedLat: 10.8588,
    assignedLng: 106.7885,
    coverageRadiusKm: 2.0,
    currentLat: 10.8579,
    currentLng: 106.7878,
    coldChainCapable: true,
    maxCapacityKg: 1500,
    currentLoadKg: 150,
    activeItemCount: 1,
    shiftStatus: 'AVAILABLE',
    rating: 4.98
  },
  {
    id: '66666666-6666-4666-8666-666666660202',
    shipperCode: 'SHP-Q9-202',
    hubCode: 'HUB-SHTP-Q9',
    fullName: 'Lâm Tấn Phát',
    phone: '0977 821 440',
    vehicleType: 'Xe Tải Nhẹ EV 2.0T',
    vehiclePlate: '51D-902.11',
    assignedZoneName: 'Phân khu R&D Nam SHTP & Cụm Kho ngoại quan Phú Hữu',
    assignedLat: 10.8465,
    assignedLng: 106.781,
    coverageRadiusKm: 2.5,
    currentLat: 10.8472,
    currentLng: 106.7821,
    coldChainCapable: false,
    maxCapacityKg: 2000,
    currentLoadKg: 280,
    activeItemCount: 1,
    shiftStatus: 'AVAILABLE',
    rating: 4.92
  },
  {
    id: '66666666-6666-4666-8666-666666660203',
    shipperCode: 'SHP-Q9-203',
    hubCode: 'HUB-SHTP-Q9',
    fullName: 'Phan Thanh Tùng',
    phone: '0904 115 678',
    vehicleType: 'Xe Van Lạnh EV 1.5T',
    vehiclePlate: '51D-774.66',
    assignedZoneName: 'Phân khu Đông SHTP & Khu Công Nghệ Long Thạnh Mỹ',
    assignedLat: 10.853,
    assignedLng: 106.7985,
    coverageRadiusKm: 2.3,
    currentLat: 10.8525,
    currentLng: 106.7972,
    coldChainCapable: true,
    maxCapacityKg: 1500,
    currentLoadKg: 90,
    activeItemCount: 0,
    shiftStatus: 'AVAILABLE',
    rating: 4.94
  },
  {
    id: '66666666-6666-4666-8666-666666660301',
    shipperCode: 'SHP-BD-301',
    hubCode: 'HUB-VSIP1-BD',
    fullName: 'Nguyễn Thành Đạt',
    phone: '0938 920 115',
    vehicleType: 'Xe Tải Nhẹ EV 2.0T',
    vehiclePlate: '61C-612.09',
    assignedZoneName: 'Tuyến Đại lộ Tự Do - Trung tâm KCN VSIP 1',
    assignedLat: 10.9315,
    assignedLng: 106.7165,
    coverageRadiusKm: 2.2,
    currentLat: 10.9308,
    currentLng: 106.7158,
    coldChainCapable: false,
    maxCapacityKg: 2000,
    currentLoadKg: 480,
    activeItemCount: 1,
    shiftStatus: 'AVAILABLE',
    rating: 4.95
  },
  {
    id: '66666666-6666-4666-8666-666666660302',
    shipperCode: 'SHP-BD-302',
    hubCode: 'HUB-VSIP1-BD',
    fullName: 'Bùi Tuấn Kiệt',
    phone: '0963 440 289',
    vehicleType: 'Xe Van Lạnh EV 1.5T',
    vehiclePlate: '61C-705.41',
    assignedZoneName: 'Tuyến Nam VSIP 1 - Cụm Kho Lạnh & Siêu thị Bình Hòa',
    assignedLat: 10.921,
    assignedLng: 106.708,
    coverageRadiusKm: 2.4,
    currentLat: 10.9218,
    currentLng: 106.7091,
    coldChainCapable: true,
    maxCapacityKg: 1500,
    currentLoadKg: 390,
    activeItemCount: 1,
    shiftStatus: 'AVAILABLE',
    rating: 4.93
  },
  {
    id: '66666666-6666-4666-8666-666666660303',
    shipperCode: 'SHP-BD-303',
    hubCode: 'HUB-VSIP1-BD',
    fullName: 'Đỗ Hoàng Duy',
    phone: '0915 608 332',
    vehicleType: 'Xe Tải Nhẹ EV 2.0T',
    vehiclePlate: '61C-819.77',
    assignedZoneName: 'Tuyến Bắc VSIP 1 - Cụm Logistics An Phú & Việt Hương',
    assignedLat: 10.937,
    assignedLng: 106.723,
    coverageRadiusKm: 2.5,
    currentLat: 10.9362,
    currentLng: 106.7219,
    coldChainCapable: false,
    maxCapacityKg: 2000,
    currentLoadKg: 480,
    activeItemCount: 1,
    shiftStatus: 'AVAILABLE',
    rating: 4.89
  },
  {
    id: '66666666-6666-4666-8666-666666660401',
    shipperCode: 'SHP-DN-401',
    hubCode: 'HUB-NT2-DN',
    fullName: 'Lý Minh Quân',
    phone: '0909 514 820',
    vehicleType: 'Xe Van Lạnh EV 1.5T',
    vehiclePlate: '60C-881.20',
    assignedZoneName: 'Phân khu Lạnh Trung tâm KCN Nhơn Trạch 2 (Đường 25B)',
    assignedLat: 10.7395,
    assignedLng: 106.8825,
    coverageRadiusKm: 2.5,
    currentLat: 10.7388,
    currentLng: 106.8819,
    coldChainCapable: true,
    maxCapacityKg: 1500,
    currentLoadKg: 0,
    activeItemCount: 0,
    shiftStatus: 'AVAILABLE',
    rating: 4.97
  },
  {
    id: '66666666-6666-4666-8666-666666660402',
    shipperCode: 'SHP-DN-402',
    hubCode: 'HUB-NT2-DN',
    fullName: 'Châu Gia Bảo',
    phone: '0984 239 711',
    vehicleType: 'Xe Van Lạnh EV 1.5T',
    vehiclePlate: '60C-912.64',
    assignedZoneName: 'Phân khu Nam Nhơn Trạch 2 & Cụm Chế biến Thực phẩm',
    assignedLat: 10.729,
    assignedLng: 106.873,
    coverageRadiusKm: 2.5,
    currentLat: 10.7301,
    currentLng: 106.8742,
    coldChainCapable: true,
    maxCapacityKg: 1500,
    currentLoadKg: 0,
    activeItemCount: 0,
    shiftStatus: 'AVAILABLE',
    rating: 4.94
  },
  {
    id: '66666666-6666-4666-8666-666666660403',
    shipperCode: 'SHP-DN-403',
    hubCode: 'HUB-NT2-DN',
    fullName: 'Mai Xuân Trường',
    phone: '0937 190 543',
    vehicleType: 'Xe Tải Nhẹ EV 2.0T',
    vehiclePlate: '60C-740.18',
    assignedZoneName: 'Phân khu Đông Nhơn Trạch & Tuyến Cảng Phước An',
    assignedLat: 10.742,
    assignedLng: 106.891,
    coverageRadiusKm: 2.8,
    currentLat: 10.7412,
    currentLng: 106.8901,
    coldChainCapable: false,
    maxCapacityKg: 2000,
    currentLoadKg: 0,
    activeItemCount: 0,
    shiftStatus: 'AVAILABLE',
    rating: 4.9
  }
];

export const INITIAL_MANIFEST_ITEMS = [
  ...DINHBANG_MANIFEST_ITEMS,
  {
    id: '77777777-7777-4777-8777-777777770101',
    itemCode: 'WB-AMATA-8192-01',
    containerCode: 'TCKU-781920-4',
    shipmentCode: 'SHP-2026-8192',
    hubCode: 'HUB-AMATA-BH',
    cargoName: 'Lô Tôm Sú Đông Lạnh IQF Minh Phú (32 Thùng Bảo Ôn)',
    cargoCategory: 'COLD_FROZEN',
    consigneeName: 'Nhà máy Chế biến Thủy sản CP Bắc Amata',
    consigneePhone: '0251 3891 204',
    deliveryAddress: 'Lô 12 Đường số 3, Khu Bắc KCN Amata, P. Long Bình, Biên Hòa',
    deliveryZoneName: 'Phân khu Bắc KCN Amata & Kho Lạnh Long Bình',
    deliveryLat: 10.9532,
    deliveryLng: 106.8978,
    weightKg: 420,
    parcelCount: 32,
    requiredTempC: -18.0,
    requiresColdChain: true,
    slaWindow: 'Trước 14:30 hôm nay',
    dispatchStatus: 'IN_CONTAINER',
    assignedShipperCode: null,
    assignedShipperName: null,
    proximityDistanceKm: null,
    matchScore: null,
    dispatchReason: null
  },
  {
    id: '77777777-7777-4777-8777-777777770102',
    itemCode: 'WB-AMATA-8192-02',
    containerCode: 'TCKU-781920-4',
    shipmentCode: 'SHP-2026-8192',
    hubCode: 'HUB-AMATA-BH',
    cargoName: 'Phi lê Cá Hồi Tươi Chilled & Hải sản Cao cấp (24 Kiện)',
    cargoCategory: 'COLD_CHILLED',
    consigneeName: 'Trung tâm Phân phối Lotte Mart Nam Amata - Tam Hiệp',
    consigneePhone: '0251 3892 550',
    deliveryAddress: 'Khu Thương mại Nam Amata, P. Tam Hiệp, TP. Biên Hòa',
    deliveryZoneName: 'Phân khu Nam Amata & Cụm Thương Mại Tam Hiệp',
    deliveryLat: 10.9372,
    deliveryLng: 106.8832,
    weightKg: 340,
    parcelCount: 24,
    requiredTempC: -12.0,
    requiresColdChain: true,
    slaWindow: 'Trước 15:00 hôm nay',
    dispatchStatus: 'IN_CONTAINER',
    assignedShipperCode: null,
    assignedShipperName: null,
    proximityDistanceKm: null,
    matchScore: null,
    dispatchReason: null
  },
  {
    id: '77777777-7777-4777-8777-777777770103',
    itemCode: 'WB-AMATA-8192-03',
    containerCode: 'TCKU-781920-4',
    shipmentCode: 'SHP-2026-8192',
    hubCode: 'HUB-AMATA-BH',
    cargoName: 'Bao bì Thực phẩm Khô & Thùng Carton Cách Nhiệt (18 Pallet)',
    cargoCategory: 'FMCG_DRY',
    consigneeName: 'Kho Đóng gói Xuất khẩu Nestlé Đông Amata (Loteco)',
    consigneePhone: '0251 3895 771',
    deliveryAddress: 'Đường số 9, Phân khu Đông Amata - Loteco, TP. Biên Hòa',
    deliveryZoneName: 'Phân khu Đông Amata & Khu Công Nghiệp Loteco',
    deliveryLat: 10.9452,
    deliveryLng: 106.9072,
    weightKg: 360,
    parcelCount: 18,
    requiredTempC: 22.0,
    requiresColdChain: false,
    slaWindow: 'Trước 16:00 hôm nay',
    dispatchStatus: 'IN_CONTAINER',
    assignedShipperCode: null,
    assignedShipperName: null,
    proximityDistanceKm: null,
    matchScore: null,
    dispatchReason: null
  },
  {
    id: '77777777-7777-4777-8777-777777770201',
    itemCode: 'WB-SHTP-4920-01',
    containerCode: 'MSKU-492018-7',
    shipmentCode: 'SHP-2026-4920',
    hubCode: 'HUB-SHTP-Q9',
    cargoName: 'Khay Wafer Bán dẫn & Cảm biến Quang học (15 Kiện ESD)',
    cargoCategory: 'HIGH_VALUE_TECH',
    consigneeName: 'Nhà máy Intel Products Vietnam - Phân khu Lõi D1',
    consigneePhone: '028 3736 2200',
    deliveryAddress: 'Lô I-2 Đường D1, Khu Công Nghệ Cao Quận 9, TP. Thủ Đức',
    deliveryZoneName: 'Phân khu Bán dẫn & Điện tử Lõi SHTP (Đường D1 - D2)',
    deliveryLat: 10.8595,
    deliveryLng: 106.7892,
    weightKg: 290,
    parcelCount: 15,
    requiredTempC: 20.0,
    requiresColdChain: true,
    slaWindow: 'Ưu tiên SLA 60 phút',
    dispatchStatus: 'IN_CONTAINER',
    assignedShipperCode: null,
    assignedShipperName: null,
    proximityDistanceKm: null,
    matchScore: null,
    dispatchReason: null
  },
  {
    id: '77777777-7777-4777-8777-777777770202',
    itemCode: 'WB-SHTP-4920-02',
    containerCode: 'MSKU-492018-7',
    shipmentCode: 'SHP-2026-4920',
    hubCode: 'HUB-SHTP-Q9',
    cargoName: 'Linh kiện Bo mạch Điện tử & Vỏ Thiết bị Tự động hóa (22 Thùng)',
    cargoCategory: 'FMCG_DRY',
    consigneeName: 'Trung tâm R&D Nidec Nam SHTP',
    consigneePhone: '028 3736 0911',
    deliveryAddress: 'Lô E-4 Đường D9, Phân khu Nam SHTP, TP. Thủ Đức',
    deliveryZoneName: 'Phân khu R&D Nam SHTP & Cụm Kho ngoại quan Phú Hữu',
    deliveryLat: 10.8458,
    deliveryLng: 106.7802,
    weightKg: 330,
    parcelCount: 22,
    requiredTempC: 24.0,
    requiresColdChain: false,
    slaWindow: 'Trước 15:30 hôm nay',
    dispatchStatus: 'IN_CONTAINER',
    assignedShipperCode: null,
    assignedShipperName: null,
    proximityDistanceKm: null,
    matchScore: null,
    dispatchReason: null
  },
  {
    id: '77777777-7777-4777-8777-777777770203',
    itemCode: 'WB-SHTP-4920-03',
    containerCode: 'MSKU-492018-7',
    shipmentCode: 'SHP-2026-4920',
    hubCode: 'HUB-SHTP-Q9',
    cargoName: 'Hóa chất Bán dẫn Tinh khiết Bảo quản Lạnh (12 Bình Chuyên Dụng)',
    cargoCategory: 'COLD_CHILLED',
    consigneeName: 'Nhà máy Samsung HCMC CE Complex (Đông SHTP)',
    consigneePhone: '028 3736 8888',
    deliveryAddress: 'Lô I-11 Đường D15, Phân khu Đông SHTP, P. Long Thạnh Mỹ',
    deliveryZoneName: 'Phân khu Đông SHTP & Khu Công Nghệ Long Thạnh Mỹ',
    deliveryLat: 10.8538,
    deliveryLng: 106.7995,
    weightKg: 240,
    parcelCount: 12,
    requiredTempC: 8.0,
    requiresColdChain: true,
    slaWindow: 'Trước 14:45 hôm nay',
    dispatchStatus: 'IN_CONTAINER',
    assignedShipperCode: null,
    assignedShipperName: null,
    proximityDistanceKm: null,
    matchScore: null,
    dispatchReason: null
  },
  {
    id: '77777777-7777-4777-8777-777777770301',
    itemCode: 'WB-VSIP-8219-01',
    containerCode: 'CMAU-821903-2',
    shipmentCode: 'SHP-2026-8219',
    hubCode: 'HUB-VSIP1-BD',
    cargoName: 'Lô Hàng Tiêu Dùng Nhanh P&G (40 Thùng Master Carton)',
    cargoCategory: 'FMCG_DRY',
    consigneeName: 'Kho Phân Phối Trung Tâm P&G Đông Dương - Đại lộ Tự Do',
    consigneePhone: '0274 3743 880',
    deliveryAddress: 'Số 14 Đại lộ Tự Do, KCN VSIP 1, TP. Thuận An, Bình Dương',
    deliveryZoneName: 'Tuyến Đại lộ Tự Do - Trung tâm KCN VSIP 1',
    deliveryLat: 10.9324,
    deliveryLng: 106.7174,
    weightKg: 480,
    parcelCount: 40,
    requiredTempC: 25.0,
    requiresColdChain: false,
    slaWindow: 'Đang giao trong ca chiều',
    dispatchStatus: 'ASSIGNED_TO_SHIPPER',
    assignedShipperCode: 'SHP-BD-301',
    assignedShipperName: 'Nguyễn Thành Đạt',
    proximityDistanceKm: 0.14,
    matchScore: 98.2,
    dispatchReason:
      'Gần vị trí phân công nhất (0.14 km) • Thuộc Tuyến Đại lộ Tự Do - Trung tâm KCN VSIP 1'
  },
  {
    id: '77777777-7777-4777-8777-777777770302',
    itemCode: 'WB-VSIP-8219-02',
    containerCode: 'CMAU-821903-2',
    shipmentCode: 'SHP-2026-8219',
    hubCode: 'HUB-VSIP1-BD',
    cargoName: 'Sữa Tươi & Chế phẩm Dinh dưỡng Bảo Ôn (28 Khay Lạnh)',
    cargoCategory: 'COLD_CHILLED',
    consigneeName: 'Siêu thị AEON Canary & Cụm Kho Lạnh Bình Hòa',
    consigneePhone: '0274 3763 655',
    deliveryAddress: 'Đại lộ Bình Dương, Khu Nam VSIP 1, P. Bình Hòa, Thuận An',
    deliveryZoneName: 'Tuyến Nam VSIP 1 - Cụm Kho Lạnh & Siêu thị Bình Hòa',
    deliveryLat: 10.9201,
    deliveryLng: 106.7072,
    weightKg: 390,
    parcelCount: 28,
    requiredTempC: 4.0,
    requiresColdChain: true,
    slaWindow: 'Ưu tiên chuỗi lạnh 4°C',
    dispatchStatus: 'OUT_FOR_DELIVERY',
    assignedShipperCode: 'SHP-BD-302',
    assignedShipperName: 'Bùi Tuấn Kiệt',
    proximityDistanceKm: 0.13,
    matchScore: 98.5,
    dispatchReason:
      'Gần vị trí phân công nhất (0.13 km) • Đạt chuẩn Xe Van Lạnh bảo ôn • Tuyến Nam VSIP 1'
  },
  {
    id: '77777777-7777-4777-8777-777777770303',
    itemCode: 'WB-VSIP-8219-03',
    containerCode: 'CMAU-821903-2',
    shipmentCode: 'SHP-2026-8219',
    hubCode: 'HUB-VSIP1-BD',
    cargoName: 'Nguyên liệu Đóng gói & Nhựa Kỹ thuật (30 Kiện)',
    cargoCategory: 'FMCG_DRY',
    consigneeName: 'Nhà máy Bao bì Tân Tiến Bắc VSIP 1 - An Phú',
    consigneePhone: '0274 3711 402',
    deliveryAddress: 'Đường số 6, Khu Bắc VSIP 1 - Giáp An Phú, Thuận An',
    deliveryZoneName: 'Tuyến Bắc VSIP 1 - Cụm Logistics An Phú & Việt Hương',
    deliveryLat: 10.9378,
    deliveryLng: 106.7239,
    weightKg: 480,
    parcelCount: 30,
    requiredTempC: 25.0,
    requiresColdChain: false,
    slaWindow: 'Trước 16:30 hôm nay',
    dispatchStatus: 'ASSIGNED_TO_SHIPPER',
    assignedShipperCode: 'SHP-BD-303',
    assignedShipperName: 'Đỗ Hoàng Duy',
    proximityDistanceKm: 0.13,
    matchScore: 98.3,
    dispatchReason: 'Gần vị trí phân công nhất (0.13 km) • Thuộc Tuyến Bắc VSIP 1 - An Phú'
  },
  {
    id: '77777777-7777-4777-8777-777777770401',
    itemCode: 'WB-NT2-6192-01',
    containerCode: 'CCLU-619284-5',
    shipmentCode: 'SHP-2026-6192',
    hubCode: 'HUB-NT2-DN',
    cargoName: 'Hải sản Xuất khẩu Đông Lạnh Sâu (-18°C • 26 Thùng)',
    cargoCategory: 'COLD_FROZEN',
    consigneeName: 'Kho Lạnh Thực phẩm Quốc tế Trung tâm Nhơn Trạch 2',
    consigneePhone: '0251 3569 112',
    deliveryAddress: 'Lô B2 Đường 25B, KCN Nhơn Trạch 2, H. Nhơn Trạch',
    deliveryZoneName: 'Phân khu Lạnh Trung tâm KCN Nhơn Trạch 2 (Đường 25B)',
    deliveryLat: 10.7402,
    deliveryLng: 106.8831,
    weightKg: 350,
    parcelCount: 26,
    requiredTempC: -18.0,
    requiresColdChain: true,
    slaWindow: 'Đã hoàn tất đúng SLA',
    dispatchStatus: 'DELIVERED_POD',
    assignedShipperCode: 'SHP-DN-401',
    assignedShipperName: 'Lý Minh Quân',
    proximityDistanceKm: 0.1,
    matchScore: 99.0,
    dispatchReason: 'Gần vị trí phân công nhất (0.10 km) • Đã ký nhận POD tại Kho Lạnh Đường 25B',
    recipientPodName: 'Kho Lạnh Quốc tế Nhơn Trạch 2 (Đã ký POD)'
  },
  {
    id: '77777777-7777-4777-8777-777777770402',
    itemCode: 'WB-NT2-6192-02',
    containerCode: 'CCLU-619284-5',
    shipmentCode: 'SHP-2026-6192',
    hubCode: 'HUB-NT2-DN',
    cargoName: 'Nguyên liệu Chế biến Thực phẩm Lạnh (20 Thùng)',
    cargoCategory: 'COLD_CHILLED',
    consigneeName: 'Nhà máy Thực phẩm Ajinomoto Nam Nhơn Trạch 2',
    consigneePhone: '0251 3569 408',
    deliveryAddress: 'Đường số 7, Phân khu Nam KCN Nhơn Trạch 2, Đồng Nai',
    deliveryZoneName: 'Phân khu Nam Nhơn Trạch 2 & Cụm Chế biến Thực phẩm',
    deliveryLat: 10.7284,
    deliveryLng: 106.8722,
    weightKg: 290,
    parcelCount: 20,
    requiredTempC: -10.0,
    requiresColdChain: true,
    slaWindow: 'Đã hoàn tất đúng SLA',
    dispatchStatus: 'DELIVERED_POD',
    assignedShipperCode: 'SHP-DN-402',
    assignedShipperName: 'Châu Gia Bảo',
    proximityDistanceKm: 0.11,
    matchScore: 98.8,
    dispatchReason: 'Gần vị trí phân công nhất (0.11 km) • Đã ký nhận POD tại Khu Nam Nhơn Trạch 2',
    recipientPodName: 'Ajinomoto Nam Nhơn Trạch 2 (Đã ký POD)'
  },
  {
    id: '77777777-7777-4777-8777-777777770403',
    itemCode: 'WB-NT2-6192-03',
    containerCode: 'CCLU-619284-5',
    shipmentCode: 'SHP-2026-6192',
    hubCode: 'HUB-NT2-DN',
    cargoName: 'Vật tư Đóng gói & Pallet Nhựa Xuất khẩu (15 Kiện)',
    cargoCategory: 'FMCG_DRY',
    consigneeName: 'Trung tâm Logistics Đông Nhơn Trạch - Phước An',
    consigneePhone: '0251 3569 890',
    deliveryAddress: 'Đường Tôn Đức Thắng nối dài, Đông Nhơn Trạch, Đồng Nai',
    deliveryZoneName: 'Phân khu Đông Nhơn Trạch & Tuyến Cảng Phước An',
    deliveryLat: 10.7428,
    deliveryLng: 106.8918,
    weightKg: 300,
    parcelCount: 15,
    requiredTempC: 24.0,
    requiresColdChain: false,
    slaWindow: 'Đã hoàn tất đúng SLA',
    dispatchStatus: 'DELIVERED_POD',
    assignedShipperCode: 'SHP-DN-403',
    assignedShipperName: 'Mai Xuân Trường',
    proximityDistanceKm: 0.12,
    matchScore: 98.6,
    dispatchReason: 'Gần vị trí phân công nhất (0.12 km) • Đã ký nhận POD tại Khu Đông Nhơn Trạch',
    recipientPodName: 'Logistics Đông Nhơn Trạch (Đã ký POD)'
  }
];

export const INITIAL_THIRD_PARTY_HANDOVERS = [
  DINHBANG_HANDOVER,
  {
    id: '44444444-4444-4444-8444-444444440001',
    containerCode: 'TCKU-781920-4',
    shipmentCode: 'SHP-2026-8192',
    hubCode: 'HUB-AMATA-BH',
    destinationHub: 'KCN Amata Biên Hòa • Kho Lạnh Trung Tâm',
    shipperCompany: 'Kerry Cold Chain 3PL',
    externalSystemName: 'Kerry SmartWMS v4',
    externalTrackingRef: '3PL-AMATA-8192',
    webhookEndpoint: 'https://api.kerry-wms.example.vn/v2/webhooks/ccadro/handover',
    dockGate: 'Cổng B • Dock Lạnh D-04',
    handoverStatus: 'AWAITING_ARRIVAL',
    manifestParcelCount: 3,
    manifestTotalWeightKg: 1120,
    manifestIngested: false,
    driverCode: 'DRV-FC-001',
    driverName: 'Nguyễn Văn Hùng',
    driverPhone: '0903 812 456',
    vehiclePlate: '51C-888.99',
    etaMinutes: 32,
    tempC: -18.4,
    eSealNumber: 'VN-CUST-819204',
    epodSignedBy: null,
    epodSignatureHash: null,
    lastSyncStatus: 'SUBSCRIBED',
    lastSyncPayload: null,
    lastSyncedAt: new Date(Date.now() - 12 * 60000).toISOString()
  },
  {
    id: '44444444-4444-4444-8444-444444440002',
    containerCode: 'MSKU-492018-7',
    shipmentCode: 'SHP-2026-4920',
    hubCode: 'HUB-SHTP-Q9',
    destinationHub: 'Khu Công Nghệ Cao Quận 9 (SHTP)',
    shipperCompany: 'Samsung SDS Logistics WMS',
    externalSystemName: 'SAP EWM 9.5 SHTP',
    externalTrackingRef: 'SHTP-INB-4920',
    webhookEndpoint: 'https://ewm-gateway.sds-vn.example.com/api/inbound/container',
    dockGate: 'Gate 2 • Ramp ESD-02',
    handoverStatus: 'AWAITING_ARRIVAL',
    manifestParcelCount: 3,
    manifestTotalWeightKg: 860,
    manifestIngested: false,
    driverCode: 'DRV-FC-002',
    driverName: 'Lê Minh Khôi',
    driverPhone: '0908 551 209',
    vehiclePlate: '51C-704.33',
    etaMinutes: 24,
    tempC: 21.5,
    eSealNumber: 'VN-CUST-492018',
    epodSignedBy: null,
    epodSignatureHash: null,
    lastSyncStatus: 'SUBSCRIBED',
    lastSyncPayload: null,
    lastSyncedAt: new Date(Date.now() - 8 * 60000).toISOString()
  },
  {
    id: '44444444-4444-4444-8444-444444440003',
    containerCode: 'CMAU-821903-2',
    shipmentCode: 'SHP-2026-8219',
    hubCode: 'HUB-VSIP1-BD',
    destinationHub: 'KCN VSIP 1 Thuận An, Bình Dương',
    shipperCompany: 'Gemadept Distribution 3PL',
    externalSystemName: 'Gemadept SmartPort API',
    externalTrackingRef: 'GMD-VSIP-8219',
    webhookEndpoint: 'https://connect.gemadept.example.vn/webhook/container-arrived',
    dockGate: 'Bay 07 • Inbound FMCG',
    handoverStatus: 'AT_GATE_DOCKED',
    manifestParcelCount: 3,
    manifestTotalWeightKg: 1350,
    manifestIngested: true,
    driverCode: 'DRV-FC-003',
    driverName: 'Trần Hoàng Nam',
    driverPhone: '0914 720 881',
    vehiclePlate: '51D-662.18',
    etaMinutes: 5,
    tempC: 24.0,
    eSealNumber: 'VN-CUST-821903',
    epodSignedBy: null,
    epodSignatureHash: null,
    lastSyncStatus: 'AUTO_DISPATCHED_BY_PROXIMITY',
    lastSyncPayload:
      '{"event":"CONTAINER_MANIFEST_INGESTED_TO_HUB","containerCode":"CMAU-821903-2","hubCode":"HUB-VSIP1-BD","itemCount":3}',
    lastSyncedAt: new Date(Date.now() - 3 * 60000).toISOString()
  },
  {
    id: '44444444-4444-4444-8444-444444440004',
    containerCode: 'CCLU-619284-5',
    shipmentCode: 'SHP-2026-6192',
    hubCode: 'HUB-NT2-DN',
    destinationHub: 'KCN Nhơn Trạch 2, Đồng Nai',
    shipperCompany: 'ViettelPost Cold Chain Hub',
    externalSystemName: 'VTP Fulfillment Core',
    externalTrackingRef: 'VTP-NT2-6192',
    webhookEndpoint: 'https://partner-gw.viettelpost.example.vn/ccadro/epod-sync',
    dockGate: 'Dock Lạnh C-01',
    handoverStatus: 'SYNCED_3PL',
    manifestParcelCount: 3,
    manifestTotalWeightKg: 940,
    manifestIngested: true,
    driverCode: 'DRV-FC-004',
    driverName: 'Phạm Quốc Tuấn',
    driverPhone: '0989 341 612',
    vehiclePlate: '61C-419.52',
    etaMinutes: 0,
    tempC: -18.2,
    eSealNumber: 'VN-CUST-619284',
    epodSignedBy: 'Nguyễn Minh Tuấn (Thủ kho 3PL Nhơn Trạch)',
    epodSignatureHash: 'SHA256:9f84b1c208aa34d1',
    lastSyncStatus: 'SYNCED_3PL',
    lastSyncPayload:
      '{"event":"CONTAINER_HANDOVER_UPDATE","containerCode":"CCLU-619284-5","externalRef":"VTP-NT2-6192","system":"VTP Fulfillment Core","dockGate":"Dock Lạnh C-01","status":"SYNCED_3PL"}',
    lastSyncedAt: new Date(Date.now() - 45 * 60000).toISOString()
  }
];

export const HANDOVER_STATUS_META = {
  AWAITING_ARRIVAL: {
    label: 'Container đang tới Trụ sở',
    color: '#0284c7',
    bg: 'rgba(2, 132, 199, 0.14)'
  },
  AT_GATE_DOCKED: {
    label: 'Đã cập Trụ sở • Đã nhận Manifest',
    color: '#d97706',
    bg: 'rgba(245, 158, 11, 0.15)'
  },
  UNLOADING: { label: 'Đang xả hàng tại Trụ sở', color: '#7c3aed', bg: 'rgba(124, 58, 237, 0.14)' },
  HANDED_OVER_EPOD: {
    label: 'Trụ sở đã ký nhận Container',
    color: '#059669',
    bg: 'rgba(16, 185, 129, 0.15)'
  },
  SYNCED_3PL: {
    label: 'Hoàn tất giao & Đồng bộ 3PL',
    color: '#059669',
    bg: 'rgba(16, 185, 129, 0.16)'
  }
};

export const DISPATCH_STATUS_META = {
  IN_CONTAINER: {
    label: 'Nằm trong Container (Chưa gửi sang Trụ sở)',
    shortLabel: 'Chờ gửi Trụ sở',
    color: '#64748b',
    bg: 'rgba(100, 116, 139, 0.14)'
  },
  SYNCED_TO_HUB: {
    label: 'Đã gửi dữ liệu sang Trụ sở (Chờ chia Shipper)',
    shortLabel: 'Chờ chia Shipper',
    color: '#d97706',
    bg: 'rgba(245, 158, 11, 0.16)'
  },
  ASSIGNED_TO_SHIPPER: {
    label: 'Đã phân công Shipper gần vị trí nhất',
    shortLabel: 'Đã chia Shipper',
    color: '#0284c7',
    bg: 'rgba(2, 132, 199, 0.15)'
  },
  OUT_FOR_DELIVERY: {
    label: 'Shipper đang giao tới điểm nhận',
    shortLabel: 'Đang đi giao',
    color: '#7c3aed',
    bg: 'rgba(124, 58, 237, 0.15)'
  },
  NDR_RESCHEDULED: {
    label: 'Giao không thành công — Hẹn giao lại',
    shortLabel: 'Hẹn giao lại',
    color: '#dc2626',
    bg: 'rgba(239, 68, 68, 0.15)'
  },
  RETURN_PENDING: {
    label: 'Chờ hoàn về Bưu cục',
    shortLabel: 'Chờ hoàn Hub',
    color: '#ea580c',
    bg: 'rgba(234, 88, 12, 0.15)'
  },
  RETURNED_TO_HUB: {
    label: 'Đã hoàn về Bưu cục — Đã quét trả kho',
    shortLabel: 'Đã trả kho',
    color: '#64748b',
    bg: 'rgba(100, 116, 139, 0.15)'
  },
  DELIVERED_POD: {
    label: 'Shipper đã giao hoàn tất — Có ảnh chứng từ',
    shortLabel: 'Đã giao POD',
    color: '#059669',
    bg: 'rgba(16, 185, 129, 0.16)'
  }
};

export const SHIPPER_SIDEBAR_SECTIONS = [
  {
    group: 'ĐIỀU PHỐI BƯU CỤC & SHIPPER',
    items: [
      {
        id: 'dispatch',
        label: 'Điều phối & POD',
        shortLabel: 'Điều Phối & POD',
        icon: Compass
      },
      {
        id: 'earnings',
        label: 'Thu nhập & Đối soát',
        shortLabel: 'Thu Nhập & Đối Soát',
        icon: Wallet
      },
      {
        id: 'policy',
        label: 'Chính sách & Dải đơn',
        shortLabel: 'Chính Sách & Dải Đơn',
        icon: ShieldCheck
      },
      {
        id: 'shippers',
        label: 'Hồ sơ tài xế',
        shortLabel: 'Hồ Sơ Tài Xế',
        icon: Users
      }
    ]
  },
  {
    group: 'CONTAINER & MẠNG LƯỚI BƯU CỤC',
    items: [
      {
        id: 'containers',
        label: 'Container cập bãi',
        shortLabel: 'Container Cập Bãi',
        icon: Truck
      },
      {
        id: 'hubs',
        label: 'Mạng lưới bưu cục',
        shortLabel: 'Mạng Lưới Bưu Cục',
        icon: Building2,
        allowedRoles: ['ADMIN', 'OPERATOR', 'HUB_MANAGER', 'HUB_AUDITOR']
      },
      {
        id: 'iam',
        label: 'Kho tài khoản & IAM',
        shortLabel: 'Tài Khoản & IAM',
        icon: Lock,
        allowedRoles: ['ADMIN', 'OPERATOR', 'HUB_MANAGER']
      }
    ]
  }
];

export const STORAGE_KEY_HANDOVERS = 'ccadro_third_party_shipper_handovers_v4';
export const STORAGE_KEY_MANIFEST_ITEMS = 'ccadro_hub_manifest_items_v4';
export const STORAGE_KEY_HUB_SHIPPERS = 'ccadro_hub_local_shippers_v4';
export const STORAGE_KEY_TASK_RANGES = 'ccadro_hub_task_ranges_v4';
export const STORAGE_KEY_COD_REMITTANCES = 'ccadro_hub_cod_remittances_v4';

export function loadStoredJson(key, fallback) {
  try {
    const raw = window.localStorage.getItem(key);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed) && parsed.length > 0) return parsed;
    }
  } catch {
    // ignore storage errors
  }
  return fallback;
}

export function saveStoredJson(key, list) {
  try {
    window.localStorage.setItem(key, JSON.stringify(list));
  } catch {
    // ignore storage errors
  }
}
