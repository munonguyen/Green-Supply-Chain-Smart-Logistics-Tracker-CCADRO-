import { pendingBooking, submitShipmentBooking } from '../../../../services/shipmentBooking';
import MonthlyCarbonReport from '../../../operations/features/carbon/MonthlyCarbonReport';
import { AuthenticatedEventSource } from '../../../../utils/AuthenticatedEventSource.js';

import { useRemoteList, useListPage, useListSummary } from '../../../../hooks/usePagedList';
import CompanyRegistrationPanel from '../../shared/CompanyRegistrationPanel';
import { isDrawerViewport, useResponsiveSidebar } from '@/hooks/useResponsiveSidebar';
import { BRAND_NAME } from '@/config/brand';
import React, { useState, useMemo, useEffect, useRef, useCallback } from 'react';
import L from 'leaflet';
import { useNavigate } from 'react-router-dom';
import {
  Award,
  Bell,
  Box,
  Calendar,
  Check,
  Copy,
  CreditCard,
  Database,
  Download,
  Eye,
  EyeOff,
  FileCheck2,
  FileSignature,
  LayoutDashboard,
  Leaf,
  MessageSquare,
  Moon,
  Navigation,
  Package,
  PanelLeftClose,
  PanelLeftOpen,
  PhoneCall,
  PlusCircle,
  RefreshCw,
  Settings,
  ShieldCheck,
  Star,
  Sun,
  Truck,
  UserPlus,
  Users
} from 'lucide-react';
import { useAuth } from '../../../../context/AuthContext';
import { useTheme } from '../../../../context/ThemeContext';
import { api, gatewayUrl } from '../../../../services/api';
import CcadroLogo from '../../../../shared/components/ui/CcadroLogo';
import GrabDriverAvatar from '../../../../shared/components/account/GrabDriverAvatar';
import GrabDriverChatModal from '../../../../shared/chat/GrabDriverChatModal';
import CustomerPaymentModal from '../../shared/CustomerPaymentModal';
import CustomerContractModal from '../../shared/CustomerContractModal';
import {
  confirmCustomerPayment,
  createCustomerContract,
  createCustomerPayment,
  loadCustomerContracts,
  loadCustomerPayments,
  recordCustomerSlaEvent,
  refundCustomerPayment,
  settleCustomerContractWithEpod,
  signCustomerContract,
  triggerWebhookPaymentConfirm
} from '../../../../utils/paymentSync';
import {
  getUnreadCountForViewer,
  loadChatThreadsMap,
  subscribeDriverChat
} from '../../../../utils/driverChatSync';
import {
  getNotificationsForViewer,
  isNotificationUnreadForViewer,
  loadStoredRoleNotifications,
  markNotificationReadForViewer,
  subscribeRoleNotifications
} from '../../../../utils/roleNotificationSync';
import { CountingNumber } from '../../../../shared/effects/CountingNumber';
import UserAccountMenu from '../../../../shared/components/account/UserAccountMenu';
import AccountSettingsModal from '../../../../shared/components/account/AccountSettingsModal';
import SidebarAccountCard from '../../../../shared/components/account/SidebarAccountCard';

import { elasticSearchMatch } from '../../../../utils/elasticSearch';

import { POWERTRAINS } from '../../../public/shared/landingContent';
import { getRealRoadRoute, interpolateRoadPosition } from '../../../../services/roadRoutingService';
import {
  HUB_CORRIDOR_DIRECTORY,
  STANDARD_FLEET_CATALOG,
  calculateDetailedGlecQuote,
  buildRouteCheckpoints
} from '../../../../services/logisticsReferenceData';
import '../../../../styles/landing.css';

import {
  USER_SHIPMENTS_STORAGE_KEY,
  NODE_COORDINATES,
  loadStoredUserShipments,
  saveStoredUserShipments,
  INITIAL_DRIVERS_DIRECTORY,
  loadStoredDriversDirectory,
  saveStoredDriversDirectory,
  SIDEBAR_SECTIONS
} from './customerPortalModel';
import CustomerPortalOverviewPanel from './panels/CustomerPortalOverviewPanel';
import CustomerPortalTrackingPanel from './panels/CustomerPortalTrackingPanel';
import CustomerPortalContainersPanel from './panels/CustomerPortalContainersPanel';
import CustomerPortalDriversPanel from './panels/CustomerPortalDriversPanel';
import LiveCustomerDrivers, { LiveCustomerDriverDialog } from './panels/LiveCustomerDrivers';
import CustomerPortalBookingPanel from './panels/CustomerPortalBookingPanel';
import CustomerPortalOrdersPanel from './panels/CustomerPortalOrdersPanel';
import CustomerPortalHubsPanel from './panels/CustomerPortalHubsPanel';
import CustomerPortalCarbonPanel from './panels/CustomerPortalCarbonPanel';
import CustomerPortalContractsPanel from './panels/CustomerPortalContractsPanel';
import CustomerPortalPaymentsPanel from './panels/CustomerPortalPaymentsPanel';
import CustomerPortalProfilePanel from './panels/CustomerPortalProfilePanel';
export { USER_SHIPMENTS_STORAGE_KEY } from './customerPortalModel';
export { loadStoredUserShipments } from './customerPortalModel';
export default function CustomerPortalPage() {
  const navigate = useNavigate();
  const { user, logout, token, demoIdentity } = useAuth();
  const { isDark, toggleTheme } = useTheme();
  const mapInstanceRef = useRef(null);

  const [activeTab, setActiveTab] = useState('overview');
  const [isSidebarCollapsed, setIsSidebarCollapsed] = useResponsiveSidebar();

  const selectCustomerTab = (tabId) => {
    setActiveTab(tabId);
    if (isDrawerViewport()) {
      setIsSidebarCollapsed(true);
    }
  };
  const [localShipments, setAllShipments] = useState(() => loadStoredUserShipments());
  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [selectedCode, setSelectedCode] = useState(null);
  const [selectedCertificate, setSelectedCertificate] = useState(null);
  const [selectedESealModal, setSelectedESealModal] = useState(null);
  const [selectedIoTModal, setSelectedIoTModal] = useState(null);
  const [selectedDriverModal, setSelectedDriverModal] = useState(null);
  const [driverDirectory, setDriverDirectory] = useState(() => loadStoredDriversDirectory());
  const [driverStatusFilter, setDriverStatusFilter] = useState('ALL'); // 'ALL' | 'ON_TRIP' | 'AVAILABLE' | 'INACTIVE'
  const [driverLicenseFilter, setDriverLicenseFilter] = useState('ALL'); // 'ALL' | 'FC' | 'C'
  const [driverSearch, setDriverSearch] = useState('');
  const [showFullCccd, setShowFullCccd] = useState(false);
  const [copiedPhone, setCopiedPhone] = useState(null);
  const [showAddDriverModal, setShowAddDriverModal] = useState(false);
  const [newDriverForm, setNewDriverForm] = useState({
    fullName: '',
    phone: '',
    driverCode: '',
    licenseNumber: '',
    licenseClass: 'FC',
    licenseExpiryDate: '31/12/2030',
    experienceYears: 5,
    hometown: 'TP. Hồ Chí Minh',
    dateOfBirth: '15/06/1990',
    nationalId: '0790 9001 6420',
    assignedVehiclePlate: '51C-990.12',
    assignedVehicleType: 'Xe đầu kéo điện (EV) • 40T BEV'
  });
  const [assignModalDriver, setAssignModalDriver] = useState(null);
  const [chatModalOpen, setChatModalOpen] = useState(false);
  const [chatTargetDriverCode, setChatTargetDriverCode] = useState('DRV-FC-001');
  const [chatThreads, setChatThreads] = useState(() => loadChatThreadsMap());
  const [driverFeedbackRating, setDriverFeedbackRating] = useState(5);
  const [driverFeedbackSubmitting, setDriverFeedbackSubmitting] = useState(false);
  const [driverFeedbackNote, setDriverFeedbackNote] = useState('');
  const [driverActionNotice, setDriverActionNotice] = useState(null);
  const [containerStatusFilter, setContainerStatusFilter] = useState('ALL'); // 'ALL' | 'IN_TRANSIT' | 'COMPLETED'
  const [containerTypeFilter, setContainerTypeFilter] = useState('ALL');
  const [containerSearch, setContainerSearch] = useState('');
  const [bookingSuccess, setBookingSuccess] = useState(null);
  const [bookingError, setBookingError] = useState('');
  const [bookingBusy, setBookingBusy] = useState(false);
  const bookingLock = useRef(false);
  const [followVehicle, setFollowVehicle] = useState(false);
  const [showNotifPanel, setShowNotifPanel] = useState(false);
  const [openSettings, setOpenSettings] = useState(false);

  // Booking form state with Smart Container IoT hardware options
  const [bookingForm, setBookingForm] = useState({
    originId: 'catlai',
    destinationId: 'vsip',
    containerTypeId: '40_REEFER',
    cargoType: 'Chuỗi lạnh tiêu chuẩn (-18°C)',
    cargoWeightTons: 16,
    powertrainId: 'ev',
    paretoModeId: 'PARETO_BALANCED',
    requireESeal: true,
    requireShockSensor: true,
    requireReeferTelematics: true,
    pickupDate: new Date().toISOString().slice(0, 10),
    pickupTime: '08:30',
    preferredPaymentMethod: 'VIETQR_NAPAS',
    notes: ''
  });

  // Payment & Billing Service states (Port 8088)
  const [linkedPayments, setCustomerPayments] = useState([]);
  const [paymentStatusFilter, setPaymentStatusFilter] = useState('ALL');
  const [paymentSearch, setPaymentSearch] = useState('');
  const [paymentModalState, setPaymentModalState] = useState({
    isOpen: false,
    targetOrder: null,
    targetPayment: null
  });
  const [paymentNotice, setPaymentNotice] = useState(null);

  // B2B Contracts & SLA Settlement states (Port 8088)
  const [linkedContracts, setCustomerContracts] = useState([]);
  const [contractFilter, setContractFilter] = useState('ALL');
  const [contractSearch, setContractSearch] = useState('');
  const [showDeletedOrders, setShowDeletedOrders] = useState(false);
  const [showDeletedContracts, setShowDeletedContracts] = useState(false);
  const [showDeletedPayments, setShowDeletedPayments] = useState(false);
  const [softDeletedIds, setSoftDeletedIds] = useState(() => {
    try {
      const raw = window.localStorage.getItem('ccadro_soft_deleted_cp_v1');
      const parsed = raw ? JSON.parse(raw) : null;
      return {
        contracts: Array.isArray(parsed?.contracts) ? parsed.contracts : [],
        payments: Array.isArray(parsed?.payments) ? parsed.payments : []
      };
    } catch {
      return { contracts: [], payments: [] };
    }
  });
  const [activeContractModal, setActiveContractModal] = useState(null);
  const [contractNotice, setContractNotice] = useState(null);

  const serverLists = Boolean(token) && !demoIdentity;
  const financeCustomer = user?.role === 'CUSTOMER' ? user.customerId : undefined;
  const linkedCompany = user?.role !== 'CUSTOMER' || Boolean(user?.customerId);
  const orderRemote = useRemoteList(
    'shipments',
    {
      ownCustomerId: financeCustomer,
      q: searchQuery,
      status: statusFilter,
      deletedOnly: showDeletedOrders
    },
    { enabled: serverLists && linkedCompany, refreshMs: 30000 }
  );
  const paymentRemote = useRemoteList(
    'payments',
    {
      customerId: financeCustomer,
      q: paymentSearch,
      status: paymentStatusFilter,
      deletedOnly: showDeletedPayments
    },
    { enabled: serverLists && linkedCompany && activeTab === 'payments', refreshMs: 15000 }
  );
  const contractRemote = useRemoteList(
    'contracts',
    {
      customerId: financeCustomer,
      q: contractSearch,
      contractType: ['MASTER_MSA', 'SPOT_TRIP'].includes(contractFilter)
        ? contractFilter
        : undefined,
      status: ['SIGNED_ACTIVE', 'DRAFT', 'SETTLED'].includes(contractFilter)
        ? contractFilter
        : undefined,
      deletedOnly: showDeletedContracts
    },
    { enabled: serverLists && linkedCompany && activeTab === 'contracts', refreshMs: 15000 }
  );
  const containerRemote = useRemoteList(
    'shipments',
    {
      ownCustomerId: financeCustomer,
      q: containerSearch,
      status: containerStatusFilter,
      containerType:
        containerTypeFilter === 'ALL'
          ? undefined
          : containerTypeFilter === '40_REEFER'
            ? 'REEFER_40FT'
            : containerTypeFilter === '20_STANDARD'
              ? 'DRY_20FT'
              : 'DRY_40FT'
    },
    { enabled: serverLists && linkedCompany && activeTab === 'containers', refreshMs: 30000 }
  );
  const driverRemote = useRemoteList(
    'ownDrivers',
    { q: driverSearch, status: driverStatusFilter, licenseClass: driverLicenseFilter },
    {
      enabled: serverLists && user?.role === 'CUSTOMER' && linkedCompany && activeTab === 'drivers',
      refreshMs: 30000
    }
  );
  const visibleOrderRemote = activeTab === 'containers' ? containerRemote : orderRemote;
  const orderTotals = useListSummary('shipments', serverLists && linkedCompany, {
    ownCustomerId: financeCustomer
  });
  const paymentTotals = useListSummary('payments', serverLists && linkedCompany, {
    customerId: financeCustomer
  });
  const contractTotals = useListSummary('contracts', serverLists && linkedCompany, {
    customerId: financeCustomer
  });
  const [orderTelemetry, setOrderTelemetry] = useState({});
  const ownOrderIds = visibleOrderRemote.items.map((row) => row.id).join(',');
  useEffect(() => {
    if (!serverLists || user?.role !== 'CUSTOMER' || !ownOrderIds) return undefined;
    let current = true;
    api
      .getOwnShipmentContainers(ownOrderIds.split(','))
      .then((response) => {
        if (!current) return;
        const byShipment = {};
        (response.result || []).forEach((c) => {
          byShipment[c.assignedShipmentCode] = {
            containerCode: c.containerCode,
            containerTypeId: c.isReefer
              ? '40_REEFER'
              : c.containerType === 'DRY_20FT'
                ? '20_STANDARD'
                : '40_DRY_HC',
            isoType: c.isoType,
            containerOwner: c.ownerName,
            eSealNumber: c.eSealNumber,
            eSealStatus: c.eSealStatus,
            eSealIntegrityPct: c.eSealIntegrityPct,
            iotUnitModel: c.telematicsModel,
            supplyAirTempC: c.supplyAirTempC,
            returnAirTempC: c.returnAirTempC,
            temperatureC: c.supplyAirTempC,
            humidityPct: c.humidityPct,
            shockG: c.shockG,
            solarPowerWatts: c.solarPowerWatts,
            batteryPct: c.batteryPct,
            currentLocation: c.lastLocationName,
            progress: c.progressPct,
            speedKmh: c.speedKmh,
            etaMinutes: c.etaMinutes,
            driverName: c.driverName,
            driverPhone: c.driverPhone,
            driverLicense: c.driverLicense,
            licensePlate: c.vehicleLicensePlate,
            vehicleType: c.vehicleTypeLabel,
            originName: c.originName,
            destinationName: c.destinationName,
            lastPositionReceivedAt: c.lastPositionReceivedAt,
            lastTelemetryReceivedAt: c.lastTelemetryReceivedAt
          };
        });
        setOrderTelemetry(byShipment);
        setDbSyncState('LIVE_DB');
        setLastDbSync(new Date().toLocaleTimeString('vi-VN'));
      })
      .catch((error) => {
        if (current) setPaymentNotice(error.message);
      });
    return () => {
      current = false;
    };
  }, [serverLists, user?.role, ownOrderIds, visibleOrderRemote.pagination]);
  const allShipments = useMemo(
    () =>
      serverLists
        ? visibleOrderRemote.items.map((row) => ({
            ...row,
            ...Object.fromEntries(
              Object.entries(orderTelemetry[row.shipmentCode] || {}).filter(([, v]) => v != null)
            )
          }))
        : localShipments,
    [serverLists, visibleOrderRemote.items, orderTelemetry, localShipments]
  );
  const customerPayments = useMemo(
    () =>
      paymentRemote.enabled
        ? [
            ...paymentRemote.items,
            ...linkedPayments.filter(
              (p) => !paymentRemote.items.some((v) => v.transactionCode === p.transactionCode)
            )
          ]
        : linkedPayments,
    [paymentRemote.enabled, paymentRemote.items, linkedPayments]
  );
  const customerContracts = useMemo(
    () =>
      contractRemote.enabled
        ? [
            ...contractRemote.items,
            ...linkedContracts.filter(
              (c) => !contractRemote.items.some((v) => v.contractNumber === c.contractNumber)
            )
          ]
        : linkedContracts,
    [contractRemote.enabled, contractRemote.items, linkedContracts]
  );
  const { reload: reloadPaymentPage } = paymentRemote;
  const { reload: reloadContractPage } = contractRemote;
  const financeGeneration = useRef(0);
  const visibleOrderCodes = allShipments
    .filter((s) => !s.isDeleted)
    .map((s) => s.shipmentCode)
    .filter(Boolean)
    .slice(0, 100)
    .join(',');
  const syncFinancialLinks = useCallback(async () => {
    if (!serverLists || !linkedCompany) return;
    const epoch = ++financeGeneration.current;
    const result = await api.getFinancialLinks(
      financeCustomer,
      visibleOrderCodes ? visibleOrderCodes.split(',') : []
    );
    if (epoch !== financeGeneration.current) return;
    setCustomerPayments(result.payments);
    setCustomerContracts(result.contracts);
  }, [serverLists, linkedCompany, financeCustomer, visibleOrderCodes]);
  useEffect(() => {
    if (!serverLists) return undefined;
    syncFinancialLinks().catch((e) => setPaymentNotice(e.message));
    const timer = setInterval(() => {
      if (!document.hidden) syncFinancialLinks().catch((e) => setPaymentNotice(e.message));
    }, 30000);
    return () => {
      financeGeneration.current += 1;
      clearInterval(timer);
    };
  }, [serverLists, syncFinancialLinks]);

  // Notification preferences state
  const [notifPrefs, setNotifPrefs] = useState({
    deviationAlert: true,
    etaArrivalAlert: true,
    autoEpodEmail: true,
    monthlyEsgDigest: true
  });
  const [customerRoleNotifs, setCustomerRoleNotifs] = useState(() =>
    getNotificationsForViewer(user, loadStoredRoleNotifications())
  );

  useEffect(() => {
    const refreshNotifs = () => {
      setCustomerRoleNotifs(getNotificationsForViewer(user, loadStoredRoleNotifications()));
    };
    refreshNotifs();
    return subscribeRoleNotifications(refreshNotifs);
  }, [user]);

  // Database real-time sync state
  const [dbSyncState, setDbSyncState] = useState('LOCAL_CACHE'); // 'LIVE_DB' | 'LOCAL_CACHE'
  const [lastDbSync, setLastDbSync] = useState(() => new Date().toLocaleTimeString('vi-VN'));

  const syncContainersFromDb = useCallback(async () => {
    if (serverLists) return;
    try {
      const res = await api.getContainers();
      const dbContainers = res?.result || res?.data || res;
      if (Array.isArray(dbContainers) && dbContainers.length > 0) {
        setDbSyncState('LIVE_DB');
        setLastDbSync(new Date().toLocaleTimeString('vi-VN'));
        setAllShipments((prev) => {
          const merged = [...prev];
          dbContainers.forEach((c) => {
            const idx = merged.findIndex(
              (item) =>
                item.containerCode === c.containerCode ||
                (c.assignedShipmentCode && item.shipmentCode === c.assignedShipmentCode)
            );
            const mappedStatus = c.status === 'DELIVERED' ? 'COMPLETED' : 'IN_TRANSIT';
            const mappedPatch = {
              containerCode: c.containerCode,
              isoType: c.isoType || '45R1',
              containerOwner: c.ownerName,
              eSealNumber: c.eSealNumber,
              eSealStatus: c.eSealStatus,
              eSealIntegrityPct: c.eSealIntegrityPct,
              iotUnitModel: c.telematicsModel,
              supplyAirTempC: c.supplyAirTempC,
              returnAirTempC: c.returnAirTempC,
              temperatureC: c.supplyAirTempC,
              humidityPct: c.humidityPct,
              shockG: c.shockG,
              solarPowerWatts: c.solarPowerWatts,
              batteryPct: c.batteryPct,
              currentLocation: c.lastLocationName || undefined,
              progress:
                c.progressPct !== null && c.progressPct !== undefined
                  ? Number(c.progressPct)
                  : undefined,
              speedKmh:
                c.speedKmh !== null && c.speedKmh !== undefined ? Number(c.speedKmh) : undefined,
              etaMinutes:
                c.etaMinutes !== null && c.etaMinutes !== undefined
                  ? Number(c.etaMinutes)
                  : undefined,
              driverName: c.driverName || undefined,
              driverPhone: c.driverPhone || undefined,
              driverLicense: c.driverLicense || undefined,
              driverSafetyScore: c.driverSafetyScore ? Number(c.driverSafetyScore) : undefined,
              licensePlate: c.vehicleLicensePlate || undefined,
              originName: c.originName || undefined,
              destinationName: c.destinationName || undefined,
              status: mappedStatus,
              statusLabel:
                mappedStatus === 'COMPLETED'
                  ? 'Đã bàn giao hàng & ký xác nhận ePOD'
                  : 'Đang di chuyển trên hành lang xanh 3D'
            };

            if (idx >= 0) {
              merged[idx] = {
                ...merged[idx],
                ...Object.fromEntries(
                  Object.entries(mappedPatch).filter(([, v]) => v !== undefined && v !== null)
                )
              };
            } else if (c.assignedShipmentCode) {
              merged.unshift({
                shipmentCode: c.assignedShipmentCode,
                createdByUsername: 'customer',
                customerId: 'DOANH_NGHIEP_B2B',
                containerTypeId: c.isReefer
                  ? '40_REEFER'
                  : c.containerType === 'DRY_20FT'
                    ? '20_STD'
                    : '40_DRY_HC',
                containerTypeLabel: c.isReefer
                  ? 'Container Lạnh 40ft'
                  : c.containerType === 'DRY_20FT'
                    ? 'Container Khô 20ft'
                    : 'Container Khô 40ft HC',
                cargoWeightTons: Number(c.maxPayloadTons || 20),
                maxPayloadKg: Math.round(Number(c.maxPayloadTons || 29) * 1000),
                tareWeightKg: Math.round(Number(c.tareWeightTons || 4.0) * 1000),
                cubicCapacityM3: Number(c.cubicCapacityM3 || 67.9),
                baselineCo2Kg: 42.0,
                actualCo2Kg: 8.4,
                co2SavedKg: 33.6,
                co2ReductionPct: 80,
                powertrainId: 'ev',
                vehicleType: c.vehicleTypeLabel || 'Xe đầu kéo điện (EV)',
                ...mappedPatch
              });
            }
          });
          saveStoredUserShipments(merged);
          return merged;
        });
      }
      // Sync drivers directory from PostgreSQL asset-service if live
      try {
        const drvRes = await api.getDrivers();
        const dbDrivers = drvRes?.result || drvRes?.data || drvRes;
        if (Array.isArray(dbDrivers) && dbDrivers.length > 0) {
          setDriverDirectory((prev) => {
            const merged = [...prev];
            dbDrivers.forEach((d) => {
              const idx = merged.findIndex(
                (item) =>
                  item.backendId === d.id ||
                  (d.driverCode && item.driverCode === d.driverCode) ||
                  (d.phone && item.phone === d.phone)
              );
              const mappedReviews = Array.isArray(d.recentReviews)
                ? d.recentReviews.map((r) => ({
                    id: r.id,
                    author: r.authorName || 'Doanh nghiệp B2B',
                    rating: r.rating || 5,
                    handlingStatus: r.handlingStatus || 'OPEN',
                    resolution: r.resolution || '',
                    date: r.createdAt
                      ? new Date(r.createdAt).toLocaleDateString('vi-VN')
                      : 'Gần đây',
                    comment: r.comment || ''
                  }))
                : undefined;

              const patch = {
                backendId: d.id,
                driverCode: d.driverCode || 'DRV-FC',
                fullName: d.fullName || 'Tài xế đối tác',
                phone: d.phone || '0903 000 000',
                email: d.email,
                dateOfBirth: d.dateOfBirth,
                nationalId: d.nationalId,
                hometown: d.hometown,
                licenseClass: d.licenseClass || ((d.driverCode || '').includes('-C-') ? 'C' : 'FC'),
                licenseNumber: d.licenseNumber || '7901-8800-1000',
                licenseExpiryDate: d.licenseExpiryDate,
                experienceYears: d.experienceYears,
                status: d.status || 'AVAILABLE',
                rating: d.rating !== null && d.rating !== undefined ? Number(d.rating) : undefined,
                totalTrips: d.totalTrips,
                onTimeRate:
                  d.onTimeRate !== null && d.onTimeRate !== undefined
                    ? Number(d.onTimeRate)
                    : undefined,
                ecoScore: d.ecoScore,
                greenKmTotal:
                  d.greenKmTotal !== null && d.greenKmTotal !== undefined
                    ? Number(d.greenKmTotal)
                    : undefined,
                violationsCount: d.violationsCount,
                hosContinuousMin: d.hosContinuousMin,
                hosDailyMin: d.hosDailyMin,
                preTripPassed: d.preTripPassed,
                preTripTime: d.preTripTime,
                assignedVehiclePlate: d.assignedVehiclePlate,
                assignedVehicleType: d.assignedVehicleType,
                safetyCerts:
                  Array.isArray(d.safetyCerts) && d.safetyCerts.length > 0
                    ? d.safetyCerts
                    : undefined,
                recentReviews: mappedReviews
              };
              const cleanPatch = Object.fromEntries(
                Object.entries(patch).filter(([, v]) => v !== undefined && v !== null)
              );
              if (idx >= 0) {
                merged[idx] = { ...merged[idx], ...cleanPatch };
              } else {
                merged.push({
                  ...INITIAL_DRIVERS_DIRECTORY[0],
                  ...cleanPatch,
                  id: d.id || `drv-db-${d.driverCode}`,
                  recentReviews: mappedReviews || []
                });
              }
            });
            saveStoredDriversDirectory(merged);
            return merged;
          });
        }
      } catch (_) {
        // ignore if driver endpoint unavailable offline
      }
    } catch (_) {
      setDbSyncState('LOCAL_CACHE');
    }
  }, [serverLists]);

  // Poll backend DB every 10 seconds for real-time telemetry updates
  useEffect(() => {
    syncContainersFromDb();
    const timer = setInterval(syncContainersFromDb, 10000);
    return () => clearInterval(timer);
  }, [syncContainersFromDb]);

  // Sync Payment Service ledger (Port 8088)
  const syncPaymentsFromDb = useCallback(async () => {
    if (serverLists) {
      reloadPaymentPage();
      await syncFinancialLinks();
      return;
    }
    const customerKey = user?.customerId || 'DOANH_NGHIEP_B2B';
    const { payments } = await loadCustomerPayments(customerKey);
    setCustomerPayments(payments || []);
  }, [user?.customerId, serverLists, reloadPaymentPage, syncFinancialLinks]);

  useEffect(() => {
    if (serverLists) return undefined;
    syncPaymentsFromDb();
    const timer = setInterval(syncPaymentsFromDb, 10000);
    return () => clearInterval(timer);
  }, [syncPaymentsFromDb, serverLists]);

  // Sync B2B Contracts & SLA ledger
  const syncContractsFromDb = useCallback(async () => {
    if (serverLists) {
      reloadContractPage();
      await syncFinancialLinks();
      return;
    }
    const customerKey = user?.customerId || 'DOANH_NGHIEP_B2B';
    const { contracts } = await loadCustomerContracts(customerKey);
    setCustomerContracts(contracts || []);
  }, [user?.customerId, serverLists, reloadContractPage, syncFinancialLinks]);

  useEffect(() => {
    if (serverLists) return undefined;
    syncContractsFromDb();
    const timer = setInterval(syncContractsFromDb, 10000);
    return () => clearInterval(timer);
  }, [syncContractsFromDb, serverLists]);

  const isPaymentSoftDeleted = useCallback(
    (p) => Boolean(p?.isDeleted) || softDeletedIds.payments.includes(p?.transactionCode),
    [softDeletedIds.payments]
  );

  const paymentSummary = useMemo(() => {
    if (serverLists && paymentTotals.data)
      return { ...paymentTotals.data, totalCount: Number(paymentTotals.data.totalTransactions) };
    const activePayments = customerPayments.filter((p) => !isPaymentSoftDeleted(p));
    const paidList = activePayments.filter((p) => p.paymentStatus === 'PAID');
    const pendingList = activePayments.filter((p) => p.paymentStatus === 'PENDING');
    const net30List = activePayments.filter((p) => p.paymentStatus === 'NET30_CREDIT');
    return {
      totalCount: activePayments.length,
      paidCount: paidList.length,
      pendingCount: pendingList.length,
      net30Count: net30List.length,
      totalPaidVnd: paidList.reduce((sum, p) => sum + Number(p.totalAmountVnd || 0), 0),
      totalPendingVnd: pendingList.reduce((sum, p) => sum + Number(p.totalAmountVnd || 0), 0),
      totalNet30Vnd: net30List.reduce((sum, p) => sum + Number(p.totalAmountVnd || 0), 0),
      totalGreenDiscountVnd: activePayments
        .filter((p) => p.paymentStatus !== 'REFUNDED')
        .reduce((sum, p) => sum + Number(p.greenEsgDiscountVnd || 0), 0)
    };
  }, [customerPayments, isPaymentSoftDeleted, serverLists, paymentTotals.data]);

  const paymentByShipmentMap = useMemo(() => {
    const map = {};
    customerPayments.forEach((p) => {
      if (isPaymentSoftDeleted(p)) return;
      if (p.shipmentCode && !map[p.shipmentCode]) {
        map[p.shipmentCode] = p;
      }
    });
    return map;
  }, [customerPayments, isPaymentSoftDeleted]);

  const paymentStatusFiltered = useMemo(() => {
    return customerPayments.filter((p) => {
      const deleted = isPaymentSoftDeleted(p);
      if (showDeletedPayments ? !deleted : deleted) return false;
      if (paymentStatusFilter !== 'ALL' && p.paymentStatus !== paymentStatusFilter) return false;
      return true;
    });
  }, [customerPayments, isPaymentSoftDeleted, showDeletedPayments, paymentStatusFilter]);

  const deletedPaymentsCount = useMemo(
    () =>
      serverLists
        ? Number(paymentTotals.data?.deletedCount || 0)
        : customerPayments.filter((p) => isPaymentSoftDeleted(p)).length,
    [customerPayments, isPaymentSoftDeleted, serverLists, paymentTotals.data]
  );

  const elasticPaymentsResult = useMemo(
    () =>
      elasticSearchMatch(paymentStatusFiltered, paymentSearch, [
        'transactionCode',
        'invoiceNumber',
        'shipmentCode',
        'containerCode',
        'paymentMethod',
        'paymentStatus'
      ]),
    [paymentStatusFiltered, paymentSearch]
  );
  const paymentPage = useListPage(
    paymentRemote.enabled ? paymentRemote.items : elasticPaymentsResult.items,
    paymentRemote,
    [paymentSearch, paymentStatusFilter, showDeletedPayments]
  );
  const filteredPayments = paymentPage.items;

  const handleSoftDeletePayment = useCallback((pay) => {
    const code = pay?.transactionCode;
    if (!code) return;
    setSoftDeletedIds((prev) => {
      const next = {
        ...prev,
        payments: prev.payments.includes(code) ? prev.payments : [...prev.payments, code]
      };
      try {
        window.localStorage.setItem('ccadro_soft_deleted_cp_v1', JSON.stringify(next));
      } catch {
        // ignore
      }
      return next;
    });
    setPaymentNotice(
      `Đã xóa mềm hóa đơn/giao dịch ${code} (có thể khôi phục trong mục Đã xóa mềm).`
    );
    setTimeout(() => setPaymentNotice(null), 5000);
  }, []);

  const handleRestorePayment = useCallback((pay) => {
    const code = pay?.transactionCode;
    if (!code) return;
    setSoftDeletedIds((prev) => {
      const next = {
        ...prev,
        payments: prev.payments.filter((id) => id !== code)
      };
      try {
        window.localStorage.setItem('ccadro_soft_deleted_cp_v1', JSON.stringify(next));
      } catch {
        // ignore
      }
      return next;
    });
    setPaymentNotice(`Đã khôi phục giao dịch ${code} về sổ cái thanh toán.`);
    setTimeout(() => setPaymentNotice(null), 5000);
  }, []);

  const openPaymentForOrder = useCallback(
    async (order) => {
      let existing = paymentByShipmentMap[order.shipmentCode] || null;
      if (serverLists) {
        try {
          const links = await api.getFinancialLinks(financeCustomer, [order.shipmentCode]);
          existing = links.payments[0] || null;
          setCustomerPayments((old) => [
            ...links.payments,
            ...old.filter((p) => p.shipmentCode !== order.shipmentCode)
          ]);
        } catch (error) {
          setPaymentNotice(error.message);
          return;
        }
      }
      setPaymentModalState({
        isOpen: true,
        targetOrder: order,
        targetPayment: existing
      });
    },
    [paymentByShipmentMap, serverLists, financeCustomer]
  );

  const handleCreateAndConfirmPayment = useCallback(
    async (order, modalPayload) => {
      let existingPayment =
        import.meta.env.VITE_DEMO_MODE !== 'true' && paymentByShipmentMap[order.shipmentCode];
      const financialLinks = serverLists
        ? await api.getFinancialLinks(financeCustomer, [order.shipmentCode])
        : null;
      if (serverLists) existingPayment = financialLinks.payments[0];
      const spotContract = financialLinks?.contracts.find(
        (c) => c.shipmentCode === order.shipmentCode && c.contractType === 'SPOT_TRIP'
      );
      if (serverLists && !existingPayment && !(Number(spotContract?.contractValueVnd) > 0))
        throw new Error(
          'Chưa có giá trị hợp đồng chuyến. Hoàn tất hồ sơ hợp đồng trước khi phát hành hóa đơn.'
        );
      const { payment } = existingPayment
        ? { payment: existingPayment }
        : await createCustomerPayment({
            shipmentCode: order.shipmentCode,
            customerId: user?.customerId || order.customerId || 'DOANH_NGHIEP_B2B',
            customerName: user?.companyName || order.customerName,
            createdByUsername: user?.username || 'customer',
            originName: order.originName,
            destinationName: order.destinationName,
            containerCode: order.containerCode,
            vehicleType: order.vehicleType,
            powertrainType: (
              order.powertrainId || (serverLists ? 'UNSPECIFIED' : 'ev')
            ).toUpperCase(),
            paymentMethod: modalPayload.paymentMethod,
            baseFreightVnd: serverLists
              ? Number(spotContract.contractValueVnd)
              : order.estimatedCostVnd || 1850000,
            co2SavedKg: order.co2SavedKg || 0,
            payerName: modalPayload.payerName,
            cardLast4: modalPayload.cardLast4,
            notes: modalPayload.notes,
            instantConfirm: modalPayload.instantConfirm
          });
      await Promise.all([syncPaymentsFromDb(), syncContractsFromDb()]);
      if (serverLists && payment?.paymentStatus === 'PENDING') {
        setPaymentModalState({ isOpen: true, targetOrder: order, targetPayment: payment });
        return payment;
      }
      if (import.meta.env.VITE_DEMO_MODE !== 'true' && payment?.paymentStatus === 'PENDING') {
        const session = await api.createPaymentCheckoutSession(payment.transactionCode, 'PAYOS');
        if (!session?.result?.checkoutUrl) throw new Error('Chưa tạo được phiên PayOS.');
        window.location.assign(session.result.checkoutUrl);
        return;
      }
      setPaymentModalState({ isOpen: false, targetOrder: null, targetPayment: null });
      setPaymentNotice(
        `Đã xử lý hóa đơn ${payment?.invoiceNumber || ''} (${payment?.paymentStatus === 'PAID' ? 'Đã thanh toán' : payment?.paymentStatus === 'NET30_CREDIT' ? 'Công nợ Net-30' : 'Chờ đối soát thanh toán'}) cho vận đơn ${order.shipmentCode}.`
      );
      setTimeout(() => setPaymentNotice(null), 5000);
    },
    [
      paymentByShipmentMap,
      serverLists,
      financeCustomer,
      syncContractsFromDb,
      syncPaymentsFromDb,
      user?.companyName,
      user?.customerId,
      user?.username
    ]
  );

  const handleConfirmExistingPayment = useCallback(
    async (transactionCode, modalPayload) => {
      const { payment } = await confirmCustomerPayment(transactionCode, modalPayload);
      await Promise.all([syncPaymentsFromDb(), syncContractsFromDb()]);
      setPaymentModalState({ isOpen: false, targetOrder: null, targetPayment: null });
      setPaymentNotice(
        `Đã xác nhận thanh toán thành công giao dịch ${transactionCode} (${payment?.invoiceNumber || ''}).`
      );
      setTimeout(() => setPaymentNotice(null), 5000);
    },
    [syncContractsFromDb, syncPaymentsFromDb]
  );

  const handleRefundExistingPayment = useCallback(
    async (transactionCode) => {
      await refundCustomerPayment(
        transactionCode,
        'Khách hàng yêu cầu hoàn tiền / hủy hóa đơn từ Customer Portal',
        user?.username || 'customer'
      );
      await Promise.all([syncPaymentsFromDb(), syncContractsFromDb()]);
      setPaymentModalState({ isOpen: false, targetOrder: null, targetPayment: null });
      setPaymentNotice(
        `Đã hoàn tiền và cập nhật trạng thái REFUNDED cho giao dịch ${transactionCode}.`
      );
      setTimeout(() => setPaymentNotice(null), 5000);
    },
    [syncContractsFromDb, syncPaymentsFromDb, user?.username]
  );

  const handleWebhookPaymentConfirm = useCallback(
    async (provider, webhookPayload) => {
      const { payment } = await triggerWebhookPaymentConfirm(provider, webhookPayload);
      await Promise.all([syncPaymentsFromDb(), syncContractsFromDb()]);
      setPaymentModalState({ isOpen: false, targetOrder: null, targetPayment: null });
      setPaymentNotice(
        `Webhook ${provider} xác nhận đối soát tự động thành công: ${payment?.transactionCode || webhookPayload.transactionCode} → PAID.`
      );
      setTimeout(() => setPaymentNotice(null), 5000);
    },
    [syncContractsFromDb, syncPaymentsFromDb]
  );

  const isContractSoftDeleted = useCallback(
    (c) => Boolean(c?.isDeleted) || softDeletedIds.contracts.includes(c?.contractNumber),
    [softDeletedIds.contracts]
  );

  const masterMsaContract = useMemo(
    () =>
      customerContracts.find(
        (c) =>
          !isContractSoftDeleted(c) &&
          c.contractType === 'MASTER_MSA' &&
          c.contractStatus === 'SIGNED_ACTIVE'
      ) ||
      customerContracts.find((c) => !isContractSoftDeleted(c) && c.contractType === 'MASTER_MSA') ||
      null,
    [customerContracts, isContractSoftDeleted]
  );

  const contractSummary = useMemo(() => {
    const activeContracts = customerContracts.filter((c) => !isContractSoftDeleted(c));
    const msaLimitVnd = Number(masterMsaContract?.creditLimitVnd || (serverLists ? 0 : 500000000));
    const msaUsedVnd = Number(masterMsaContract?.usedCreditVnd || 0);
    const msaRemainVnd = Math.max(0, msaLimitVnd - msaUsedVnd);
    const msaUsedPct =
      msaLimitVnd > 0 ? Math.min(100, Math.round((msaUsedVnd / msaLimitVnd) * 100)) : 0;

    let activeCount = 0;
    let draftCount = 0;
    let settledCount = 0;
    let totalPenaltyVnd = 0;
    let totalSpotSettlementVnd = 0;

    activeContracts.forEach((c) => {
      if (c.contractStatus === 'SIGNED_ACTIVE') activeCount += 1;
      if (c.contractStatus === 'DRAFT') draftCount += 1;
      if (c.contractStatus === 'SETTLED') settledCount += 1;
      totalPenaltyVnd += Number(c.slaPenaltyDeductionVnd || 0);
      if (c.contractType !== 'MASTER_MSA') {
        totalSpotSettlementVnd += Number(
          c.finalSettlementVnd ??
            Math.max(0, Number(c.contractValueVnd || 0) - Number(c.slaPenaltyDeductionVnd || 0))
        );
      }
    });

    return {
      totalCount:
        serverLists && contractTotals.data
          ? Number(contractTotals.data.total_count)
          : activeContracts.length,
      activeCount:
        serverLists && contractTotals.data ? Number(contractTotals.data.active_count) : activeCount,
      draftCount:
        serverLists && contractTotals.data ? Number(contractTotals.data.draft_count) : draftCount,
      settledCount:
        serverLists && contractTotals.data
          ? Number(contractTotals.data.settled_count)
          : settledCount,
      totalPenaltyVnd:
        serverLists && contractTotals.data
          ? Number(contractTotals.data.penalty_vnd)
          : totalPenaltyVnd,
      totalSpotSettlementVnd:
        serverLists && contractTotals.data
          ? Number(contractTotals.data.settlement_vnd)
          : totalSpotSettlementVnd,
      msaLimitVnd,
      msaUsedVnd,
      msaRemainVnd,
      msaUsedPct
    };
  }, [
    customerContracts,
    isContractSoftDeleted,
    masterMsaContract,
    serverLists,
    contractTotals.data
  ]);

  const contractByShipmentMap = useMemo(() => {
    const map = {};
    customerContracts.forEach((c) => {
      if (isContractSoftDeleted(c)) return;
      if (c.shipmentCode && !map[c.shipmentCode]) map[c.shipmentCode] = c;
    });
    return map;
  }, [customerContracts, isContractSoftDeleted]);

  const deletedContractsCount = useMemo(
    () =>
      serverLists
        ? Number(contractTotals.data?.deleted_count || 0)
        : customerContracts.filter((c) => isContractSoftDeleted(c)).length,
    [customerContracts, isContractSoftDeleted, serverLists, contractTotals.data]
  );

  const contractTypeFiltered = useMemo(() => {
    return customerContracts.filter((c) => {
      const deleted = isContractSoftDeleted(c);
      if (showDeletedContracts ? !deleted : deleted) return false;
      if (contractFilter === 'MASTER_MSA' && c.contractType !== 'MASTER_MSA') return false;
      if (contractFilter === 'SPOT_TRIP' && c.contractType !== 'SPOT_TRIP') return false;
      if (contractFilter === 'SETTLED' && c.contractStatus !== 'SETTLED') return false;
      if (contractFilter === 'SIGNED_ACTIVE' && c.contractStatus !== 'SIGNED_ACTIVE') return false;
      if (contractFilter === 'DRAFT' && c.contractStatus !== 'DRAFT') return false;
      return true;
    });
  }, [customerContracts, isContractSoftDeleted, showDeletedContracts, contractFilter]);

  const elasticContractsResult = useMemo(
    () =>
      elasticSearchMatch(contractTypeFiltered, contractSearch, [
        'contractNumber',
        'shipmentCode',
        'corridorScope',
        'contractStatus',
        'contractType'
      ]),
    [contractTypeFiltered, contractSearch]
  );
  const contractPage = useListPage(
    contractRemote.enabled ? contractRemote.items : elasticContractsResult.items,
    contractRemote,
    [contractSearch, contractFilter, showDeletedContracts]
  );
  const filteredContracts = contractPage.items;

  const handleSoftDeleteContract = useCallback(
    async (ctr) => {
      const num = ctr?.contractNumber;
      if (!num) return;
      setSoftDeletedIds((prev) => {
        const next = {
          ...prev,
          contracts: prev.contracts.includes(num) ? prev.contracts : [...prev.contracts, num]
        };
        try {
          window.localStorage.setItem('ccadro_soft_deleted_cp_v1', JSON.stringify(next));
        } catch {
          // ignore
        }
        return next;
      });
      if (ctr?.id) {
        api.softDeleteContract(ctr.id, user?.username || 'customer').catch(() => {});
      }
      setContractNotice(`Đã xóa mềm hợp đồng ${num} (chuyển vào Thùng rác, có thể khôi phục).`);
      setTimeout(() => setContractNotice(null), 5000);
    },
    [user?.username]
  );

  const handleRestoreContract = useCallback(async (ctr) => {
    const num = ctr?.contractNumber;
    if (!num) return;
    setSoftDeletedIds((prev) => {
      const next = {
        ...prev,
        contracts: prev.contracts.filter((id) => id !== num)
      };
      try {
        window.localStorage.setItem('ccadro_soft_deleted_cp_v1', JSON.stringify(next));
      } catch {
        // ignore
      }
      return next;
    });
    if (ctr?.id) {
      api.restoreContract(ctr.id).catch(() => {});
    }
    setContractNotice(`Đã khôi phục hợp đồng ${num}.`);
    setTimeout(() => setContractNotice(null), 5000);
  }, []);

  const handleOpenContractForItem = useCallback(
    (orderOrContract) => {
      if (!orderOrContract) return;
      if (orderOrContract.contractNumber) {
        const linkedShipment = orderOrContract.shipmentCode
          ? allShipments.find((s) => s.shipmentCode === orderOrContract.shipmentCode) || null
          : null;
        setActiveContractModal({ contract: orderOrContract, shipment: linkedShipment });
        return;
      }
      const existing = contractByShipmentMap[orderOrContract.shipmentCode] || null;
      setActiveContractModal({ contract: existing, shipment: orderOrContract });
    },
    [allShipments, contractByShipmentMap]
  );

  const handleCreateMsaContract = useCallback(
    async (autoSign = false) => {
      const { contract } = await createCustomerContract({
        contractType: 'MASTER_MSA',
        customerId: user?.customerId || 'DOANH_NGHIEP_B2B',
        customerName: user?.companyName || user?.fullName || 'Doanh Nghiệp Đối Tác B2B',
        corridorScope: 'Toàn tuyến Miền Nam & ĐBSCL (Cát Lái • Cái Mép • VSIP • Sóng Thần)',
        vehicleType: 'Đội xe EV 40T & Hybrid LNG chuẩn GLEC v3',
        slaOnTimeRatePct: 98.5,
        slaMaxTempDeviationC: 2.0,
        slaPenaltyPctPerBreach: 5.0,
        creditLimitVnd: 500000000,
        contractValueVnd: 500000000,
        paymentTerms: 'NET30',
        signedByCustomerUser: user?.username || 'customer',
        autoSign,
        notes: autoSign
          ? 'Hợp đồng khung nguyên tắc B2B ký số điện tử trực tuyến từ Customer Portal'
          : 'Dự thảo hợp đồng khung nguyên tắc B2B chờ nộp hồ sơ thẩm định'
      });
      await syncContractsFromDb();
      if (contract) {
        setActiveContractModal({ contract, shipment: null });
      }
      setContractNotice(
        autoSign
          ? `Đã khởi tạo & ký số Hợp đồng khung MSA ${contract?.contractNumber} (Hạn mức Net-30 500 triệu VNĐ).`
          : `Đã khởi tạo dự thảo MSA ${contract?.contractNumber} — vui lòng nộp hồ sơ thẩm định để kích hoạt.`
      );
      setTimeout(() => setContractNotice(null), 5000);
    },
    [syncContractsFromDb, user?.companyName, user?.customerId, user?.fullName, user?.username]
  );

  const handleSignContract = useCallback(
    async (contractNumber, payload) => {
      const { contract } = await signCustomerContract(contractNumber, payload);
      await syncContractsFromDb();
      if (contract) {
        setActiveContractModal((prev) => (prev ? { ...prev, contract } : null));
      }
      setContractNotice(`Đã nộp hồ sơ thẩm định kích hoạt hợp đồng ${contractNumber}.`);
      setTimeout(() => setContractNotice(null), 5000);
    },
    [syncContractsFromDb]
  );

  const handleRecordSlaEvent = useCallback(
    async (contractNumber, payload) => {
      const { contract } = await recordCustomerSlaEvent(contractNumber, payload);
      await syncContractsFromDb();
      if (contract) {
        setActiveContractModal((prev) => (prev ? { ...prev, contract } : null));
      }
      setContractNotice(
        `Đã ghi nhận sự kiện SLA vào hợp đồng ${contractNumber} (giảm trừ hiện tại: ${Number(contract?.slaPenaltyDeductionVnd || 0).toLocaleString('vi-VN')} ₫).`
      );
      setTimeout(() => setContractNotice(null), 5000);
    },
    [syncContractsFromDb]
  );

  const handleSettleContractWithEpod = useCallback(
    async (contractNumber, payload) => {
      const { contract } = await settleCustomerContractWithEpod(contractNumber, payload);
      await Promise.all([syncContractsFromDb(), syncPaymentsFromDb()]);
      if (contract) {
        setActiveContractModal((prev) => (prev ? { ...prev, contract } : null));
      }
      setContractNotice(
        `Đã nghiệm thu ePOD & chốt đối soát hợp đồng ${contractNumber} — đồng bộ hóa đơn sang Payment Service.`
      );
      setTimeout(() => setContractNotice(null), 5000);
    },
    [syncContractsFromDb, syncPaymentsFromDb]
  );

  // Sync with storage changes from other tabs/windows & real-time Grab/Xanh SM driver chat
  useEffect(() => {
    const onStorage = (e) => {
      if (e.key === USER_SHIPMENTS_STORAGE_KEY) {
        setAllShipments(loadStoredUserShipments());
      }
    };
    window.addEventListener('storage', onStorage);
    const unsubChat = subscribeDriverChat(() => {
      setChatThreads(loadChatThreadsMap());
    });
    return () => {
      window.removeEventListener('storage', onStorage);
      unsubChat();
    };
  }, []);

  const unreadDriverChatCount = useMemo(
    () => getUnreadCountForViewer(chatThreads, 'CUSTOMER'),
    [chatThreads]
  );

  // PER-USER ISOLATION: Show only shipments created by this account or assigned to its company.
  const userOwnAllShipments = useMemo(() => {
    if (!user) return allShipments;
    const currentUsername = (user.username || '').toLowerCase().trim();
    const currentCustomerId = (user.customerId || '').toUpperCase().trim();

    return allShipments.filter((s) => {
      const matchUsername =
        s.createdByUsername && s.createdByUsername.toLowerCase().trim() === currentUsername;
      const matchCustomerId =
        currentCustomerId &&
        currentCustomerId !== 'KHACH_HANG_MOI' &&
        s.customerId?.toUpperCase().trim() === currentCustomerId;
      return matchUsername || matchCustomerId;
    });
  }, [allShipments, user]);

  const userOwnShipments = useMemo(
    () => userOwnAllShipments.filter((s) => !s.isDeleted),
    [userOwnAllShipments]
  );

  const deletedUserShipments = useMemo(
    () => userOwnAllShipments.filter((s) => Boolean(s.isDeleted)),
    [userOwnAllShipments]
  );

  const orderStatusScopedShipments = useMemo(() => {
    const sourceList = showDeletedOrders ? deletedUserShipments : userOwnShipments;
    return sourceList.filter((s) => statusFilter === 'ALL' || s.status === statusFilter);
  }, [showDeletedOrders, deletedUserShipments, userOwnShipments, statusFilter]);

  const elasticShipmentsResult = useMemo(
    () =>
      elasticSearchMatch(orderStatusScopedShipments, searchQuery, [
        'shipmentCode',
        'containerCode',
        'originName',
        'destinationName',
        'licensePlate',
        'vehicleType',
        'driverName',
        'cargoName',
        'eSealNumber'
      ]),
    [orderStatusScopedShipments, searchQuery]
  );
  const orderPage = useListPage(
    orderRemote.enabled ? allShipments : elasticShipmentsResult.items,
    orderRemote,
    [searchQuery, statusFilter, showDeletedOrders]
  );
  const filteredShipments = orderPage.items;

  // Container fleet KPI metrics
  const containerKpi = useMemo(() => {
    const total = userOwnShipments.length;
    const inTransit = userOwnShipments.filter((s) => s.status === 'IN_TRANSIT').length;
    const completed = userOwnShipments.filter((s) => s.status === 'COMPLETED').length;
    const reeferCount = userOwnShipments.filter((s) => s.containerTypeId === '40_REEFER').length;
    const dryCount = total - reeferCount;
    return { total, inTransit, completed, reeferCount, dryCount };
  }, [userOwnShipments]);

  // Enriched Drivers Directory synchronized real-time with active containers/shipments
  const enrichedDrivers = useMemo(() => {
    if (serverLists) return driverRemote.items;
    const baseList = driverDirectory.map((drv) => {
      const drvPhoneClean = (drv.phone || '').replace(/\s+/g, '');
      const matchingShipments = userOwnShipments.filter((s) => {
        const sPhone = (s.driverPhone || '').replace(/\s+/g, '');
        return (
          (s.driverName &&
            s.driverName.toLowerCase().trim() === (drv.fullName || '').toLowerCase().trim()) ||
          (drvPhoneClean && sPhone && sPhone === drvPhoneClean)
        );
      });
      const activeTrip = matchingShipments.find((s) => s.status === 'IN_TRANSIT') || null;
      const latestTrip = activeTrip || matchingShipments[0] || null;
      const liveStatus = activeTrip
        ? 'ON_TRIP'
        : drv.status === 'INACTIVE'
          ? 'INACTIVE'
          : 'AVAILABLE';

      return {
        ...drv,
        liveStatus,
        activeTrip,
        latestTrip,
        assignedContainerCode:
          activeTrip?.containerCode ||
          latestTrip?.containerCode ||
          drv.assignedContainerCode ||
          null,
        assignedShipmentCode: activeTrip?.shipmentCode || latestTrip?.shipmentCode || null,
        assignedVehiclePlate: activeTrip?.licensePlate || drv.assignedVehiclePlate || '51C-888.99',
        assignedVehicleType:
          activeTrip?.vehicleType || drv.assignedVehicleType || 'Xe đầu kéo điện EV',
        currentRoute: activeTrip
          ? `${activeTrip.originName} ➔ ${activeTrip.destinationName}`
          : latestTrip
            ? `Hoàn tất: ${latestTrip.originName} ➔ ${latestTrip.destinationName}`
            : 'Sẵn sàng tại Depot TP.HCM',
        liveSpeedKmh: activeTrip?.speedKmh || 0,
        liveProgressPct: activeTrip?.progress || 0,
        liveEtaMinutes: activeTrip?.etaMinutes || 0,
        eSealNumber: activeTrip?.eSealNumber || latestTrip?.eSealNumber || 'VN-CUST-STANDBY'
      };
    });

    // Include any ad-hoc drivers created via shipments that aren't in driverDirectory yet
    userOwnShipments.forEach((s) => {
      if (!s.driverName) return;
      const exists = baseList.some(
        (d) =>
          d.fullName.toLowerCase().trim() === s.driverName.toLowerCase().trim() ||
          ((s.driverPhone || '').replace(/\s+/g, '') &&
            (d.phone || '').replace(/\s+/g, '') === (s.driverPhone || '').replace(/\s+/g, ''))
      );
      if (!exists) {
        baseList.push({
          id: `drv-ship-${s.shipmentCode}`,
          driverCode: `DRV-FC-${(s.shipmentCode || '000').slice(-3)}`,
          fullName: s.driverName,
          phone: s.driverPhone || '0903 812 456',
          email: 'driver@ccadro-fleet.vn',
          dateOfBirth: '18/08/1990',
          nationalId: '0790 9002 8814',
          hometown: 'TP. Hồ Chí Minh',
          licenseClass: 'FC',
          licenseNumber: '7901-9002-8814',
          licenseExpiryDate: '30/12/2030',
          experienceYears: 7,
          status: s.status === 'IN_TRANSIT' ? 'ON_TRIP' : 'AVAILABLE',
          liveStatus: s.status === 'IN_TRANSIT' ? 'ON_TRIP' : 'AVAILABLE',
          rating: s.driverSafetyScore || 4.95,
          totalTrips: 184,
          onTimeRate: 99.0,
          ecoScore: 95,
          greenKmTotal: 19240,
          violationsCount: 0,
          hosContinuousMin: s.status === 'IN_TRANSIT' ? 92 : 0,
          hosDailyMin: 210,
          preTripPassed: true,
          preTripTime: 'Đạt 6/6 hạng mục đầu ca',
          assignedVehiclePlate: s.licensePlate || '51C-888.99',
          assignedVehicleType: s.vehicleType || 'Xe đầu kéo điện EV',
          assignedContainerCode: s.containerCode,
          assignedShipmentCode: s.shipmentCode,
          activeTrip: s.status === 'IN_TRANSIT' ? s : null,
          latestTrip: s,
          currentRoute: `${s.originName} ➔ ${s.destinationName}`,
          liveSpeedKmh: s.speedKmh || 0,
          liveProgressPct: s.progress || 0,
          liveEtaMinutes: s.etaMinutes || 0,
          eSealNumber: s.eSealNumber || 'VN-CUST-ACTIVE',
          safetyCerts: ['Eco-Driving GLEC v3', 'An Toàn Container'],
          recentReviews: []
        });
      }
    });

    return baseList;
  }, [driverDirectory, userOwnShipments, serverLists, driverRemote.items]);

  const driverKpi = useMemo(() => {
    const total = enrichedDrivers.length;
    const onTrip = enrichedDrivers.filter((d) => d.liveStatus === 'ON_TRIP').length;
    const available = enrichedDrivers.filter((d) => d.liveStatus === 'AVAILABLE').length;
    const inactive = enrichedDrivers.filter((d) => d.liveStatus === 'INACTIVE').length;
    const fcCount = enrichedDrivers.filter((d) => (d.licenseClass || 'FC').includes('FC')).length;
    const avgRating =
      total > 0
        ? (enrichedDrivers.reduce((acc, d) => acc + Number(d.rating || 4.9), 0) / total).toFixed(2)
        : '4.95';
    return { total, onTrip, available, inactive, fcCount, avgRating };
  }, [enrichedDrivers]);

  const driverScopedList = useMemo(() => {
    return enrichedDrivers.filter((drv) => {
      if (driverStatusFilter !== 'ALL' && drv.liveStatus !== driverStatusFilter) return false;
      if (
        driverLicenseFilter !== 'ALL' &&
        !(drv.licenseClass || 'FC').includes(driverLicenseFilter)
      )
        return false;
      return true;
    });
  }, [enrichedDrivers, driverStatusFilter, driverLicenseFilter]);

  const elasticDriversResult = useMemo(
    () =>
      elasticSearchMatch(driverScopedList, driverSearch, [
        'fullName',
        'driverCode',
        'phone',
        'assignedVehiclePlate',
        'assignedContainerCode',
        'hometown',
        'licenseClass'
      ]),
    [driverScopedList, driverSearch]
  );
  const driverPage = useListPage(
    serverLists ? enrichedDrivers : elasticDriversResult.items,
    driverRemote,
    [driverSearch, driverStatusFilter, driverLicenseFilter]
  );
  const filteredDrivers = driverPage.items;

  const openDriverProfileFromContainer = useCallback(
    (cont) => {
      const phoneClean = (cont.driverPhone || '').replace(/\s+/g, '');
      const found =
        enrichedDrivers.find(
          (d) =>
            (cont.driverName &&
              d.fullName.toLowerCase().trim() === cont.driverName.toLowerCase().trim()) ||
            (phoneClean && (d.phone || '').replace(/\s+/g, '') === phoneClean)
        ) || null;
      setShowFullCccd(false);
      if (found) {
        setSelectedDriverModal({
          ...found,
          contextContainer: cont
        });
      } else if (serverLists) {
        setDriverActionNotice('Mở danh sách tài xế để lấy hồ sơ được phân công từ máy chủ.');
        setActiveTab('drivers');
      } else {
        setSelectedDriverModal({
          id: `drv-cont-${cont.containerCode}`,
          driverCode: 'DRV-FC-LIVE',
          fullName: cont.driverName || 'Nguyễn Văn Tài',
          phone: cont.driverPhone || '0903 812 456',
          email: 'driver@ccadro-fleet.vn',
          dateOfBirth: '14/05/1988',
          nationalId: '0790 8800 4129',
          hometown: 'TP. Hồ Chí Minh',
          licenseClass: 'FC',
          licenseNumber: cont.driverLicense || 'GPLX Hạng FC',
          licenseExpiryDate: '18/10/2029',
          experienceYears: 9,
          liveStatus: cont.status === 'IN_TRANSIT' ? 'ON_TRIP' : 'AVAILABLE',
          rating: cont.driverSafetyScore || 4.95,
          totalTrips: 310,
          onTimeRate: 99.1,
          ecoScore: 96,
          greenKmTotal: 34500,
          hosContinuousMin: cont.status === 'IN_TRANSIT' ? 110 : 0,
          hosDailyMin: 240,
          preTripPassed: true,
          preTripTime: 'Đạt chuẩn 6/6 hạng mục',
          assignedVehiclePlate: cont.licensePlate,
          assignedVehicleType: cont.vehicleType,
          assignedContainerCode: cont.containerCode,
          assignedShipmentCode: cont.shipmentCode,
          currentRoute: `${cont.originName} ➔ ${cont.destinationName}`,
          eSealNumber: cont.eSealNumber,
          safetyCerts: ['Eco-Driving GLEC v3', 'An Toàn Container'],
          recentReviews: [],
          contextContainer: cont
        });
      }
    },
    [enrichedDrivers, serverLists]
  );

  const handleCopyPhone = useCallback((phone) => {
    if (!phone) return;
    if (navigator?.clipboard?.writeText) {
      navigator.clipboard.writeText(phone).catch(() => {});
    }
    setCopiedPhone(phone);
    setTimeout(() => setCopiedPhone(null), 2000);
  }, []);

  const handleCreateDriver = async (e) => {
    e.preventDefault();
    if (!newDriverForm.fullName.trim() || !newDriverForm.phone.trim()) return;
    const generatedCode =
      newDriverForm.driverCode.trim() ||
      `DRV-${newDriverForm.licenseClass}-${String(driverDirectory.length + 1).padStart(3, '0')}`;
    const payload = {
      driverCode: generatedCode,
      fullName: newDriverForm.fullName.trim(),
      phone: newDriverForm.phone.trim(),
      email: `${generatedCode.toLowerCase()}@ccadro-fleet.vn`,
      dateOfBirth: newDriverForm.dateOfBirth || '15/06/1990',
      nationalId: newDriverForm.nationalId || '0790 9001 6420',
      hometown: newDriverForm.hometown || 'TP. Hồ Chí Minh',
      licenseClass: newDriverForm.licenseClass || 'FC',
      licenseNumber: newDriverForm.licenseNumber.trim() || '7901-9900-4210',
      licenseExpiryDate: newDriverForm.licenseExpiryDate || '31/12/2030',
      experienceYears: Number(newDriverForm.experienceYears) || 5,
      assignedVehiclePlate: newDriverForm.assignedVehiclePlate || '51C-990.12',
      assignedVehicleType: newDriverForm.assignedVehicleType || 'Xe đầu kéo điện (EV) • 40T BEV',
      safetyCerts: ['Eco-Driving GLEC v3', `GPLX Hạng ${newDriverForm.licenseClass || 'FC'}`]
    };

    let backendId = null;
    try {
      const res = await api.createDriver(payload);
      backendId = res?.result?.id || res?.data?.id || res?.id || null;
    } catch (_) {
      // Fall back smoothly when backend offline
    }

    const newRecord = {
      id: backendId || `drv-${Date.now()}`,
      backendId,
      driverCode: generatedCode,
      fullName: payload.fullName,
      phone: payload.phone,
      email: `${generatedCode.toLowerCase()}@ccadro-fleet.vn`,
      dateOfBirth: newDriverForm.dateOfBirth || '15/06/1990',
      nationalId: newDriverForm.nationalId || '0790 9001 6420',
      hometown: newDriverForm.hometown || 'TP. Hồ Chí Minh',
      licenseClass: newDriverForm.licenseClass || 'FC',
      licenseNumber: payload.licenseNumber,
      licenseExpiryDate: newDriverForm.licenseExpiryDate || '31/12/2030',
      experienceYears: Number(newDriverForm.experienceYears) || 5,
      status: 'AVAILABLE',
      rating: 5.0,
      totalTrips: 1,
      onTimeRate: 100.0,
      ecoScore: 98,
      greenKmTotal: 420,
      violationsCount: 0,
      hosContinuousMin: 0,
      hosDailyMin: 0,
      preTripPassed: true,
      preTripTime: 'Vừa kiểm định hồ sơ mới',
      assignedVehiclePlate: newDriverForm.assignedVehiclePlate || '51C-990.12',
      assignedVehicleType: newDriverForm.assignedVehicleType || 'Xe đầu kéo điện (EV) • 40T BEV',
      safetyCerts: ['Eco-Driving GLEC v3', `GPLX Hạng ${newDriverForm.licenseClass || 'FC'}`],
      recentReviews: []
    };

    setDriverDirectory((prev) => {
      const next = [newRecord, ...prev];
      saveStoredDriversDirectory(next);
      return next;
    });
    setShowAddDriverModal(false);
    setNewDriverForm({
      fullName: '',
      phone: '',
      driverCode: '',
      licenseNumber: '',
      licenseClass: 'FC',
      licenseExpiryDate: '31/12/2030',
      experienceYears: 5,
      hometown: 'TP. Hồ Chí Minh',
      dateOfBirth: '15/06/1990',
      nationalId: '0790 9001 6420',
      assignedVehiclePlate: '51C-990.12',
      assignedVehicleType: 'Xe đầu kéo điện (EV) • 40T BEV'
    });
    setDriverActionNotice(
      `Đã tiếp nhận & lưu hồ sơ tài xế ${newRecord.fullName} (${generatedCode}).`
    );
    setTimeout(() => setDriverActionNotice(null), 4000);
  };

  const handleToggleDriverStatus = async (driver, nextStatus) => {
    if (driver.backendId) {
      api.updateDriverStatus(driver.backendId, nextStatus).catch(() => {});
    }
    setDriverDirectory((prev) => {
      const next = prev.map((d) =>
        d.id === driver.id || d.driverCode === driver.driverCode ? { ...d, status: nextStatus } : d
      );
      saveStoredDriversDirectory(next);
      return next;
    });
    if (selectedDriverModal && selectedDriverModal.id === driver.id) {
      setSelectedDriverModal((prev) =>
        prev ? { ...prev, liveStatus: nextStatus, status: nextStatus } : prev
      );
    }
    setDriverActionNotice(
      `Đã cập nhật trạng thái tài xế ${driver.fullName} sang ${
        nextStatus === 'AVAILABLE'
          ? 'Sẵn sàng nhận chuyến'
          : nextStatus === 'ON_TRIP'
            ? 'Đang chạy'
            : 'Nghỉ ca (HOS)'
      }.`
    );
    setTimeout(() => setDriverActionNotice(null), 3500);
  };

  const handleAssignDriverToShipment = async (driver, shipmentCode) => {
    const targetShip = userOwnShipments.find((s) => s.shipmentCode === shipmentCode);
    if (!targetShip) return;

    // Persist assignment to DB if container exists on backend
    if (targetShip.containerCode) {
      api
        .assignContainerTrip(targetShip.containerCode, {
          assignedShipmentCode: shipmentCode,
          assignedDriverId: driver.backendId || undefined,
          driverName: driver.fullName,
          driverPhone: driver.phone,
          driverLicense: `GPLX Hạng ${driver.licenseClass || 'FC'} • ${driver.experienceYears || 7} năm kinh nghiệm`,
          vehicleLicensePlate: driver.assignedVehiclePlate || targetShip.licensePlate
        })
        .catch(() => {});
    }

    setAllShipments((prev) => {
      const next = prev.map((s) =>
        s.shipmentCode === shipmentCode
          ? {
              ...s,
              driverName: driver.fullName,
              driverPhone: driver.phone,
              driverLicense: `GPLX Hạng ${driver.licenseClass || 'FC'} • ${driver.experienceYears || 7} năm kinh nghiệm`,
              driverSafetyScore: driver.rating || 4.95
            }
          : s
      );
      saveStoredUserShipments(next);
      return next;
    });
    setAssignModalDriver(null);
    setDriverActionNotice(
      `Đã điều phối tài xế ${driver.fullName} phụ trách container ${targetShip.containerCode} (${shipmentCode}).`
    );
    setTimeout(() => setDriverActionNotice(null), 4500);
  };

  const handleSubmitDriverReview = async (driver) => {
    if (!driver || driverFeedbackSubmitting) return;
    const commentText = driverFeedbackNote.trim();
    const authorText = user?.companyName || user?.fullName || 'Khách hàng';
    setDriverFeedbackSubmitting(true);
    try {
      let saved = null;
      if (driver.backendId) {
        const response = await api.submitDriverReview(driver.backendId, {
          authorName: authorText,
          shipmentCode: driver.assignedShipmentCode || undefined,
          rating: driverFeedbackRating,
          comment: commentText
        });
        if (response?.code !== 1000 || !response.result?.id) throw new Error('Máy chủ chưa xác nhận lưu đánh giá.');
        saved = response.result;
      } else if (!demoIdentity) {
        throw new Error('Không tìm thấy tài xế trên máy chủ. Vui lòng tải lại danh sách.');
      }
      const newReview = {
        id: saved?.id || `rev-${Date.now()}`, author: saved?.authorName || authorText,
        rating: saved?.rating ?? driverFeedbackRating, date: 'Vừa xong',
        comment: saved?.comment ?? commentText, handlingStatus: saved?.handlingStatus || 'OPEN',
        resolution: saved?.resolution || ''
      };
      const update = (d) => ({ ...d,
        recentReviews: [newReview, ...(d.recentReviews || [])],
        rating: saved?.driverRating ?? d.rating
      });
      setDriverDirectory((prev) => {
        const next = prev.map((d) => d.id === driver.id || d.driverCode === driver.driverCode ? update(d) : d);
        if (demoIdentity) saveStoredDriversDirectory(next);
        return next;
      });
      setSelectedDriverModal((prev) => prev ? update(prev) : prev);
      setDriverFeedbackNote('');
      setDriverActionNotice(`Đã gửi đánh giá ${newReview.rating}★ cho tài xế ${driver.fullName}. Bộ phận kiểm duyệt sẽ tiếp nhận phản hồi.`);
    } catch (error) {
      setDriverActionNotice(`Chưa gửi được đánh giá: ${error.message || 'Vui lòng thử lại.'}`);
    } finally { setDriverFeedbackSubmitting(false); }
  };

  const openDriverChat = useCallback((driverCode) => {
    setChatTargetDriverCode(driverCode || 'DRV-FC-001');
    setChatModalOpen(true);
  }, []);

  const openChatFromContainer = useCallback(
    (cont) => {
      const phoneClean = (cont?.driverPhone || '').replace(/\s+/g, '');
      const found =
        enrichedDrivers.find(
          (d) =>
            (cont?.driverName &&
              d.fullName.toLowerCase().trim() === cont.driverName.toLowerCase().trim()) ||
            (phoneClean && (d.phone || '').replace(/\s+/g, '') === phoneClean) ||
            (cont?.containerCode && d.assignedContainerCode === cont.containerCode)
        ) || enrichedDrivers[0];
      openDriverChat(found?.driverCode || 'DRV-FC-001');
    },
    [enrichedDrivers, openDriverChat]
  );

  // Filtered containers for the Containers Monitoring Tab (Elastic Search)
  const containerScopedList = useMemo(() => {
    return userOwnShipments.filter((ship) => {
      if (containerStatusFilter === 'IN_TRANSIT' && ship.status !== 'IN_TRANSIT') return false;
      if (containerStatusFilter === 'COMPLETED' && ship.status !== 'COMPLETED') return false;
      if (containerTypeFilter !== 'ALL' && ship.containerTypeId !== containerTypeFilter)
        return false;
      return true;
    });
  }, [userOwnShipments, containerStatusFilter, containerTypeFilter]);

  const elasticContainersResult = useMemo(
    () =>
      elasticSearchMatch(containerScopedList, containerSearch, [
        'containerCode',
        'shipmentCode',
        'driverName',
        'driverPhone',
        'licensePlate',
        'originName',
        'destinationName',
        'eSealNumber'
      ]),
    [containerScopedList, containerSearch]
  );
  const containerPage = useListPage(
    containerRemote.enabled ? userOwnShipments : elasticContainersResult.items,
    containerRemote,
    [containerSearch, containerStatusFilter, containerTypeFilter]
  );
  const filteredContainers = containerPage.items;

  // User-decided live route tracking state (allows user to freely decide Origin & Destination anytime)
  const [liveOriginId, setLiveOriginId] = useState('catlai');
  const [liveDestId, setLiveDestId] = useState('vsip');
  const [trackingSource, setTrackingSource] = useState('interactive'); // 'interactive' (Tuyến tự chọn) | 'shipment' (Vận đơn đã đặt)
  const [interactiveProgress, setInteractiveProgress] = useState(0.0);
  const [interactiveSpeedKmh] = useState(0);

  // Active shipment currently selected for tracking inspection
  const activeShipment = useMemo(() => {
    if (userOwnShipments.length === 0) return null;
    return (
      userOwnShipments.find((s) => s.shipmentCode === selectedCode) || userOwnShipments[0] || null
    );
  }, [userOwnShipments, selectedCode]);

  // Determine current active nodes for tracking (user-decided or active shipment)
  const trackingOriginNode = useMemo(() => {
    const id =
      trackingSource === 'shipment' && activeShipment ? activeShipment.originId : liveOriginId;
    return HUB_CORRIDOR_DIRECTORY.find((h) => h.id === id) || HUB_CORRIDOR_DIRECTORY[0];
  }, [trackingSource, activeShipment, liveOriginId]);

  const trackingDestNode = useMemo(() => {
    const id =
      trackingSource === 'shipment' && activeShipment ? activeShipment.destinationId : liveDestId;
    return HUB_CORRIDOR_DIRECTORY.find((h) => h.id === id) || HUB_CORRIDOR_DIRECTORY[1];
  }, [trackingSource, activeShipment, liveDestId]);

  const trackingOriginLabel = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment) return activeShipment.originName;
    return `${trackingOriginNode.label}, ${trackingOriginNode.area}`;
  }, [trackingSource, activeShipment, trackingOriginNode]);

  const trackingDestLabel = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment) return activeShipment.destinationName;
    return `${trackingDestNode.label}, ${trackingDestNode.area}`;
  }, [trackingSource, activeShipment, trackingDestNode]);

  // Turn-by-turn road route strictly calculated from the user-decided Origin and Destination
  const currentLiveRoute = useMemo(() => {
    const oId =
      trackingSource === 'shipment' && activeShipment ? activeShipment.originId : liveOriginId;
    const dId =
      trackingSource === 'shipment' && activeShipment ? activeShipment.destinationId : liveDestId;
    return getRealRoadRoute(oId, dId);
  }, [trackingSource, activeShipment, liveOriginId, liveDestId]);

  const trackingWaypoints = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment?.waypoints?.length > 5) {
      return activeShipment.waypoints;
    }
    return currentLiveRoute.points || [];
  }, [trackingSource, activeShipment, currentLiveRoute]);

  const trackingProgress = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment) {
      return Number(activeShipment.progress) || 0;
    }
    return interactiveProgress;
  }, [trackingSource, activeShipment, interactiveProgress]);

  const trackingSpeedKmh = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment) {
      return Number(activeShipment.speedKmh) || 52;
    }
    return interactiveSpeedKmh;
  }, [trackingSource, activeShipment, interactiveSpeedKmh]);

  const trackingDistanceKm = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment) {
      return Number(activeShipment.distanceKm) || currentLiveRoute.distanceKm;
    }
    return currentLiveRoute.distanceKm;
  }, [trackingSource, activeShipment, currentLiveRoute]);

  const trackingTraveledKm = useMemo(() => {
    return Number(((trackingProgress / 100) * trackingDistanceKm).toFixed(1));
  }, [trackingProgress, trackingDistanceKm]);

  const trackingRemainingKm = useMemo(() => {
    return Number(Math.max(0, trackingDistanceKm - trackingTraveledKm).toFixed(1));
  }, [trackingDistanceKm, trackingTraveledKm]);

  const trackingEtaMinutes = useMemo(() => {
    if (trackingRemainingKm <= 0) return 0;
    return Math.max(1, Math.round((trackingRemainingKm / Math.max(20, trackingSpeedKmh)) * 60));
  }, [trackingRemainingKm, trackingSpeedKmh]);

  // Vehicle position on map
  const trackingVehiclePosition = useMemo(() => {
    if (!trackingWaypoints || trackingWaypoints.length === 0) return [10.7623, 106.7824];
    return interpolateRoadPosition(trackingWaypoints, trackingProgress);
  }, [trackingWaypoints, trackingProgress]);

  // Highway Checkpoints along user-decided route
  const trackingCheckpoints = useMemo(() => {
    return buildRouteCheckpoints(
      trackingOriginNode.id,
      trackingDestNode.id,
      trackingOriginLabel,
      trackingDestLabel,
      trackingDistanceKm,
      trackingProgress
    );
  }, [
    trackingOriginNode,
    trackingDestNode,
    trackingOriginLabel,
    trackingDestLabel,
    trackingDistanceKm,
    trackingProgress
  ]);

  // Smart Container IoT Telematics & E-Seal computed state
  const currentContainerCode = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment?.containerCode) {
      return activeShipment.containerCode;
    }
    return 'TCKU-781920-4';
  }, [trackingSource, activeShipment]);

  const currentESealNumber = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment?.eSealNumber) {
      return activeShipment.eSealNumber;
    }
    return 'VN-CUST-819204';
  }, [trackingSource, activeShipment]);

  const currentShockG = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment?.shockG != null) {
      return Number(activeShipment.shockG);
    }
    return 0.22;
  }, [trackingSource, activeShipment]);

  const currentSupplyAirTempC = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment?.supplyAirTempC != null) {
      return activeShipment.supplyAirTempC;
    }
    return -18.4;
  }, [trackingSource, activeShipment]);

  const currentReturnAirTempC = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment?.returnAirTempC != null) {
      return activeShipment.returnAirTempC;
    }
    return -17.9;
  }, [trackingSource, activeShipment]);

  const currentHumidityPct = useMemo(() => {
    if (trackingSource === 'shipment' && activeShipment?.humidityPct != null) {
      return activeShipment.humidityPct;
    }
    return 88;
  }, [trackingSource, activeShipment]);

  // Subscribe to authentic Backend SSE & Live Fleet Telemetry (Zero synthetic client Math.random simulation)
  useEffect(() => {
    let active = true;
    const applyLiveSnapshots = (list) => {
      if (!active || !Array.isArray(list) || list.length === 0) return;
      setDbSyncState('LIVE_DB');
      setLastDbSync(new Date().toLocaleTimeString('vi-VN'));
      setAllShipments((prev) =>
        prev.map((s) => {
          const hit = list.find(
            (item) =>
              (item.shipmentCode && item.shipmentCode === s.shipmentCode) ||
              (item.containerCode && item.containerCode === s.containerCode)
          );
          if (!hit) return s;
          return {
            ...s,
            progress: hit.progressPercent != null ? Number(hit.progressPercent) : s.progress,
            speedKmh: hit.speedKmh != null ? Number(hit.speedKmh) : s.speedKmh,
            traveledKm:
              hit.traveledDistanceKm != null ? Number(hit.traveledDistanceKm) : s.traveledKm,
            remainingKm:
              hit.remainingDistanceKm != null ? Number(hit.remainingDistanceKm) : s.remainingKm,
            etaMinutes: hit.etaMinutes != null ? Number(hit.etaMinutes) : s.etaMinutes,
            supplyAirTempC: hit.supplyAirTempC ?? s.supplyAirTempC,
            currentLocation:
              hit.lastLocationName ||
              (hit.latitude != null
                ? `GPS ${Number(hit.latitude).toFixed(4)}, ${Number(hit.longitude).toFixed(4)} (${hit.dataSource || 'LIVE_DB'})`
                : s.currentLocation)
          };
        })
      );
    };

    if (typeof api?.getLiveFleetTelemetry === 'function') {
      api
        .getLiveFleetTelemetry(user?.customerId)
        .then((res) => {
          const list = res?.result || res?.data || res;
          applyLiveSnapshots(list);
        })
        .catch(() => {});
    }

    let eventSource = null;
    if (typeof window !== 'undefined' && typeof window.EventSource !== 'undefined') {
      try {
        const base = gatewayUrl('/api/v1/tracking/stream');
        const token =
          window.localStorage.getItem('ccadro_access_token_v1') ||
          window.sessionStorage.getItem('ccadro_access_token_v1');
        const url = token ? `${base}?token=${encodeURIComponent(token)}` : base;
        eventSource = new AuthenticatedEventSource(url);
        eventSource.addEventListener('fleet-snapshot', (evt) => {
          try {
            applyLiveSnapshots(JSON.parse(evt.data));
          } catch (_) {
            // ignore
          }
        });
        eventSource.addEventListener('fleet-telemetry-update', (evt) => {
          try {
            const single = JSON.parse(evt.data);
            if (single) applyLiveSnapshots([single]);
          } catch (_) {
            // ignore
          }
        });
      } catch (_) {
        // ignore offline EventSource
      }
    }

    return () => {
      active = false;
      if (eventSource) eventSource.close();
    };
  }, [user?.customerId]);

  // Handle switching / deciding route interactively
  const handleSelectRoute = (oId, dId) => {
    setLiveOriginId(oId);
    setLiveDestId(dId);
    setInteractiveProgress(0.0);
    setTrackingSource('interactive');
    if (mapInstanceRef.current) {
      const newRoute = getRealRoadRoute(oId, dId);
      if (newRoute.points && newRoute.points.length > 0) {
        const bounds = L.latLngBounds(newRoute.points);
        mapInstanceRef.current.fitBounds(bounds, { padding: [40, 40], maxZoom: 13 });
      }
    }
  };

  const handleSwapRoute = () => {
    handleSelectRoute(liveDestId, liveOriginId);
  };

  // Reset progress to 0% to allow testing departure from origin depot
  const handleResetTripProgress = (shipmentCode) => {
    setAllShipments((prev) => {
      const updated = prev.map((s) => {
        if (s.shipmentCode !== shipmentCode) return s;
        const dist = Number(s.distanceKm) || 28.9;
        return {
          ...s,
          progress: 0.0,
          traveledKm: 0.0,
          remainingKm: dist,
          status: 'IN_TRANSIT',
          etaMinutes: s.initialEtaMinutes || Math.round((dist / 52) * 60),
          statusLabel: 'Đang di chuyển trên hành lang xanh 3D',
          currentLocation: `Cổng xuất bến ${s.originName?.split(',')[0] || ''}`
        };
      });
      saveStoredUserShipments(updated);
      return updated;
    });
  };

  const handleResetCurrentProgress = () => {
    if (trackingSource === 'shipment' && activeShipment) {
      handleResetTripProgress(activeShipment.shipmentCode);
    } else {
      setInteractiveProgress(0.0);
    }
  };

  const handleBookCurrentRoute = () => {
    setBookingForm((prev) => ({
      ...prev,
      originId: trackingOriginNode.id,
      destinationId: trackingDestNode.id
    }));
    setActiveTab('booking');
  };

  useEffect(() => {
    if (followVehicle && mapInstanceRef.current && trackingVehiclePosition) {
      mapInstanceRef.current.panTo(trackingVehiclePosition, { animate: true, duration: 0.8 });
    }
  }, [followVehicle, trackingVehiclePosition]);

  // Live scientific quote calculation for Booking tab (GLEC v3.0 & Pareto UC05)
  const bookingQuote = useMemo(() => {
    const originNode =
      HUB_CORRIDOR_DIRECTORY.find((n) => n.id === bookingForm.originId) ||
      HUB_CORRIDOR_DIRECTORY[0];
    const destNode =
      HUB_CORRIDOR_DIRECTORY.find((n) => n.id === bookingForm.destinationId) ||
      HUB_CORRIDOR_DIRECTORY[1];
    const powertrain = POWERTRAINS.find((p) => p.id === bookingForm.powertrainId) || POWERTRAINS[0];
    const fleetConfig =
      STANDARD_FLEET_CATALOG.find((f) => f.powertrainId === bookingForm.powertrainId) ||
      STANDARD_FLEET_CATALOG[0];

    const originCoords = NODE_COORDINATES[originNode.id] || [10.7623, 106.7824];
    const destCoords = NODE_COORDINATES[destNode.id] || [10.9242, 106.7145];

    const glecQuote = calculateDetailedGlecQuote({
      originId: originNode.id,
      destinationId: destNode.id,
      cargoWeightTons: bookingForm.cargoWeightTons,
      powertrainId: bookingForm.powertrainId,
      paretoModeId: bookingForm.paretoModeId
    });

    return {
      originNode,
      destNode,
      originCoords,
      destCoords,
      powertrain,
      fleetConfig,
      ...glecQuote
    };
  }, [bookingForm]);

  // Real-time KPI aggregations from userOwnShipments
  const kpiStats = useMemo(() => {
    const totalOrders = serverLists
      ? Number(orderTotals.data?.active || 0)
      : userOwnShipments.length;
    const inTransitCount = serverLists
      ? Number(orderTotals.data?.in_transit || 0)
      : userOwnShipments.filter((s) => s.status === 'IN_TRANSIT').length;
    const completedCount = serverLists
      ? Number(orderTotals.data?.completed || 0)
      : userOwnShipments.filter((s) => s.status === 'COMPLETED').length;
    const totalSavedCo2 =
      Math.round(userOwnShipments.reduce((acc, s) => acc + (Number(s.co2SavedKg) || 0), 0) * 10) /
      10;
    const totalBaselineCo2 =
      Math.round(
        userOwnShipments.reduce((acc, s) => acc + (Number(s.baselineCo2Kg) || 0), 0) * 10
      ) / 10;
    const totalActualCo2 =
      Math.round(userOwnShipments.reduce((acc, s) => acc + (Number(s.actualCo2Kg) || 0), 0) * 10) /
      10;
    const totalTonneKm = Math.round(
      userOwnShipments.reduce(
        (acc, s) => acc + (Number(s.distanceKm) || 0) * (Number(s.cargoWeightTons) || 0),
        0
      )
    );
    const totalCostVnd = userOwnShipments.reduce(
      (acc, s) => acc + (Number(s.estimatedCostVnd) || 0),
      0
    );

    const evCount = userOwnShipments.filter((s) => s.powertrainId === 'ev').length;
    const euro5Count = userOwnShipments.filter((s) => s.powertrainId === 'euro5').length;
    const dieselCount = Math.max(0, totalOrders - evCount - euro5Count);

    return {
      totalOrders,
      inTransitCount,
      completedCount,
      totalSavedCo2: serverLists ? Number(orderTotals.data?.saved_co2 || 0) : totalSavedCo2,
      totalBaselineCo2: serverLists
        ? Number(orderTotals.data?.baseline_co2 || 0)
        : totalBaselineCo2,
      totalActualCo2: serverLists ? Number(orderTotals.data?.actual_co2 || 0) : totalActualCo2,
      totalTonneKm,
      totalCostVnd,
      evCount,
      euro5Count,
      dieselCount
    };
  }, [userOwnShipments, serverLists, orderTotals.data]);

  const handleCreateShipment = async (e) => {
    e.preventDefault();
    if (bookingLock.current) return;
    setBookingError('');
    setBookingSuccess(null);
    if (!serverLists || !user?.username || !user?.customerId) {
      setBookingError(
        'Đăng nhập tài khoản khách đã liên kết doanh nghiệp để lưu vận đơn trên máy chủ.'
      );
      return;
    }
    bookingLock.current = true;
    setBookingBusy(true);
    try {
      const saved = await submitShipmentBooking(user.username, {
        shipmentCode: `SH-${new Date().getFullYear()}-${crypto.randomUUID().slice(0, 12)}`,
        customerId: user.customerId,
        originName: `${bookingQuote.originNode.label}, ${bookingQuote.originNode.area}`,
        originAddress: bookingQuote.originNode.label,
        originLatitude: bookingQuote.originCoords[0],
        originLongitude: bookingQuote.originCoords[1],
        destinationName: `${bookingQuote.destNode.label}, ${bookingQuote.destNode.area}`,
        destinationAddress: bookingQuote.destNode.label,
        destinationLatitude: bookingQuote.destCoords[0],
        destinationLongitude: bookingQuote.destCoords[1],
        cargoWeightTons: Number(bookingForm.cargoWeightTons),
        cargoType: bookingForm.cargoType || 'Hàng khô',
        pickupTimePlanned: new Date(
          `${bookingForm.pickupDate}T${bookingForm.pickupTime}`
        ).toISOString(),
        notes: bookingForm.notes || '',
        requestedPowertrain: bookingForm.powertrainId,
        containerTypeRequired:
          bookingForm.containerTypeId === '40_REEFER'
            ? 'REEFER_40FT'
            : bookingForm.containerTypeId === '20_STD'
              ? 'DRY_20FT'
              : 'DRY_40FT'
      });
      setSelectedCode(saved.shipmentCode);
      orderRemote.reload();
      setBookingSuccess(
        `Máy chủ đã lưu vận đơn ${saved.shipmentCode}. Trạng thái: chờ điều phối. Điều hành sẽ phân công xe và tài xế.`
      );
      // Booking does not create containers, payments, contracts, telemetry or carbon.
    } catch (failure) {
      let retry = false;
      try {
        retry = Boolean(pendingBooking(user.username));
      } catch {
        retry = true;
      }
      setBookingError(
        `${failure.message || 'Không kết nối được máy chủ'}. ${retry ? 'Chưa xác nhận được kết quả. Bấm gửi lại để kiểm tra đúng yêu cầu trước; hệ thống không tạo đơn mới.' : 'Dữ liệu chưa được lưu. Kiểm tra thông tin rồi gửi lại.'}`
      );
    } finally {
      bookingLock.current = false;
      setBookingBusy(false);
    }
  };

  const handleCompleteOrderEpod = async (shipmentCode) => {
    if (serverLists) {
      setBookingError(
        'Xác nhận giao hàng do tài xế được phân công thực hiện trên máy chủ. Báo cáo CO₂ có sau khi kết thúc cả chuyến và khai nhiên liệu.'
      );
      return;
    }
    setAllShipments((prev) => {
      const updated = prev.map((s) => {
        if (s.shipmentCode !== shipmentCode) return s;
        return {
          ...s,
          status: 'COMPLETED',
          statusLabel: 'Khách hàng đã xác nhận nhận hàng',
          progress: 100,
          speedKmh: 0,
          etaMinutes: 0,
          corridorState: 'HOÀN TẤT GIAO NHẬN 100%'
        };
      });
      saveStoredUserShipments(updated);
      return updated;
    });
    const linkedContract = contractByShipmentMap[shipmentCode];
    if (linkedContract && linkedContract.contractStatus !== 'SETTLED') {
      await settleCustomerContractWithEpod(linkedContract.contractNumber, {
        epodSignerName: user?.fullName || user?.companyName || 'Customer B2B',
        notes: `Nghiệm thu ePOD tự động từ vận đơn ${shipmentCode}`
      });
      await Promise.all([syncContractsFromDb(), syncPaymentsFromDb()]);
    }
    setBookingSuccess(
      `Đã ghi nhận xác nhận nhận hàng, chốt đối soát hợp đồng & lưu báo cáo minh họa cho vận đơn ${shipmentCode}!`
    );
  };

  const handleDeleteOrder = (shipmentCode) => {
    const actor = user?.username || 'customer';
    const deletedAt = new Date().toISOString();
    setAllShipments((prev) => {
      const target = prev.find((s) => s.shipmentCode === shipmentCode);
      if (target?.backendId) {
        api.softDeleteShipment(target.backendId, actor).catch(() => {});
      }
      const updated = prev.map((s) =>
        s.shipmentCode === shipmentCode ? { ...s, isDeleted: true, deletedAt, deletedBy: actor } : s
      );
      saveStoredUserShipments(updated);
      return updated;
    });
    setBookingSuccess(
      `Đã xóa mềm vận đơn ${shipmentCode} (chuyển vào Thùng rác, có thể khôi phục).`
    );
  };

  const handleRestoreOrder = (shipmentCode) => {
    setAllShipments((prev) => {
      const target = prev.find((s) => s.shipmentCode === shipmentCode);
      if (target?.backendId) {
        api.restoreShipment(target.backendId).catch(() => {});
      }
      const updated = prev.map((s) =>
        s.shipmentCode === shipmentCode
          ? { ...s, isDeleted: false, deletedAt: null, deletedBy: null }
          : s
      );
      saveStoredUserShipments(updated);
      return updated;
    });
    setBookingSuccess(`Đã khôi phục vận đơn ${shipmentCode} về danh sách đang hoạt động.`);
  };

  const handleDownloadCertificate = (shipment) => {
    const payload = {
      reportType: 'DEMO_COMPARISON_NOT_CERTIFIED',
      notice: 'Số liệu mô phỏng, không phải báo cáo đo lường hoặc chứng nhận ISO 14083',
      issuer: 'CCADRO Green Supply Chain Carbon Ledger',
      shipmentCode: shipment.shipmentCode,
      customer: shipment.customerName,
      customerId: shipment.customerId,
      username: shipment.createdByUsername,
      route: `${shipment.originName} -> ${shipment.destinationName}`,
      distanceKm: shipment.distanceKm,
      cargoWeightTons: shipment.cargoWeightTons,
      vehicleType: shipment.vehicleType,
      licensePlate: shipment.licensePlate,
      baselineEmissionsKgCo2e: shipment.baselineCo2Kg,
      actualEmissionsKgCo2e: shipment.actualCo2Kg,
      avoidedEmissionsKgCo2e: shipment.co2SavedKg,
      reductionPercentage: `${shipment.co2ReductionPct}%`,
      verificationSha256: shipment.certificateHash,
      issuedAt: new Date().toISOString()
    };
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `VERDANT-DEMO-${shipment.shipmentCode}.json`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleSignOut = async () => {
    const outcome = await logout();
      if (outcome?.success === false) return;
    navigate('/login');
  };

  const currentNavMeta = useMemo(() => {
    for (const sec of SIDEBAR_SECTIONS) {
      const found = sec.items.find((i) => i.id === activeTab);
      if (found) return found;
    }
    return SIDEBAR_SECTIONS[0].items[0];
  }, [activeTab]);

  const cardBg = isDark ? 'rgba(11, 25, 20, 0.92)' : '#ffffff';
  const cardBorder = isDark
    ? '1px solid rgba(110, 231, 183, 0.16)'
    : '1px solid rgba(15, 23, 42, 0.09)';
  const subtleBg = isDark ? 'rgba(15, 23, 42, 0.58)' : '#f8fafc';

  return (
    <div
      className="lp-root app-container"
      style={{
        background: isDark ? '#040f0c' : '#f1f7f4',
        color: isDark ? '#f1f5f9' : '#0f172a'
      }}
    >
      {/* ══════════════════════════════════════════════════════════════════
          1. COLLAPSIBLE CUSTOMER B2B SIDEBAR (UNIFIED ADMIN SHELL + MOBILE DRAWER)
      ══════════════════════════════════════════════════════════════════ */}
      <aside
        className={`sidebar ${isSidebarCollapsed ? 'collapsed' : ''}`}
        style={{
          background: isDark ? '#061611' : '#ffffff',
          borderRight: isDark
            ? '1px solid rgba(110, 231, 183, 0.14)'
            : '1px solid rgba(15, 23, 42, 0.08)'
        }}
      >
        {/* Sidebar Brand Header */}
        <div
          style={{
            padding: isSidebarCollapsed ? '20px 10px 16px' : '20px 18px 16px',
            borderBottom: isDark
              ? '1px solid rgba(255,255,255,0.06)'
              : '1px solid rgba(15,23,42,0.06)',
            display: 'flex',
            flexDirection: 'column',
            gap: 12
          }}
        >
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: isSidebarCollapsed ? 'center' : 'space-between'
            }}
          >
            <button
              type="button"
              onClick={() => navigate('/')}
              style={{
                background: 'transparent',
                border: 'none',
                color: 'inherit',
                cursor: 'pointer',
                padding: 0,
                textAlign: 'left',
                display: 'inline-flex',
                alignItems: 'center'
              }}
              title={`Về trang chủ ${BRAND_NAME}`}
            >
              <CcadroLogo
                size={36}
                showText={!isSidebarCollapsed}
                title={BRAND_NAME}
                subtitle="HỆ THỐNG KHÁCH HÀNG"
              />
            </button>

            {!isSidebarCollapsed && (
              <button
                type="button"
                onClick={() => setIsSidebarCollapsed(true)}
                title="Thu gọn thanh bên"
                style={{
                  background: 'rgba(148, 163, 184, 0.12)',
                  border: '1px solid rgba(148, 163, 184, 0.2)',
                  color: 'inherit',
                  borderRadius: 8,
                  width: 30,
                  height: 30,
                  display: 'inline-flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  cursor: 'pointer'
                }}
              >
                <PanelLeftClose size={15} />
              </button>
            )}
          </div>

          {/* Toggle Expand button when collapsed */}
          {isSidebarCollapsed && (
            <div style={{ display: 'flex', justifyContent: 'center' }}>
              <button
                type="button"
                onClick={() => setIsSidebarCollapsed(false)}
                title="Mở rộng thanh bên"
                style={{
                  background: 'rgba(16, 185, 129, 0.14)',
                  border: '1px solid rgba(16, 185, 129, 0.35)',
                  color: '#10b981',
                  borderRadius: 8,
                  width: 34,
                  height: 34,
                  display: 'inline-flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  cursor: 'pointer'
                }}
              >
                <PanelLeftOpen size={16} />
              </button>
            </div>
          )}

          {/* Active Partner Workspace Card */}
          {!isSidebarCollapsed ? (
            <div
              style={{
                padding: '10px 12px',
                borderRadius: 12,
                background: isDark ? 'rgba(16, 185, 129, 0.1)' : 'rgba(16, 185, 129, 0.08)',
                border: '1px solid rgba(16, 185, 129, 0.28)'
              }}
            >
              <div
                style={{
                  fontSize: '0.68rem',
                  fontWeight: 800,
                  color: '#10b981',
                  letterSpacing: '0.05em',
                  textTransform: 'uppercase'
                }}
              >
                ● MÃ ĐỐI TÁC: {user?.customerId || 'B2B_PARTNER'}
              </div>
              <div
                style={{
                  fontSize: '0.84rem',
                  fontWeight: 800,
                  marginTop: 2,
                  whiteSpace: 'nowrap',
                  overflow: 'hidden',
                  textOverflow: 'ellipsis'
                }}
              >
                {user?.companyName || user?.fullName || 'Doanh Nghiệp B2B'}
              </div>
              <div style={{ fontSize: '0.72rem', opacity: 0.72 }}>
                Tài khoản: <code>@{user?.username || 'user'}</code>
              </div>
            </div>
          ) : (
            <div
              style={{
                textAlign: 'center',
                padding: '6px 4px',
                borderRadius: 8,
                background: isDark ? 'rgba(16, 185, 129, 0.1)' : 'rgba(16, 185, 129, 0.08)',
                border: '1px solid rgba(16, 185, 129, 0.28)',
                fontSize: '0.68rem',
                fontWeight: 800,
                color: '#10b981'
              }}
              title={`Mã đối tác: ${user?.customerId || 'B2B'} (${user?.companyName || user?.fullName})`}
            >
              B2B
            </div>
          )}
        </div>

        {/* Sidebar Navigation Groups */}
        <div
          style={{
            flex: 1,
            overflowY: 'auto',
            padding: isSidebarCollapsed ? '12px 8px' : '14px 12px',
            display: 'flex',
            flexDirection: 'column',
            gap: 14
          }}
        >
          {SIDEBAR_SECTIONS.map((section) => (
            <div key={section.group}>
              {!isSidebarCollapsed && (
                <div
                  style={{
                    fontSize: '0.65rem',
                    fontWeight: 800,
                    letterSpacing: '0.08em',
                    textTransform: 'uppercase',
                    opacity: 0.55,
                    padding: '0 10px 6px'
                  }}
                >
                  {section.group}
                </div>
              )}
              <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                {section.items.map((item) => {
                  const Icon = item.icon;
                  const active = activeTab === item.id;
                  return (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => selectCustomerTab(item.id)}
                      title={isSidebarCollapsed ? item.label : undefined}
                      style={{
                        width: '100%',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: isSidebarCollapsed ? 'center' : 'space-between',
                        gap: 10,
                        padding: isSidebarCollapsed ? '11px 0' : '10px 12px',
                        borderRadius: 11,
                        border: active
                          ? '1px solid rgba(16, 185, 129, 0.45)'
                          : '1px solid transparent',
                        background: active
                          ? 'linear-gradient(135deg, rgba(16, 185, 129, 0.2), rgba(5, 150, 105, 0.1))'
                          : 'transparent',
                        color: active ? '#10b981' : 'inherit',
                        fontWeight: active ? 800 : 600,
                        fontSize: '0.84rem',
                        cursor: 'pointer',
                        textAlign: 'left',
                        transition: 'all 0.18s'
                      }}
                    >
                      <span
                        style={{
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 10,
                          minWidth: 0
                        }}
                      >
                        <Icon size={18} style={{ flexShrink: 0 }} />
                        {!isSidebarCollapsed && (
                          <span
                            style={{
                              whiteSpace: 'nowrap',
                              overflow: 'hidden',
                              textOverflow: 'ellipsis'
                            }}
                          >
                            {item.label}
                          </span>
                        )}
                      </span>

                      {!isSidebarCollapsed && (
                        <>
                          {item.id === 'orders' && (
                            <span
                              style={{
                                fontSize: '0.7rem',
                                fontWeight: 800,
                                padding: '1px 7px',
                                borderRadius: 999,
                                background: 'rgba(16, 185, 129, 0.18)',
                                color: '#10b981'
                              }}
                            >
                              {kpiStats.totalOrders}
                            </span>
                          )}
                          {item.id === 'payments' && (
                            <span
                              style={{
                                fontSize: '0.68rem',
                                fontWeight: 800,
                                padding: '1px 7px',
                                borderRadius: 999,
                                background:
                                  paymentSummary.pendingCount > 0
                                    ? 'rgba(245, 158, 11, 0.2)'
                                    : 'rgba(16, 185, 129, 0.18)',
                                color: paymentSummary.pendingCount > 0 ? '#f59e0b' : '#10b981'
                              }}
                            >
                              {paymentSummary.pendingCount > 0
                                ? `${paymentSummary.pendingCount} Chờ`
                                : paymentSummary.totalCount}
                            </span>
                          )}
                          {item.id === 'contracts' && (
                            <span
                              style={{
                                fontSize: '0.68rem',
                                fontWeight: 800,
                                padding: '1px 7px',
                                borderRadius: 999,
                                background: 'rgba(56, 189, 248, 0.18)',
                                color: '#38bdf8'
                              }}
                            >
                              {customerContracts.length}
                            </span>
                          )}
                          {item.id === 'containers' && (
                            <span
                              style={{
                                fontSize: '0.68rem',
                                fontWeight: 800,
                                padding: '1px 7px',
                                borderRadius: 999,
                                background: 'rgba(56, 189, 248, 0.2)',
                                color: '#38bdf8'
                              }}
                            >
                              {containerKpi.inTransit > 0
                                ? `${containerKpi.inTransit} Đi`
                                : containerKpi.total}
                            </span>
                          )}
                          {item.id === 'drivers' && (
                            <span
                              style={{
                                fontSize: '0.68rem',
                                fontWeight: 800,
                                padding: '1px 7px',
                                borderRadius: 999,
                                background: 'rgba(16, 185, 129, 0.18)',
                                color: '#10b981'
                              }}
                            >
                              {driverKpi.total}
                            </span>
                          )}
                          {item.id === 'tracking' && kpiStats.inTransitCount > 0 && (
                            <span
                              style={{
                                fontSize: '0.68rem',
                                fontWeight: 800,
                                padding: '1px 7px',
                                borderRadius: 999,
                                background: 'rgba(56, 189, 248, 0.2)',
                                color: '#38bdf8'
                              }}
                            >
                              {kpiStats.inTransitCount} LIVE
                            </span>
                          )}
                          {item.id === 'hubs' && (
                            <span
                              style={{
                                fontSize: '0.68rem',
                                fontWeight: 700,
                                opacity: 0.65
                              }}
                            >
                              7 HUB
                            </span>
                          )}
                        </>
                      )}
                    </button>
                  );
                })}
              </div>
            </div>
          ))}
        </div>

        {/* Sidebar Bottom Real-time Summary & Logout */}
        <div
          style={{
            padding: isSidebarCollapsed ? '12px 8px 16px' : '14px 14px 18px',
            borderTop: isDark
              ? '1px solid rgba(255,255,255,0.06)'
              : '1px solid rgba(15,23,42,0.06)',
            display: 'flex',
            flexDirection: 'column',
            gap: 10
          }}
        >
          {!isSidebarCollapsed ? (
            <div
              style={{
                padding: '10px 12px',
                borderRadius: 11,
                background: subtleBg,
                fontSize: '0.75rem'
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 4 }}>
                <span style={{ opacity: 0.75 }}>Trạng thái dữ liệu:</span>
                <strong style={{ color: '#10b981' }}>● Real-time</strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span style={{ opacity: 0.75 }}>Đơn đã thuê của bạn:</span>
                <strong>{kpiStats.totalOrders} đơn</strong>
              </div>
            </div>
          ) : (
            <div
              style={{ textAlign: 'center', fontSize: '0.7rem', color: '#10b981', fontWeight: 800 }}
              title="Dữ liệu kết nối trực tiếp Real-Time"
            >
              ● LIVE
            </div>
          )}

          <SidebarAccountCard collapsed={isSidebarCollapsed} onAfterLogout={handleSignOut} />
        </div>
      </aside>

      {!isSidebarCollapsed && (
        <button
          type="button"
          className="mobile-sidebar-backdrop"
          aria-label="Đóng menu"
          onClick={() => setIsSidebarCollapsed(true)}
        />
      )}

      {/* ══════════════════════════════════════════════════════════════════
          2. MAIN WORKSPACE (TOP NAVIGATION BAR + COMPONENT VIEWS)
      ══════════════════════════════════════════════════════════════════ */}
      <div
        className="main-content"
        style={{
          flex: 1,
          display: 'flex',
          flexDirection: 'column',
          minWidth: 0,
          position: 'relative'
        }}
      >
        <div className="ambient-gradient-mesh" />
        {/* ── Executive Enterprise Header Bar (2-Tier Command & Contextual Nav) ── */}
        <header
          style={{
            position: 'sticky',
            top: 0,
            zIndex: 30,
            background: isDark ? 'rgba(4, 15, 12, 0.92)' : 'rgba(255, 255, 255, 0.94)',
            backdropFilter: 'blur(20px)',
            WebkitBackdropFilter: 'blur(20px)',
            borderBottom: isDark
              ? '1px solid rgba(16, 185, 129, 0.16)'
              : '1px solid rgba(15, 23, 42, 0.08)',
            boxShadow: isDark
              ? '0 8px 24px rgba(0, 0, 0, 0.35)'
              : '0 2px 12px rgba(15, 23, 42, 0.04)'
          }}
        >
          {/* Tier 1: Primary Command Strip (Single non-wrapping row) */}
          <div
            className="topbar"
            style={{
              height: 62,
              minHeight: 62,
              position: 'static',
              background: 'transparent',
              backdropFilter: 'none',
              borderBottom: 'none'
            }}
          >
            {/* Left: Sidebar Toggle + Hairline + Breadcrumb & Page Title */}
            <div className="topbar-left">
              <button
                type="button"
                className="topbar-sidebar-btn"
                onClick={() => setIsSidebarCollapsed((v) => !v)}
                title={isSidebarCollapsed ? 'Mở rộng menu' : 'Thu gọn menu'}
                aria-label={isSidebarCollapsed ? 'Mở rộng menu' : 'Thu gọn menu'}
              >
                {isSidebarCollapsed ? <PanelLeftOpen size={16} /> : <PanelLeftClose size={16} />}
              </button>

              <div className="topbar-divider" aria-hidden="true" />

              <div className="topbar-title-group">
                <div className="topbar-eyebrow">
                  <span style={{ color: '#059669' }}>DOANH NGHIỆP B2B</span>
                  <span style={{ opacity: 0.45 }}>/</span>
                  <span style={{ color: isDark ? '#cbd5e1' : '#334155' }}>
                    {currentNavMeta.shortLabel}
                  </span>
                </div>
                <h1 className="topbar-title" title={currentNavMeta.label}>
                  {currentNavMeta.label}
                </h1>
              </div>
            </div>

            {/* Right: Telemetry Sync, CTA, Utility Icons, Hairline & User Account */}
            <div className="topbar-actions">
              {/* Subtle Enterprise DB Sync Chip */}
              <div
                className="topbar-status-pill"
                title="Trạng thái kết nối trực tuyến với hệ thống trung tâm"
                style={{
                  background: isDark ? 'rgba(15, 23, 42, 0.72)' : '#f8fafc',
                  border:
                    dbSyncState === 'LIVE_DB'
                      ? '1px solid rgba(16, 185, 129, 0.34)'
                      : '1px solid var(--border-color)',
                  color: 'var(--text-main)'
                }}
              >
                <span
                  className="radar-dot"
                  style={{
                    backgroundColor: dbSyncState === 'LIVE_DB' ? '#10b981' : '#0ea5e9'
                  }}
                />
                <Database size={12} color={dbSyncState === 'LIVE_DB' ? '#10b981' : '#0284c7'} />
                <span style={{ fontWeight: 700 }}>
                  {dbSyncState === 'LIVE_DB' ? 'Trực tuyến' : 'Đang kết nối'}
                </span>
                <span
                  className="topbar-status-sub"
                  style={{
                    color: isDark ? '#94a3b8' : '#64748b',
                    fontVariantNumeric: 'tabular-nums',
                    borderLeftColor: 'var(--border-color)'
                  }}
                >
                  {lastDbSync}
                </span>
                <button
                  type="button"
                  onClick={syncContainersFromDb}
                  title="Cập nhật dữ liệu vận đơn mới nhất"
                  style={{
                    background: 'transparent',
                    border: 'none',
                    color: isDark ? '#94a3b8' : '#64748b',
                    cursor: 'pointer',
                    display: 'inline-flex',
                    padding: 2,
                    borderRadius: 4
                  }}
                >
                  <RefreshCw size={12} />
                </button>
              </div>

              {/* Primary CTA + Grab Chat Trigger */}
              <button
                type="button"
                className="topbar-btn"
                onClick={() => openDriverChat(chatTargetDriverCode)}
                style={{
                  border: '1px solid rgba(16, 185, 129, 0.42)',
                  background: isDark ? 'rgba(16, 185, 129, 0.14)' : '#ecfdf5',
                  color: '#059669'
                }}
              >
                <MessageSquare size={14} />
                <span className="topbar-label">Chat Tài Xế</span>
                {unreadDriverChatCount > 0 && (
                  <span className="topbar-count-pill" style={{ background: '#00b14f' }}>
                    {unreadDriverChatCount}
                  </span>
                )}
              </button>

              <button
                type="button"
                className="topbar-btn"
                onClick={() => setActiveTab('booking')}
                style={{
                  border: '1px solid #059669',
                  background: 'linear-gradient(135deg, #10b981 0%, #059669 100%)',
                  color: '#ffffff',
                  boxShadow: '0 2px 10px rgba(5, 150, 105, 0.24)'
                }}
              >
                <PlusCircle size={14} />
                <span className="topbar-label">Đặt Xe Xanh</span>
              </button>

              <div className="topbar-divider" aria-hidden="true" />

              {/* Notification Bell + Theme + Settings Switchers */}
              <div style={{ display: 'flex', alignItems: 'center', gap: 6, flexShrink: 0 }}>
                <div style={{ position: 'relative' }}>
                  <button
                    type="button"
                    className="topbar-btn topbar-btn-icon"
                    onClick={() => setShowNotifPanel((v) => !v)}
                    aria-label="Thông báo vận đơn"
                    title="Thông báo vận đơn & điều phối"
                  >
                    <Bell size={15} />
                    {customerRoleNotifs.filter((n) => isNotificationUnreadForViewer(n, user))
                      .length +
                      userOwnShipments.length >
                      0 && (
                      <span
                        style={{
                          position: 'absolute',
                          top: -4,
                          right: -4,
                          minWidth: 16,
                          height: 16,
                          padding: '0 4px',
                          borderRadius: 999,
                          background: '#059669',
                          color: '#ffffff',
                          border: isDark ? '2px solid #040f0c' : '2px solid #ffffff',
                          fontSize: '0.62rem',
                          fontWeight: 800,
                          display: 'inline-flex',
                          alignItems: 'center',
                          justifyContent: 'center',
                          lineHeight: 1
                        }}
                      >
                        {customerRoleNotifs.filter((n) => isNotificationUnreadForViewer(n, user))
                          .length || userOwnShipments.length}
                      </span>
                    )}
                  </button>

                  {showNotifPanel && (
                    <div
                      style={{
                        position: 'absolute',
                        right: 0,
                        top: 42,
                        width: 350,
                        padding: 14,
                        borderRadius: 14,
                        background: isDark ? '#071a14' : '#ffffff',
                        border: '1px solid rgba(16, 185, 129, 0.3)',
                        boxShadow: '0 16px 36px rgba(0, 0, 0, 0.22)',
                        zIndex: 50
                      }}
                    >
                      <div
                        style={{
                          fontSize: '0.78rem',
                          fontWeight: 800,
                          marginBottom: 8,
                          display: 'flex',
                          justifyContent: 'space-between'
                        }}
                      >
                        <span>Thông báo Vận đơn &amp; Giao nhận</span>
                        <span style={{ color: '#10b981' }}>
                          {customerRoleNotifs.length + userOwnShipments.length} sự kiện
                        </span>
                      </div>
                      <div style={{ display: 'grid', gap: 8, maxHeight: 300, overflowY: 'auto' }}>
                        {customerRoleNotifs.slice(0, 6).map((n) => {
                          const unread = isNotificationUnreadForViewer(n, user);
                          return (
                            <div
                              key={n.id}
                              style={{
                                padding: '8px 10px',
                                borderRadius: 8,
                                background: unread ? 'rgba(16, 185, 129, 0.1)' : subtleBg,
                                border: unread
                                  ? '1px solid rgba(16, 185, 129, 0.35)'
                                  : '1px solid transparent',
                                fontSize: '0.74rem'
                              }}
                            >
                              <div style={{ fontWeight: 800, color: '#059669' }}>{n.title}</div>
                              <div style={{ opacity: 0.82, marginTop: 2, lineHeight: 1.35 }}>
                                {n.message}
                              </div>
                              {unread && (
                                <button
                                  type="button"
                                  onClick={() => markNotificationReadForViewer(n.id, user)}
                                  style={{
                                    marginTop: 5,
                                    border: 'none',
                                    background: 'rgba(16, 185, 129, 0.16)',
                                    color: '#059669',
                                    padding: '2px 7px',
                                    borderRadius: 5,
                                    fontSize: '0.68rem',
                                    fontWeight: 700,
                                    cursor: 'pointer'
                                  }}
                                >
                                  Đã xem
                                </button>
                              )}
                            </div>
                          );
                        })}
                        {userOwnShipments.length === 0 && customerRoleNotifs.length === 0 ? (
                          <div style={{ fontSize: '0.76rem', opacity: 0.72, padding: '8px 0' }}>
                            Tài khoản mới khởi tạo chưa có thông báo vận đơn nào.
                          </div>
                        ) : (
                          userOwnShipments.map((s) => (
                            <div
                              key={s.shipmentCode}
                              style={{
                                padding: 8,
                                borderRadius: 8,
                                background: subtleBg,
                                fontSize: '0.74rem'
                              }}
                            >
                              <strong style={{ color: '#10b981' }}>{s.shipmentCode}</strong> •{' '}
                              {s.statusLabel}
                              <div style={{ opacity: 0.7, marginTop: 2 }}>
                                {s.originName} → {s.destinationName}
                              </div>
                            </div>
                          ))
                        )}
                      </div>
                    </div>
                  )}
                </div>

                <button
                  type="button"
                  className="topbar-btn topbar-btn-icon"
                  onClick={toggleTheme}
                  aria-label="Đổi giao diện sáng/tối"
                  title={isDark ? 'Chuyển sang giao diện Sáng' : 'Chuyển sang giao diện Tối'}
                >
                  {isDark ? <Sun size={15} color="#f59e0b" /> : <Moon size={15} color="#6366f1" />}
                </button>

                <button
                  type="button"
                  data-testid="topbar-quick-settings"
                  className="topbar-btn topbar-btn-icon"
                  onClick={() => setOpenSettings(true)}
                  aria-label="Cài đặt tài khoản & nghiệp vụ"
                  title="Cài đặt tài khoản B2B, Hợp đồng PDF & Cold-Chain"
                >
                  <Settings size={15} />
                </button>
              </div>

              <div className="topbar-divider" aria-hidden="true" />

              {/* Enterprise Account Avatar Menu (compact since Sidebar has SidebarAccountCard) */}
              <UserAccountMenu variant="portal" compact />
            </div>
          </div>

          {/* Tier 2: Slim Contextual Navigation Strip */}
          <div
            className="portal-subnav customer-context-nav"
            style={{
              height: 41,
              borderTop: isDark
                ? '1px solid rgba(148, 163, 184, 0.1)'
                : '1px solid rgba(15, 23, 42, 0.06)'
            }}
          >
            <nav
              aria-label="Điều hướng nhanh hệ thống khách hàng"
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: 4,
                height: '100%',
                overflowX: 'auto',
                scrollbarWidth: 'none'
              }}
            >
              {[
                { id: 'overview', label: 'Tổng Quan', icon: LayoutDashboard },
                { id: 'orders', label: 'Vận Đơn', icon: Package, badge: userOwnShipments.length },
                {
                  id: 'contracts',
                  label: 'Hợp Đồng & SLA',
                  icon: FileSignature,
                  badge: customerContracts.length
                },
                {
                  id: 'payments',
                  label: 'Thanh Toán',
                  icon: CreditCard,
                  badge: paymentSummary.pendingCount > 0 ? paymentSummary.pendingCount : undefined
                },
                {
                  id: 'containers',
                  label: 'Danh Sách Container',
                  icon: Box,
                  badge: containerKpi.total
                },
                { id: 'drivers', label: 'Quản Lý Tài Xế', icon: Users, badge: driverKpi.total },
                { id: 'tracking', label: 'GPS 3D Live', icon: Navigation },
                { id: 'carbon', label: 'Chứng Chỉ Carbon', icon: Leaf }
              ].map((item) => {
                const Icon = item.icon;
                const active = activeTab === item.id;
                return (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => setActiveTab(item.id)}
                    style={{
                      position: 'relative',
                      height: '100%',
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 7,
                      padding: '0 12px',
                      border: 'none',
                      borderBottom: active ? '2px solid #10b981' : '2px solid transparent',
                      background: 'transparent',
                      color: active
                        ? isDark
                          ? '#34d399'
                          : '#059669'
                        : isDark
                          ? '#94a3b8'
                          : '#475569',
                      fontSize: '0.78rem',
                      fontWeight: active ? 700 : 600,
                      cursor: 'pointer',
                      whiteSpace: 'nowrap',
                      transition: 'color 0.15s, border-color 0.15s'
                    }}
                  >
                    <Icon size={14} />
                    <span>{item.label}</span>
                    {typeof item.badge === 'number' && (
                      <span
                        style={{
                          padding: '1px 6px',
                          borderRadius: 999,
                          fontSize: '0.65rem',
                          fontWeight: 700,
                          background: active
                            ? 'rgba(16, 185, 129, 0.15)'
                            : isDark
                              ? 'rgba(148, 163, 184, 0.14)'
                              : '#e2e8f0',
                          color: active ? (isDark ? '#34d399' : '#047857') : 'inherit'
                        }}
                      >
                        {item.badge}
                      </span>
                    )}
                  </button>
                );
              })}
            </nav>

            <div
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: 6,
                fontSize: '0.71rem',
                fontWeight: 600,
                color: isDark ? '#94a3b8' : '#64748b',
                whiteSpace: 'nowrap',
                flexShrink: 0
              }}
            >
              <span
                style={{
                  width: 6,
                  height: 6,
                  borderRadius: '50%',
                  background: '#10b981'
                }}
              />
              <span>
                Đang giám sát{' '}
                <strong style={{ color: isDark ? '#e2e8f0' : '#0f172a' }}>
                  {userOwnShipments.length}
                </strong>{' '}
                vận đơn đang lưu trên máy chủ
              </span>
            </div>
          </div>
        </header>

        {/* ── Main Content Body ── */}
        <main className="page-body" style={{ flex: 1, position: 'relative' }}>
          {import.meta.env.VITE_DEMO_MODE !== 'true' && activeTab === 'profile' && (
            <CompanyRegistrationPanel />
          )}
          {bookingError && <p role="alert">{bookingError}</p>}
          {bookingSuccess && (
            <div
              style={{
                padding: '13px 18px',
                borderRadius: 14,
                background: 'rgba(16, 185, 129, 0.16)',
                border: '1px solid #10b981',
                color: isDark ? '#a7f3d0' : '#065f46',
                fontSize: '0.86rem',
                fontWeight: 700,
                marginBottom: 20,
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center'
              }}
            >
              <span>✓ {bookingSuccess}</span>
              <button
                type="button"
                onClick={() => setBookingSuccess(null)}
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: 'inherit',
                  cursor: 'pointer',
                  fontWeight: 800
                }}
              >
                ✕
              </button>
            </div>
          )}

          {/* ── 4 REAL-TIME KPI CARDS (100% TỪ VẬN ĐƠN THỰC CỦA TÀI KHOẢN) ── */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
              gap: 16,
              marginBottom: 24
            }}
          >
            {[
              {
                label: 'Tổng Vận Đơn Đã Đặt Thuê',
                value: kpiStats.totalOrders,
                decimals: 0,
                unit: 'đơn hàng',
                sub:
                  kpiStats.totalOrders === 0
                    ? 'Tài khoản mới • Chưa phát sinh đơn'
                    : `Tài khoản @${user?.username} khởi tạo`,
                icon: Package,
                color: '#10b981'
              },
              {
                label: 'Đang Lưu Thông Trên Tuyến',
                value: kpiStats.inTransitCount,
                decimals: 0,
                unit: 'chuyến',
                sub:
                  kpiStats.inTransitCount === 0
                    ? 'Hiện có 0 xe đang chạy'
                    : 'Đang phát tọa độ GPS 3D trực tuyến',
                icon: Truck,
                color: '#38bdf8'
              },
              {
                label: serverLists ? 'CO₂ từ nhiên liệu khai báo' : 'CO₂ minh họa',
                value: kpiStats.totalSavedCo2,
                text: serverLists ? 'Xem báo cáo CO₂' : null,
                decimals: 1,
                unit: serverLists ? '' : 'kg CO₂ minh họa',
                sub: serverLists
                  ? 'Chưa công bố mức giảm hoặc CO₂e WTW'
                  : kpiStats.totalSavedCo2 === 0
                    ? 'Sẽ cộng dồn ngay khi đặt chuyến'
                    : 'Hạch toán theo chuẩn GLEC v3 WTW',
                icon: Leaf,
                color: '#34d399'
              },
              {
                label: 'Vận đơn đã giao',
                value: kpiStats.completedCount,
                decimals: 0,
                unit: 'đơn',
                sub:
                  kpiStats.completedCount > 0
                    ? `${kpiStats.completedCount} đơn đã ký ePOD hoàn tất`
                    : 'ePOD không phải chứng nhận ISO',
                icon: FileCheck2,
                color: '#f59e0b'
              }
            ].map((kpi) => {
              const Icon = kpi.icon;
              return (
                <div
                  key={kpi.label}
                  style={{
                    padding: '18px 20px',
                    borderRadius: 16,
                    background: cardBg,
                    border: cardBorder,
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'flex-start',
                    boxShadow: isDark ? 'none' : '0 8px 24px rgba(15, 23, 42, 0.04)'
                  }}
                >
                  <div>
                    <div style={{ fontSize: '0.76rem', opacity: 0.78, fontWeight: 700 }}>
                      {kpi.label}
                    </div>
                    <div
                      style={{
                        fontSize: '1.65rem',
                        fontWeight: 800,
                        color: kpi.color,
                        margin: '4px 0'
                      }}
                    >
                      {kpi.text || (
                        <CountingNumber
                          value={kpi.value}
                          decimals={kpi.decimals}
                          startOnView={false}
                        />
                      )}{' '}
                      <span style={{ fontSize: '0.86rem', fontWeight: 600 }}>{kpi.unit}</span>
                    </div>
                    <div style={{ fontSize: '0.74rem', opacity: 0.72 }}>{kpi.sub}</div>
                  </div>
                  <div
                    style={{
                      width: 40,
                      height: 40,
                      borderRadius: 12,
                      background: 'rgba(16, 185, 129, 0.12)',
                      color: kpi.color,
                      display: 'inline-flex',
                      alignItems: 'center',
                      justifyContent: 'center'
                    }}
                  >
                    <Icon size={20} />
                  </div>
                </div>
              );
            })}
          </div>

          {/* ══════════════════════════════════════════════════════════════════
              TAB 1: OVERVIEW & REAL-TIME ANALYTICS CHARTS
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'overview' && (
            <CustomerPortalOverviewPanel
              isDark={isDark}
              user={user}
              kpiStats={kpiStats}
              setActiveTab={setActiveTab}
              containerKpi={containerKpi}
              cardBg={cardBg}
              cardBorder={cardBorder}
              userOwnShipments={userOwnShipments}
              subtleBg={subtleBg}
              activeShipment={activeShipment}
              trackingVehiclePosition={trackingVehiclePosition}
              trackingWaypoints={trackingWaypoints}
              trackingOriginLabel={trackingOriginLabel}
              trackingDestLabel={trackingDestLabel}
              trackingSource={trackingSource}
              trackingSpeedKmh={trackingSpeedKmh}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB 2: 3D REAL-TIME GOOGLE MAP TRACKING (USER-DECIDED ROUTE OR ORDERS)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'tracking' && (
            <CustomerPortalTrackingPanel
              cardBg={cardBg}
              userOwnShipments={userOwnShipments}
              subtleBg={subtleBg}
              setTrackingSource={setTrackingSource}
              trackingSource={trackingSource}
              liveOriginId={liveOriginId}
              handleSelectRoute={handleSelectRoute}
              liveDestId={liveDestId}
              isDark={isDark}
              handleSwapRoute={handleSwapRoute}
              handleBookCurrentRoute={handleBookCurrentRoute}
              cardBorder={cardBorder}
              activeShipment={activeShipment}
              setSelectedCode={setSelectedCode}
              setLiveOriginId={setLiveOriginId}
              setLiveDestId={setLiveDestId}
              trackingOriginLabel={trackingOriginLabel}
              trackingDestLabel={trackingDestLabel}
              trackingVehiclePosition={trackingVehiclePosition}
              trackingTraveledKm={trackingTraveledKm}
              trackingDistanceKm={trackingDistanceKm}
              trackingProgress={trackingProgress}
              dbSyncState={dbSyncState}
              setFollowVehicle={setFollowVehicle}
              followVehicle={followVehicle}
              syncContainersFromDb={syncContainersFromDb}
              handleResetCurrentProgress={handleResetCurrentProgress}
              handleCompleteOrderEpod={handleCompleteOrderEpod}
              trackingOriginNode={trackingOriginNode}
              trackingDestNode={trackingDestNode}
              mapInstanceRef={mapInstanceRef}
              trackingWaypoints={trackingWaypoints}
              trackingSpeedKmh={trackingSpeedKmh}
              trackingEtaMinutes={trackingEtaMinutes}
              setSelectedESealModal={setSelectedESealModal}
              currentESealNumber={currentESealNumber}
              currentContainerCode={currentContainerCode}
              setSelectedIoTModal={setSelectedIoTModal}
              currentSupplyAirTempC={currentSupplyAirTempC}
              currentReturnAirTempC={currentReturnAirTempC}
              currentHumidityPct={currentHumidityPct}
              currentShockG={currentShockG}
              trackingCheckpoints={trackingCheckpoints}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB: QUẢN LÝ DANH SÁCH CONTAINER (SMART IOT & HỒ SƠ TÀI XẾ LIÊN KẾT)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'containers' && (
            <CustomerPortalContainersPanel
              cardBg={cardBg}
              cardBorder={cardBorder}
              setActiveTab={setActiveTab}
              driverKpi={driverKpi}
              containerKpi={containerKpi}
              containerStatusFilter={containerStatusFilter}
              setContainerStatusFilter={setContainerStatusFilter}
              containerTypeFilter={containerTypeFilter}
              setContainerTypeFilter={setContainerTypeFilter}
              isDark={isDark}
              containerSearch={containerSearch}
              setContainerSearch={setContainerSearch}
              containerScopedList={containerScopedList}
              filteredContainers={filteredContainers}
              containerPage={containerPage}
              subtleBg={subtleBg}
              setSelectedESealModal={setSelectedESealModal}
              openDriverProfileFromContainer={openDriverProfileFromContainer}
              openChatFromContainer={openChatFromContainer}
              setSelectedCode={setSelectedCode}
              setSelectedIoTModal={setSelectedIoTModal}
              handleOpenContractForItem={handleOpenContractForItem}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB: QUẢN LÝ ĐỘI NGŨ NGƯỜI LÁI XE (GRAB DRIVER PROFILE & HOS)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'drivers' && (serverLists ? <LiveCustomerDrivers list={driverRemote} search={driverSearch} setSearch={setDriverSearch} status={driverStatusFilter} setStatus={setDriverStatusFilter} onSelect={setSelectedDriverModal} /> : (
            <CustomerPortalDriversPanel
              cardBg={cardBg}
              cardBorder={cardBorder}
              setActiveTab={setActiveTab}
              containerKpi={containerKpi}
              setShowAddDriverModal={setShowAddDriverModal}
              driverActionNotice={driverActionNotice}
              isDark={isDark}
              setDriverActionNotice={setDriverActionNotice}
              driverKpi={driverKpi}
              driverStatusFilter={driverStatusFilter}
              setDriverStatusFilter={setDriverStatusFilter}
              driverLicenseFilter={driverLicenseFilter}
              setDriverLicenseFilter={setDriverLicenseFilter}
              driverSearch={driverSearch}
              setDriverSearch={setDriverSearch}
              driverScopedList={driverScopedList}
              filteredDrivers={filteredDrivers}
              driverPage={driverPage}
              subtleBg={subtleBg}
              handleCopyPhone={handleCopyPhone}
              copiedPhone={copiedPhone}
              setSelectedCode={setSelectedCode}
              setShowFullCccd={setShowFullCccd}
              setSelectedDriverModal={setSelectedDriverModal}
              openDriverChat={openDriverChat}
              setAssignModalDriver={setAssignModalDriver}
              handleToggleDriverStatus={handleToggleDriverStatus}
            />
          ))}

          {/* ══════════════════════════════════════════════════════════════════
              TAB 3: BOOK GREEN SHIPMENT (TẠO VẬN ĐƠN & TỐI ƯU TUYẾN UC05)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'booking' && (
            <CustomerPortalBookingPanel
              cardBg={cardBg}
              cardBorder={cardBorder}
              handleCreateShipment={handleCreateShipment}
              bookingForm={bookingForm}
              setBookingForm={setBookingForm}
              isDark={isDark}
              subtleBg={subtleBg}
              serverLists={serverLists}
              bookingBusy={bookingBusy}
              bookingQuote={bookingQuote}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB 4: ORDER MANAGEMENT & CONTRACTS (USER'S OWN ORDERS)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'orders' && (
            <CustomerPortalOrdersPanel
              cardBg={cardBg}
              cardBorder={cardBorder}
              user={user}
              searchQuery={searchQuery}
              setSearchQuery={setSearchQuery}
              orderStatusScopedShipments={orderStatusScopedShipments}
              filteredShipments={filteredShipments}
              showDeletedOrders={showDeletedOrders}
              setShowDeletedOrders={setShowDeletedOrders}
              deletedUserShipments={deletedUserShipments}
              setStatusFilter={setStatusFilter}
              statusFilter={statusFilter}
              subtleBg={subtleBg}
              setActiveTab={setActiveTab}
              setSelectedIoTModal={setSelectedIoTModal}
              setSelectedESealModal={setSelectedESealModal}
              paymentByShipmentMap={paymentByShipmentMap}
              openPaymentForOrder={openPaymentForOrder}
              setSelectedCode={setSelectedCode}
              handleOpenContractForItem={handleOpenContractForItem}
              handleCompleteOrderEpod={handleCompleteOrderEpod}
              handleRestoreOrder={handleRestoreOrder}
              handleDeleteOrder={handleDeleteOrder}
              orderPage={orderPage}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB 5: HUBS & ECO-INFRASTRUCTURE DIRECTORY (MỚI)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'hubs' && (
            <CustomerPortalHubsPanel
              cardBg={cardBg}
              cardBorder={cardBorder}
              subtleBg={subtleBg}
              setBookingForm={setBookingForm}
              setActiveTab={setActiveTab}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB 6: FLEET CATALOG & GLEC STANDARDS (MỚI)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'fleet' && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
              <div
                style={{
                  padding: 24,
                  borderRadius: 20,
                  background: cardBg,
                  border: cardBorder
                }}
              >
                <div style={{ marginBottom: 16 }}>
                  <div
                    style={{
                      fontSize: '0.72rem',
                      fontWeight: 800,
                      color: '#10b981',
                      textTransform: 'uppercase'
                    }}
                  >
                    CẤU HÌNH ĐỘI XE &amp; ĐỊNH MỨC PHÁT THẢI TOÀN VÒNG ĐỜI
                  </div>
                  <h2 style={{ fontSize: '1.22rem', fontWeight: 800, margin: '2px 0 4px' }}>
                    Danh Mục Đội Xe Xanh Theo Chuẩn GLEC Framework v3.0 &amp; ISO 14083
                  </h2>
                  <p style={{ fontSize: '0.82rem', opacity: 0.78, margin: 0 }}>
                    Thông số kỹ thuật pin, mức tiêu hao nhiên liệu, suất phát thải WTW và tài xế
                    chuyên nghiệp phụ trách điều vận.
                  </p>
                </div>

                <div className="table-wrapper">
                  <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.82rem' }}>
                    <thead>
                      <tr style={{ borderBottom: '1px solid rgba(148,163,184,0.24)' }}>
                        <th style={{ padding: '12px 10px' }}>Mã &amp; Mẫu Phương Tiện</th>
                        <th style={{ padding: '12px 10px' }}>Phân Loại</th>
                        <th style={{ padding: '12px 10px' }}>Tải Trọng</th>
                        <th style={{ padding: '12px 10px' }}>Hạ Tầng Năng Lượng</th>
                        <th style={{ padding: '12px 10px' }}>Suất WTW (g/tkm)</th>
                        <th style={{ padding: '12px 10px' }}>Cắt Giảm CO2e</th>
                        <th style={{ padding: '12px 10px' }}>Tài Xế Phụ Trách</th>
                      </tr>
                    </thead>
                    <tbody>
                      {STANDARD_FLEET_CATALOG.map((f) => (
                        <tr
                          key={f.modelCode}
                          style={{ borderBottom: '1px solid rgba(148,163,184,0.12)' }}
                        >
                          <td style={{ padding: '12px 10px' }}>
                            <strong style={{ color: '#10b981' }}>{f.modelCode}</strong>
                            <div style={{ fontSize: '0.78rem', marginTop: 2 }}>{f.modelName}</div>
                          </td>
                          <td style={{ padding: '12px 10px' }}>
                            <span
                              style={{
                                fontSize: '0.7rem',
                                fontWeight: 700,
                                padding: '2px 8px',
                                borderRadius: 999,
                                background:
                                  f.powertrainId === 'ev'
                                    ? 'rgba(16, 185, 129, 0.18)'
                                    : 'rgba(56, 189, 248, 0.18)',
                                color: f.powertrainId === 'ev' ? '#10b981' : '#38bdf8'
                              }}
                            >
                              {f.vehicleTypeLabel}
                            </span>
                          </td>
                          <td style={{ padding: '12px 10px' }}>{f.maxPayloadTons} tấn</td>
                          <td style={{ padding: '12px 10px' }}>
                            <div>{f.batteryOrTank}</div>
                            <div style={{ fontSize: '0.7rem', opacity: 0.72 }}>
                              Định mức: {f.consumptionSpec}
                            </div>
                          </td>
                          <td style={{ padding: '12px 10px', fontWeight: 700 }}>
                            {f.wtwIntensityG} gCO2e
                          </td>
                          <td style={{ padding: '12px 10px', color: '#10b981', fontWeight: 800 }}>
                            -{f.reductionPct}%
                          </td>
                          <td style={{ padding: '12px 10px' }}>
                            <strong>{f.driverName}</strong> ({f.samplePlate})
                            <div style={{ fontSize: '0.7rem', opacity: 0.7 }}>
                              {f.driverLicense}
                            </div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </div>
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB 7: CARBON LEDGER & ISO 14083 CERTIFICATES
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'carbon' && serverLists && <MonthlyCarbonReport own />}
          {activeTab === 'carbon' && !serverLists && (
            <CustomerPortalCarbonPanel
              cardBg={cardBg}
              cardBorder={cardBorder}
              userOwnShipments={userOwnShipments}
              subtleBg={subtleBg}
              setActiveTab={setActiveTab}
              setSelectedCertificate={setSelectedCertificate}
              handleDownloadCertificate={handleDownloadCertificate}
              selectedCertificate={selectedCertificate}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB: B2B E-CONTRACTS & SLA SETTLEMENT (NET-30 CREDIT + EPOD)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'contracts' && (
            <CustomerPortalContractsPanel
              contractNotice={contractNotice}
              contractSummary={contractSummary}
              masterMsaContract={masterMsaContract}
              cardBg={cardBg}
              cardBorder={cardBorder}
              isDark={isDark}
              handleOpenContractForItem={handleOpenContractForItem}
              handleCreateMsaContract={handleCreateMsaContract}
              subtleBg={subtleBg}
              customerContracts={customerContracts}
              setContractFilter={setContractFilter}
              contractFilter={contractFilter}
              contractSearch={contractSearch}
              setContractSearch={setContractSearch}
              contractTypeFiltered={contractTypeFiltered}
              filteredContracts={filteredContracts}
              showDeletedContracts={showDeletedContracts}
              setShowDeletedContracts={setShowDeletedContracts}
              deletedContractsCount={deletedContractsCount}
              syncContractsFromDb={syncContractsFromDb}
              allShipments={allShipments}
              handleSignContract={handleSignContract}
              user={user}
              isContractSoftDeleted={isContractSoftDeleted}
              openPaymentForOrder={openPaymentForOrder}
              handleRestoreContract={handleRestoreContract}
              handleSoftDeleteContract={handleSoftDeleteContract}
              contractPage={contractPage}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB: PAYMENT & GREEN BILLING LEDGER (PAYMENT SERVICE PORT 8088)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'payments' && (
            <CustomerPortalPaymentsPanel
              paymentNotice={paymentNotice}
              paymentSummary={paymentSummary}
              cardBg={cardBg}
              cardBorder={cardBorder}
              paymentSearch={paymentSearch}
              setPaymentSearch={setPaymentSearch}
              paymentStatusFiltered={paymentStatusFiltered}
              filteredPayments={filteredPayments}
              showDeletedPayments={showDeletedPayments}
              setShowDeletedPayments={setShowDeletedPayments}
              deletedPaymentsCount={deletedPaymentsCount}
              setPaymentStatusFilter={setPaymentStatusFilter}
              paymentStatusFilter={paymentStatusFilter}
              subtleBg={subtleBg}
              setPaymentModalState={setPaymentModalState}
              userOwnShipments={userOwnShipments}
              isPaymentSoftDeleted={isPaymentSoftDeleted}
              handleRestorePayment={handleRestorePayment}
              handleSoftDeletePayment={handleSoftDeletePayment}
              paymentPage={paymentPage}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB 8: COMPANY PROFILE & NOTIFICATION SETTINGS
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'profile' && (
            <CustomerPortalProfilePanel
              cardBg={cardBg}
              cardBorder={cardBorder}
              user={user}
              kpiStats={kpiStats}
              subtleBg={subtleBg}
              notifPrefs={notifPrefs}
              setNotifPrefs={setNotifPrefs}
            />
          )}
        </main>
      </div>

      {/* ── MODAL: CHỨNG THƯ GIÁM SÁT KHÓA SEAL ĐIỆN TỬ HẢI QUAN (E-SEAL ISO 17712) ── */}
      {selectedESealModal && (
        <div
          style={{
            position: 'fixed',
            inset: 0,
            zIndex: 110,
            background: 'rgba(0,0,0,0.7)',
            backdropFilter: 'blur(6px)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: 20
          }}
        >
          <div
            style={{
              width: '100%',
              maxWidth: 620,
              maxHeight: '90vh',
              overflowY: 'auto',
              borderRadius: 20,
              background: isDark ? '#061611' : '#ffffff',
              border: '1.5px solid rgba(16, 185, 129, 0.45)',
              boxShadow: '0 25px 60px rgba(0,0,0,0.5)',
              padding: 24,
              color: isDark ? '#f8fafc' : '#0f172a'
            }}
          >
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'flex-start',
                borderBottom: '1px solid rgba(148, 163, 184, 0.2)',
                paddingBottom: 12,
                marginBottom: 16
              }}
            >
              <div>
                <span
                  style={{
                    fontSize: '0.7rem',
                    fontWeight: 800,
                    color: '#10b981',
                    textTransform: 'uppercase'
                  }}
                >
                  TỔNG CỤC HẢI QUAN VIỆT NAM • GIÁM SÁT NIÊM PHONG ĐIỆN TỬ
                </span>
                <h3 style={{ fontSize: '1.18rem', fontWeight: 800, margin: '3px 0 0' }}>
                  Chứng Thư Khóa Seal GPS: {selectedESealModal.eSealNumber}
                </h3>
              </div>
              <button
                type="button"
                onClick={() => setSelectedESealModal(null)}
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: 'inherit',
                  cursor: 'pointer',
                  fontSize: '1.1rem',
                  fontWeight: 800
                }}
              >
                ✕
              </button>
            </div>

            <div style={{ display: 'grid', gap: 12, fontSize: '0.82rem' }}>
              <div
                style={{
                  padding: 12,
                  borderRadius: 12,
                  background: 'rgba(16, 185, 129, 0.12)',
                  border: '1px solid rgba(16, 185, 129, 0.3)',
                  display: 'flex',
                  alignItems: 'center',
                  gap: 12
                }}
              >
                <ShieldCheck size={28} color="#10b981" />
                <div>
                  <div style={{ fontWeight: 800, color: '#10b981', fontSize: '0.88rem' }}>
                    TRẠNG THÁI: KHÓA AN TOÀN TUYỆT ĐỐI (TAMPER-FREE)
                  </div>
                  <div style={{ fontSize: '0.74rem', opacity: 0.85, marginTop: 2 }}>
                    Cáp chốt cơ học và mạch quang học nguyên vẹn 100%. Chưa phát hiện dấu hiệu can
                    thiệp vật lý hoặc cắt seal.
                  </div>
                </div>
              </div>

              <div
                style={{
                  display: 'grid',
                  gridTemplateColumns: '1fr 1fr',
                  gap: 10,
                  padding: 12,
                  borderRadius: 12,
                  background: subtleBg
                }}
              >
                <div>
                  <span style={{ opacity: 0.72 }}>Mã Container niêm phong:</span>
                  <div
                    style={{ fontWeight: 800, color: '#38bdf8', fontSize: '0.9rem', marginTop: 2 }}
                  >
                    {selectedESealModal.containerCode}
                  </div>
                </div>
                <div>
                  <span style={{ opacity: 0.72 }}>Tiêu chuẩn an ninh quốc tế:</span>
                  <div style={{ fontWeight: 800, marginTop: 2 }}>
                    {selectedESealModal.isoStandard || 'ISO 17712 High Security Seal'}
                  </div>
                </div>
                <div>
                  <span style={{ opacity: 0.72 }}>Dung lượng pin chốt seal:</span>
                  <div style={{ fontWeight: 800, color: '#10b981', marginTop: 2 }}>
                    {selectedESealModal.batteryPct || 98}% ({selectedESealModal.voltageV || 3.62}V
                    Li-SOCl2)
                  </div>
                </div>
                <div>
                  <span style={{ opacity: 0.72 }}>Hành lang Geofencing:</span>
                  <div style={{ fontWeight: 800, marginTop: 2 }}>
                    {selectedESealModal.geofenceCorridor || 'Cát Lái ↔ VSIP 1'}
                  </div>
                </div>
              </div>

              <div>
                <strong>Cơ chế bảo mật &amp; Quy định Hải quan:</strong>
                <ul style={{ paddingLeft: 18, marginTop: 6, lineHeight: 1.6 }}>
                  <li>
                    <strong>Mạch cảm biến sợi quang lõi cáp (Optical Fiber):</strong> Tự động kích
                    hoạt còi báo động và truyền gói tin cảnh báo khẩn SOS qua mạng 4G LTE-M / NB-IoT
                    nếu chốt cáp bị cắt đứt.
                  </li>
                  <li>
                    <strong>Định vị kép GNSS &amp; RFID UHF EPC Gen 2:</strong> Cổng hải quan cảng
                    biển tự động quét nhận diện container trong 0.2 giây khi xe qua barie.
                  </li>
                  <li>
                    <strong>Quy định pháp lý:</strong> Tuân thủ Quyết định của Tổng cục Hải quan về
                    giám sát hàng hóa vận chuyển chịu sự giám sát hải quan bằng Seal định vị điện
                    tử.
                  </li>
                </ul>
              </div>
            </div>

            <div style={{ marginTop: 18, display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
              <button
                type="button"
                onClick={() => setSelectedESealModal(null)}
                className="lp-btn lp-btn--ghost lp-btn--sm"
              >
                Đóng
              </button>
              <button
                type="button"
                onClick={() => {
                  const payload = {
                    documentType: 'CUSTOMS_ESEAL_CERTIFICATE',
                    eSealNumber: selectedESealModal.eSealNumber,
                    containerCode: selectedESealModal.containerCode,
                    integrityPct: selectedESealModal.eSealIntegrityPct ?? 100,
                    sealStatus: selectedESealModal.eSealStatus || 'LOCKED_SECURE',
                    issuedAt: new Date().toISOString()
                  };
                  const blob = new Blob([JSON.stringify(payload, null, 2)], {
                    type: 'application/json'
                  });
                  const url = URL.createObjectURL(blob);
                  const a = document.createElement('a');
                  a.href = url;
                  a.download = `bien-ban-niem-phong-${selectedESealModal.eSealNumber}.json`;
                  a.click();
                  URL.revokeObjectURL(url);
                  setBookingSuccess(
                    `Đã tải về Chứng thư Giám sát Niêm phong Hải quan điện tử cho Seal ${selectedESealModal.eSealNumber}.`
                  );
                }}
                className="lp-btn lp-btn--primary lp-btn--sm"
              >
                <Download size={14} /> Tải Biên Bản Niêm Phong
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ── MODAL: THÔNG SỐ HỘP ĐEN IOT CONTAINER ĐỘC LẬP ── */}
      {selectedIoTModal && (
        <div
          style={{
            position: 'fixed',
            inset: 0,
            zIndex: 110,
            background: 'rgba(0,0,0,0.7)',
            backdropFilter: 'blur(6px)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: 20
          }}
        >
          <div
            style={{
              width: '100%',
              maxWidth: 660,
              maxHeight: '90vh',
              overflowY: 'auto',
              borderRadius: 20,
              background: isDark ? '#061611' : '#ffffff',
              border: '1.5px solid rgba(56, 189, 248, 0.45)',
              boxShadow: '0 25px 60px rgba(0,0,0,0.5)',
              padding: 24,
              color: isDark ? '#f8fafc' : '#0f172a'
            }}
          >
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'flex-start',
                borderBottom: '1px solid rgba(148, 163, 184, 0.2)',
                paddingBottom: 12,
                marginBottom: 16
              }}
            >
              <div>
                <span
                  style={{
                    fontSize: '0.7rem',
                    fontWeight: 800,
                    color: '#38bdf8',
                    textTransform: 'uppercase'
                  }}
                >
                  HỆ THỐNG GIÁM SÁT VIỄN THÔNG VỎ CONTAINER (SMART CONTAINER TELEMATICS)
                </span>
                <h3 style={{ fontSize: '1.18rem', fontWeight: 800, margin: '3px 0 0' }}>
                  Hộp Đen IoT: {selectedIoTModal.containerCode}
                </h3>
              </div>
              <button
                type="button"
                onClick={() => setSelectedIoTModal(null)}
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: 'inherit',
                  cursor: 'pointer',
                  fontSize: '1.1rem',
                  fontWeight: 800
                }}
              >
                ✕
              </button>
            </div>

            <div style={{ display: 'grid', gap: 12, fontSize: '0.82rem' }}>
              <div
                style={{
                  display: 'grid',
                  gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
                  gap: 10,
                  padding: 12,
                  borderRadius: 12,
                  background: subtleBg
                }}
              >
                <div>
                  <span style={{ opacity: 0.72 }}>Model Hộp Đen:</span>
                  <div style={{ fontWeight: 800, color: '#38bdf8', marginTop: 2 }}>
                    {selectedIoTModal.hardwareModel}
                  </div>
                </div>
                <div>
                  <span style={{ opacity: 0.72 }}>Nguồn năng lượng:</span>
                  <div style={{ fontWeight: 800, color: '#10b981', marginTop: 2 }}>
                    Solar Harvester {selectedIoTModal.solarPowerWatts || 42}W +{' '}
                    {selectedIoTModal.batteryLife}
                  </div>
                </div>
                <div>
                  <span style={{ opacity: 0.72 }}>Kênh truyền thông:</span>
                  <div style={{ fontWeight: 800, marginTop: 2 }}>
                    {selectedIoTModal.connectivity}
                  </div>
                </div>
                <div>
                  <span style={{ opacity: 0.72 }}>Khóa Seal điện tử kèm theo:</span>
                  <div style={{ fontWeight: 800, color: '#10b981', marginTop: 2 }}>
                    {selectedIoTModal.eSealNumber}
                  </div>
                </div>
              </div>

              <div>
                <strong>Mạng cảm biến không dây nội bộ (BLE Wireless Mesh):</strong>
                <div
                  style={{
                    display: 'grid',
                    gridTemplateColumns: 'repeat(auto-fit, minmax(130px, 1fr))',
                    gap: 10,
                    marginTop: 8
                  }}
                >
                  <div
                    style={{
                      padding: 10,
                      borderRadius: 10,
                      background: 'rgba(56, 189, 248, 0.1)',
                      border: '1px solid rgba(56, 189, 248, 0.25)'
                    }}
                  >
                    <div style={{ fontSize: '0.7rem', opacity: 0.75 }}>Nhiệt độ gió cấp</div>
                    <strong style={{ fontSize: '1.05rem', color: '#38bdf8' }}>
                      {selectedIoTModal.supplyAirTemp}°C
                    </strong>
                  </div>
                  <div
                    style={{
                      padding: 10,
                      borderRadius: 10,
                      background: 'rgba(56, 189, 248, 0.1)',
                      border: '1px solid rgba(56, 189, 248, 0.25)'
                    }}
                  >
                    <div style={{ fontSize: '0.7rem', opacity: 0.75 }}>Nhiệt độ gió hồi</div>
                    <strong style={{ fontSize: '1.05rem', color: '#38bdf8' }}>
                      {selectedIoTModal.returnAirTemp}°C
                    </strong>
                  </div>
                  <div
                    style={{
                      padding: 10,
                      borderRadius: 10,
                      background: 'rgba(16, 185, 129, 0.1)',
                      border: '1px solid rgba(16, 185, 129, 0.25)'
                    }}
                  >
                    <div style={{ fontSize: '0.7rem', opacity: 0.75 }}>Độ ẩm khoang (%RH)</div>
                    <strong style={{ fontSize: '1.05rem', color: '#10b981' }}>
                      {selectedIoTModal.humidity}%
                    </strong>
                  </div>
                  <div
                    style={{
                      padding: 10,
                      borderRadius: 10,
                      background: 'rgba(245, 158, 11, 0.1)',
                      border: '1px solid rgba(245, 158, 11, 0.25)'
                    }}
                  >
                    <div style={{ fontSize: '0.7rem', opacity: 0.75 }}>Gia tốc chấn động</div>
                    <strong style={{ fontSize: '1.05rem', color: '#f59e0b' }}>
                      {selectedIoTModal.shockG} G
                    </strong>
                  </div>
                </div>
              </div>

              <div>
                <strong>Lợi ích vượt trội so với định vị xe đầu kéo (OBD-II):</strong>
                <ul style={{ paddingLeft: 18, marginTop: 6, lineHeight: 1.6 }}>
                  <li>
                    <strong>Giám sát liên tục ngay cả khi hạ bãi:</strong> Khi container được dỡ
                    khỏi rơ-moóc lưu tại bãi depot Cát Lái hoặc sang sà lan đường thủy, hộp đen vẫn
                    duy trì phát tín hiệu GPS và nhiệt độ không bị ngắt quãng.
                  </li>
                  <li>
                    <strong>Không khoan thủng thành cách nhiệt:</strong> Cảm biến trong khoang kết
                    nối không dây Bluetooth Low Energy Mesh tới Gateway gắn ngoài, đảm bảo không làm
                    rò rỉ nhiệt hay mất thẩm mỹ vỏ container.
                  </li>
                  <li>
                    <strong>Tự cấp nguồn vĩnh cửu:</strong> Tấm pin mặt trời tích hợp sạc liên tục
                    ban ngày, pin Lithium Thionyl Chloride dự phòng hoạt động bền bỉ trong môi
                    trường khắc nghiệt từ -30°C đến +70°C.
                  </li>
                </ul>
              </div>
            </div>

            <div style={{ marginTop: 18, display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
              <button
                type="button"
                onClick={() => setSelectedIoTModal(null)}
                className="lp-btn lp-btn--ghost lp-btn--sm"
              >
                Đóng
              </button>
              <button
                type="button"
                onClick={() => {
                  const telemetryExport = {
                    containerCode: selectedIoTModal.containerCode,
                    iotUnitModel: selectedIoTModal.iotUnitModel,
                    supplyAirTempC: selectedIoTModal.supplyAirTempC,
                    returnAirTempC: selectedIoTModal.returnAirTempC,
                    humidityPct: selectedIoTModal.humidityPct,
                    shockG: selectedIoTModal.shockG,
                    cellularNetwork: selectedIoTModal.cellularNetwork,
                    exportedAt: new Date().toISOString()
                  };
                  const blob = new Blob([JSON.stringify(telemetryExport, null, 2)], {
                    type: 'application/json'
                  });
                  const url = URL.createObjectURL(blob);
                  const a = document.createElement('a');
                  a.href = url;
                  a.download = `telemetry-iot-${selectedIoTModal.containerCode}.json`;
                  a.click();
                  URL.revokeObjectURL(url);
                  setBookingSuccess(
                    `Đã xuất gói dữ liệu Telemetry chuẩn JSON cho Container ${selectedIoTModal.containerCode}.`
                  );
                }}
                className="lp-btn lp-btn--primary lp-btn--sm"
              >
                <Download size={14} /> Xuất Dữ Liệu Hộp Đen (JSON)
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ── MODAL 1: HỒ SƠ TÀI XẾ CHUẨN GRAB DRIVER & THÔNG TIN CÁ NHÂN ── */}
      {serverLists && selectedDriverModal && <LiveCustomerDriverDialog driver={selectedDriverModal} authorName={user?.companyName || user?.fullName || user?.username} onClose={() => setSelectedDriverModal(null)} onChanged={driverRemote.reload} />}
      {!serverLists && selectedDriverModal && (
        <div
          style={{
            position: 'fixed',
            inset: 0,
            zIndex: 110,
            background: 'rgba(2, 12, 9, 0.72)',
            backdropFilter: 'blur(8px)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: 18
          }}
        >
          <div
            style={{
              width: '100%',
              maxWidth: 680,
              maxHeight: '92vh',
              overflowY: 'auto',
              borderRadius: 22,
              background: isDark ? '#061611' : '#ffffff',
              border: '1.5px solid rgba(16, 185, 129, 0.42)',
              boxShadow: '0 28px 65px rgba(0,0,0,0.52)',
              color: isDark ? '#f8fafc' : '#0f172a',
              overflowX: 'hidden'
            }}
          >
            {/* Grab-Style Top Emerald Banner */}
            <div
              style={{
                background: 'linear-gradient(135deg, #065f46 0%, #059669 55%, #10b981 100%)',
                padding: '18px 24px 52px',
                color: '#ffffff',
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'flex-start'
              }}
            >
              <div>
                <div
                  style={{
                    fontSize: '0.68rem',
                    fontWeight: 800,
                    letterSpacing: '0.08em',
                    opacity: 0.9
                  }}
                >
                  CCADRO GRAB-GRADE DRIVER PROFILE • XÁC THỰC ĐỊNH DANH B2B
                </div>
                <div style={{ fontSize: '0.82rem', fontWeight: 600, opacity: 0.92, marginTop: 2 }}>
                  Mã nhân sự: <strong>{selectedDriverModal.driverCode || 'DRV-FC-001'}</strong> •
                  Hạng GPLX <strong>{selectedDriverModal.licenseClass || 'FC'}</strong>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setSelectedDriverModal(null)}
                style={{
                  width: 32,
                  height: 32,
                  borderRadius: '50%',
                  background: 'rgba(255, 255, 255, 0.2)',
                  border: 'none',
                  color: '#ffffff',
                  cursor: 'pointer',
                  fontSize: '0.95rem',
                  fontWeight: 800
                }}
              >
                ✕
              </button>
            </div>

            {/* Overlapping Grab Portrait & Headline Identity */}
            <div
              style={{
                padding: '0 24px 24px',
                marginTop: -38,
                display: 'grid',
                gap: 16,
                fontSize: '0.82rem'
              }}
            >
              <div
                style={{
                  padding: '16px 18px',
                  borderRadius: 18,
                  background: isDark ? '#0b221a' : '#ffffff',
                  border: cardBorder,
                  boxShadow: '0 10px 28px rgba(0, 0, 0, 0.12)',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  flexWrap: 'wrap',
                  gap: 14
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: 14 }}>
                  <GrabDriverAvatar
                    name={
                      selectedDriverModal.fullName ||
                      selectedDriverModal.driverName ||
                      'Nguyễn Văn Tài'
                    }
                    status={selectedDriverModal.liveStatus || 'ON_TRIP'}
                    size={78}
                  />
                  <div>
                    <div
                      style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}
                    >
                      <h3 style={{ fontSize: '1.25rem', fontWeight: 800, margin: 0 }}>
                        {selectedDriverModal.fullName ||
                          selectedDriverModal.driverName ||
                          'Nguyễn Văn Tài'}
                      </h3>
                      <span
                        style={{
                          fontSize: '0.7rem',
                          fontWeight: 800,
                          padding: '2px 9px',
                          borderRadius: 999,
                          background:
                            selectedDriverModal.liveStatus === 'ON_TRIP'
                              ? 'rgba(56, 189, 248, 0.16)'
                              : selectedDriverModal.liveStatus === 'INACTIVE'
                                ? 'rgba(148, 163, 184, 0.2)'
                                : 'rgba(16, 185, 129, 0.16)',
                          color:
                            selectedDriverModal.liveStatus === 'ON_TRIP'
                              ? '#38bdf8'
                              : selectedDriverModal.liveStatus === 'INACTIVE'
                                ? '#94a3b8'
                                : '#10b981'
                        }}
                      >
                        ●{' '}
                        {selectedDriverModal.liveStatus === 'ON_TRIP'
                          ? 'Đang Chạy Chuyến'
                          : selectedDriverModal.liveStatus === 'INACTIVE'
                            ? 'Nghỉ Ca HOS'
                            : 'Sẵn Sàng Nhận Chuyến'}
                      </span>
                    </div>
                    <div style={{ fontSize: '0.76rem', opacity: 0.8, marginTop: 3 }}>
                      Khu vực: <strong>{selectedDriverModal.hometown || 'TP. Hồ Chí Minh'}</strong>{' '}
                      • {selectedDriverModal.experienceYears || 8} năm lái xe container
                    </div>
                    <div
                      style={{
                        fontSize: '0.84rem',
                        fontWeight: 800,
                        color: '#10b981',
                        marginTop: 4
                      }}
                    >
                      📞{' '}
                      {selectedDriverModal.phone ||
                        selectedDriverModal.driverPhone ||
                        '0903 812 456'}
                    </div>
                  </div>
                </div>

                {/* Quick Call & Message Actions */}
                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                  <a
                    href={`tel:${(selectedDriverModal.phone || selectedDriverModal.driverPhone || '0903812456').replace(/\s+/g, '')}`}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 6,
                      padding: '8px 14px',
                      borderRadius: 10,
                      background: 'linear-gradient(135deg, #10b981, #059669)',
                      color: '#ffffff',
                      fontSize: '0.78rem',
                      fontWeight: 700,
                      textDecoration: 'none'
                    }}
                  >
                    <PhoneCall size={14} /> Gọi Ngay
                  </a>
                  <button
                    type="button"
                    onClick={() =>
                      handleCopyPhone(selectedDriverModal.phone || selectedDriverModal.driverPhone)
                    }
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 5,
                      padding: '8px 11px',
                      borderRadius: 10,
                      background: subtleBg,
                      border: '1px solid rgba(148, 163, 184, 0.3)',
                      color: 'inherit',
                      fontSize: '0.76rem',
                      fontWeight: 700,
                      cursor: 'pointer'
                    }}
                  >
                    {copiedPhone ===
                    (selectedDriverModal.phone || selectedDriverModal.driverPhone) ? (
                      <>
                        <Check size={13} color="#10b981" /> Đã Copy
                      </>
                    ) : (
                      <>
                        <Copy size={13} /> Copy SĐT
                      </>
                    )}
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      const d = selectedDriverModal;
                      setSelectedDriverModal(null);
                      openDriverChat(d?.driverCode);
                    }}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 5,
                      padding: '8px 12px',
                      borderRadius: 10,
                      background: isDark ? 'rgba(16, 185, 129, 0.14)' : '#ecfdf5',
                      border: '1px solid rgba(16, 185, 129, 0.45)',
                      color: '#059669',
                      fontSize: '0.76rem',
                      fontWeight: 700,
                      cursor: 'pointer'
                    }}
                  >
                    <MessageSquare size={13} /> Chat Grab
                  </button>
                </div>
              </div>

              {/* 4 Grab-Style Golden Performance Stats */}
              <div
                style={{
                  display: 'grid',
                  gridTemplateColumns: 'repeat(4, 1fr)',
                  gap: 10
                }}
              >
                {[
                  {
                    label: 'ĐÁNH GIÁ SAO',
                    value: `★ ${Number(selectedDriverModal.rating || selectedDriverModal.driverSafetyScore || 4.95).toFixed(2)}`,
                    sub: 'Từ khách B2B',
                    color: '#f59e0b'
                  },
                  {
                    label: 'SỐ CHUYẾN CONT',
                    value: `${selectedDriverModal.totalTrips || 310}`,
                    sub: 'Hoàn tất an toàn',
                    color: '#10b981'
                  },
                  {
                    label: 'TỶ LỆ ĐÚNG GIỜ',
                    value: `${selectedDriverModal.onTimeRate || 99.2}%`,
                    sub: 'Cam kết SLA',
                    color: '#10b981'
                  },
                  {
                    label: 'ECO-DRIVING SCORE',
                    value: `${selectedDriverModal.ecoScore || 96}/100`,
                    sub: `${((selectedDriverModal.greenKmTotal || 36500) / 1000).toFixed(1)}k km xanh`,
                    color: '#38bdf8'
                  }
                ].map((stat) => (
                  <div
                    key={stat.label}
                    style={{
                      padding: '11px 10px',
                      borderRadius: 12,
                      background: subtleBg,
                      border: '1px solid rgba(148, 163, 184, 0.18)',
                      textAlign: 'center'
                    }}
                  >
                    <div style={{ fontSize: '0.64rem', opacity: 0.72, fontWeight: 700 }}>
                      {stat.label}
                    </div>
                    <div
                      style={{
                        fontSize: '1.05rem',
                        fontWeight: 800,
                        color: stat.color,
                        marginTop: 2
                      }}
                    >
                      {stat.value}
                    </div>
                    <div style={{ fontSize: '0.65rem', opacity: 0.7, marginTop: 1 }}>
                      {stat.sub}
                    </div>
                  </div>
                ))}
              </div>

              {/* Personal & Legal Dossier with Privacy CCCD Toggle */}
              <div
                style={{
                  padding: 15,
                  borderRadius: 14,
                  background: subtleBg,
                  border: '1px solid rgba(148, 163, 184, 0.18)',
                  display: 'grid',
                  gap: 10
                }}
              >
                <div
                  style={{
                    fontSize: '0.76rem',
                    fontWeight: 800,
                    color: '#10b981',
                    textTransform: 'uppercase'
                  }}
                >
                  Thông Tin Cá Nhân &amp; Hồ Sơ Pháp Lý Tài Xế
                </div>
                <div
                  style={{
                    display: 'grid',
                    gridTemplateColumns: 'repeat(auto-fit, minmax(190px, 1fr))',
                    gap: 10
                  }}
                >
                  <div>
                    <span style={{ fontSize: '0.72rem', opacity: 0.72 }}>Số CCCD / Định danh:</span>
                    <div
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: 6,
                        fontWeight: 800,
                        marginTop: 2
                      }}
                    >
                      <span>
                        {showFullCccd
                          ? selectedDriverModal.nationalId || '0790 8800 4129'
                          : `${(selectedDriverModal.nationalId || '0790 8800 4129').slice(0, 9)} ••••`}
                      </span>
                      <button
                        type="button"
                        onClick={() => setShowFullCccd((v) => !v)}
                        title={showFullCccd ? 'Che bớt số CCCD' : 'Hiện đầy đủ số CCCD'}
                        style={{
                          background: 'transparent',
                          border: 'none',
                          color: '#38bdf8',
                          cursor: 'pointer',
                          padding: 2
                        }}
                      >
                        {showFullCccd ? <EyeOff size={13} /> : <Eye size={13} />}
                      </button>
                    </div>
                  </div>

                  <div>
                    <span style={{ fontSize: '0.72rem', opacity: 0.72 }}>
                      Ngày sinh &amp; Quê quán:
                    </span>
                    <div
                      style={{
                        fontWeight: 800,
                        marginTop: 2,
                        display: 'flex',
                        alignItems: 'center',
                        gap: 5
                      }}
                    >
                      <Calendar size={12} color="#10b981" />
                      {selectedDriverModal.dateOfBirth || '14/05/1988'} •{' '}
                      {selectedDriverModal.hometown || 'TP.HCM'}
                    </div>
                  </div>

                  <div>
                    <span style={{ fontSize: '0.72rem', opacity: 0.72 }}>Số GPLX &amp; Hạng:</span>
                    <div style={{ fontWeight: 800, marginTop: 2 }}>
                      {selectedDriverModal.licenseNumber || '7901-8842-9012'} (Hạng{' '}
                      {selectedDriverModal.licenseClass || 'FC'})
                    </div>
                  </div>

                  <div>
                    <span style={{ fontSize: '0.72rem', opacity: 0.72 }}>Ngày hết hạn GPLX:</span>
                    <div style={{ fontWeight: 800, color: '#10b981', marginTop: 2 }}>
                      {selectedDriverModal.licenseExpiryDate || '18/10/2029'} (Còn hiệu lực)
                    </div>
                  </div>
                </div>

                {/* Safety Cert Badges */}
                <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', paddingTop: 4 }}>
                  {(
                    selectedDriverModal.safetyCerts || ['Eco-Driving GLEC v3', 'An Toàn Container']
                  ).map((cert) => (
                    <span
                      key={cert}
                      style={{
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 4,
                        fontSize: '0.7rem',
                        fontWeight: 700,
                        padding: '3px 9px',
                        borderRadius: 999,
                        background: 'rgba(16, 185, 129, 0.14)',
                        color: '#10b981',
                        border: '1px solid rgba(16, 185, 129, 0.28)'
                      }}
                    >
                      <Award size={11} /> {cert}
                    </span>
                  ))}
                </div>
              </div>

              {/* Assigned Container & Vehicle Box */}
              <div
                style={{
                  padding: 14,
                  borderRadius: 14,
                  background: 'rgba(56, 189, 248, 0.08)',
                  border: '1px solid rgba(56, 189, 248, 0.28)',
                  display: 'grid',
                  gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))',
                  gap: 10
                }}
              >
                <div>
                  <span style={{ fontSize: '0.72rem', opacity: 0.72 }}>Phương tiện đầu kéo:</span>
                  <div style={{ fontWeight: 800, color: '#38bdf8', marginTop: 2 }}>
                    {selectedDriverModal.assignedVehiclePlate ||
                      selectedDriverModal.licensePlate ||
                      '51C-888.99'}{' '}
                    (
                    {selectedDriverModal.assignedVehicleType ||
                      selectedDriverModal.vehicleType ||
                      'EV 40T'}
                    )
                  </div>
                </div>
                <div>
                  <span style={{ fontSize: '0.72rem', opacity: 0.72 }}>
                    Container đang phụ trách:
                  </span>
                  <div style={{ fontWeight: 800, color: '#10b981', marginTop: 2 }}>
                    {selectedDriverModal.assignedContainerCode ||
                      selectedDriverModal.containerCode ||
                      'Chưa gán vỏ Cont'}
                  </div>
                </div>
                <div>
                  <span style={{ fontSize: '0.72rem', opacity: 0.72 }}>
                    Hành trình &amp; Kiểm định Pre-Trip:
                  </span>
                  <div style={{ fontWeight: 700, marginTop: 2 }}>
                    {selectedDriverModal.currentRoute || 'Sẵn sàng tại Depot TP.HCM'} •{' '}
                    <span style={{ color: '#10b981' }}>
                      {selectedDriverModal.preTripTime || 'Pre-Trip 6/6 Đạt'}
                    </span>
                  </div>
                </div>
              </div>

              {/* Grab-Style B2B Customer Reviews & Live Rating Form */}
              <div
                style={{
                  padding: 15,
                  borderRadius: 14,
                  background: subtleBg,
                  border: '1px solid rgba(148, 163, 184, 0.18)',
                  display: 'grid',
                  gap: 10
                }}
              >
                <div
                  style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}
                >
                  <span
                    style={{ fontSize: '0.76rem', fontWeight: 800, textTransform: 'uppercase' }}
                  >
                    Đánh Giá &amp; Nhận Xét Từ Khách Hàng Doanh Nghiệp
                  </span>
                  <span style={{ fontSize: '0.72rem', color: '#f59e0b', fontWeight: 800 }}>
                    {(selectedDriverModal.recentReviews || []).length} nhận xét gần nhất
                  </span>
                </div>

                {(selectedDriverModal.recentReviews || []).length > 0 && (
                  <div style={{ display: 'grid', gap: 7, maxHeight: 130, overflowY: 'auto' }}>
                    {selectedDriverModal.recentReviews.map((rev) => (
                      <div
                        key={rev.id}
                        style={{
                          padding: '8px 11px',
                          borderRadius: 10,
                          background: isDark ? 'rgba(15, 23, 42, 0.6)' : '#ffffff',
                          border: '1px solid rgba(148, 163, 184, 0.16)',
                          fontSize: '0.75rem'
                        }}
                      >
                        <div
                          style={{
                            display: 'flex',
                            justifyContent: 'space-between',
                            fontWeight: 800
                          }}
                        >
                          <span>{rev.author}</span>
                          <span style={{ color: '#f59e0b' }}>
                            {'★'.repeat(rev.rating || 5)} • {rev.date}
                          </span>
                        </div>
                        <div style={{ opacity: 0.82, marginTop: 2 }}>{rev.comment}</div>
                        <div style={{ marginTop: 6, color: 'var(--text-muted)' }}>
                          {{ OPEN: 'Mới nhận', IN_PROGRESS: 'Đang xử lý', RESOLVED: 'Đã giải quyết' }[rev.handlingStatus] || 'Mới nhận'}
                        </div>
                        {rev.resolution && <div style={{ marginTop: 4 }}>Phản hồi: {rev.resolution}</div>}
                      </div>
                    ))}
                  </div>
                )}

                <div
                  style={{
                    display: 'flex',
                    gap: 8,
                    alignItems: 'center',
                    flexWrap: 'wrap',
                    paddingTop: 4
                  }}
                >
                  <div style={{ display: 'inline-flex', gap: 3 }}>
                    {[1, 2, 3, 4, 5].map((star) => (
                      <button
                        key={star}
                        type="button"
                        onClick={() => setDriverFeedbackRating(star)}
                        style={{
                          background: 'transparent',
                          border: 'none',
                          cursor: 'pointer',
                          padding: 2
                        }}
                      >
                        <Star
                          size={16}
                          fill={star <= driverFeedbackRating ? '#f59e0b' : 'none'}
                          color="#f59e0b"
                        />
                      </button>
                    ))}
                  </div>
                  <input
                    type="text"
                    value={driverFeedbackNote}
                    onChange={(e) => setDriverFeedbackNote(e.target.value)}
                    placeholder="Nhập nhận xét dịch vụ tài xế..."
                    style={{
                      flex: '1 1 200px',
                      padding: '6px 11px',
                      borderRadius: 8,
                      border: '1px solid rgba(148, 163, 184, 0.3)',
                      background: 'transparent',
                      color: 'inherit',
                      fontSize: '0.76rem'
                    }}
                  />
                  <button
                    type="button"
                    disabled={driverFeedbackSubmitting}
                    onClick={() => handleSubmitDriverReview(selectedDriverModal)}
                    style={{
                      padding: '6px 12px',
                      borderRadius: 8,
                      border: 'none',
                      background: '#059669',
                      color: '#ffffff',
                      fontSize: '0.74rem',
                      fontWeight: 700,
                      cursor: 'pointer'
                    }}
                  >
                    Gửi Đánh Giá
                  </button>
                </div>
              </div>
            </div>

            <div
              style={{
                padding: '0 24px 22px',
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: 10
              }}
            >
              <button
                type="button"
                onClick={() => {
                  const drv = selectedDriverModal;
                  setSelectedDriverModal(null);
                  setAssignModalDriver(drv);
                }}
                className="lp-btn lp-btn--ghost lp-btn--sm"
              >
                <Box size={14} /> Phân Công Container
              </button>

              <div style={{ display: 'flex', gap: 10 }}>
                <button
                  type="button"
                  onClick={() => {
                    const drv = selectedDriverModal;
                    setSelectedDriverModal(null);
                    openDriverChat(drv.driverCode);
                  }}
                  style={{
                    padding: '7px 13px',
                    borderRadius: 9,
                    border: '1px solid rgba(16, 185, 129, 0.45)',
                    background: isDark ? 'rgba(16, 185, 129, 0.16)' : '#ecfdf5',
                    color: '#059669',
                    fontSize: '0.76rem',
                    fontWeight: 700,
                    cursor: 'pointer',
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 6
                  }}
                >
                  <MessageSquare size={14} /> Chat Tài Xế
                </button>
                <button
                  type="button"
                  onClick={() => setSelectedDriverModal(null)}
                  className="lp-btn lp-btn--ghost lp-btn--sm"
                >
                  Đóng
                </button>
                {(selectedDriverModal.assignedShipmentCode || selectedDriverModal.shipmentCode) && (
                  <button
                    type="button"
                    onClick={() => {
                      const code =
                        selectedDriverModal.assignedShipmentCode ||
                        selectedDriverModal.shipmentCode;
                      setSelectedDriverModal(null);
                      setSelectedCode(code);
                      setActiveTab('tracking');
                    }}
                    className="lp-btn lp-btn--primary lp-btn--sm"
                  >
                    <Navigation size={14} /> Theo Dõi Xe &amp; Container 3D
                  </button>
                )}
              </div>
            </div>
          </div>
        </div>
      )}

      {/* ── MODAL 2: THÊM HỒ SƠ TÀI XẾ MỚI (LƯU DB & DIRECTORY) ── */}
      {showAddDriverModal && (
        <div
          style={{
            position: 'fixed',
            inset: 0,
            zIndex: 115,
            background: 'rgba(2, 12, 9, 0.72)',
            backdropFilter: 'blur(8px)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: 18
          }}
        >
          <form
            onSubmit={handleCreateDriver}
            style={{
              width: '100%',
              maxWidth: 560,
              borderRadius: 20,
              background: isDark ? '#061611' : '#ffffff',
              border: '1.5px solid rgba(16, 185, 129, 0.45)',
              boxShadow: '0 24px 55px rgba(0,0,0,0.48)',
              padding: 24,
              color: isDark ? '#f8fafc' : '#0f172a',
              display: 'grid',
              gap: 14
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <div>
                <div style={{ fontSize: '0.68rem', fontWeight: 800, color: '#10b981' }}>
                  QUẢN LÝ NHÂN SỰ LÁI XE • HỒ SƠ AN TOÀN
                </div>
                <h3 style={{ fontSize: '1.15rem', fontWeight: 800, margin: '2px 0 0' }}>
                  Đăng Ký Hồ Sơ Tài Xế Mới
                </h3>
              </div>
              <button
                type="button"
                onClick={() => setShowAddDriverModal(false)}
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: 'inherit',
                  cursor: 'pointer',
                  fontSize: '1rem',
                  fontWeight: 800
                }}
              >
                ✕
              </button>
            </div>

            <div
              style={{
                display: 'grid',
                gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
                gap: 12,
                fontSize: '0.78rem'
              }}
            >
              <label style={{ display: 'grid', gap: 5 }}>
                <span>Họ và tên tài xế *</span>
                <input
                  required
                  type="text"
                  value={newDriverForm.fullName}
                  onChange={(e) => setNewDriverForm((f) => ({ ...f, fullName: e.target.value }))}
                  placeholder="VD: Huỳnh Minh Tiến"
                  style={{
                    padding: '8px 11px',
                    borderRadius: 9,
                    border: '1px solid rgba(148,163,184,0.35)',
                    background: 'transparent',
                    color: 'inherit'
                  }}
                />
              </label>
              <label style={{ display: 'grid', gap: 5 }}>
                <span>Số điện thoại trực tiếp *</span>
                <input
                  required
                  type="text"
                  value={newDriverForm.phone}
                  onChange={(e) => setNewDriverForm((f) => ({ ...f, phone: e.target.value }))}
                  placeholder="VD: 0909 456 789"
                  style={{
                    padding: '8px 11px',
                    borderRadius: 9,
                    border: '1px solid rgba(148,163,184,0.35)',
                    background: 'transparent',
                    color: 'inherit'
                  }}
                />
              </label>
              <label style={{ display: 'grid', gap: 5 }}>
                <span>Mã nhân sự (DRV)</span>
                <input
                  type="text"
                  value={newDriverForm.driverCode}
                  onChange={(e) => setNewDriverForm((f) => ({ ...f, driverCode: e.target.value }))}
                  placeholder="Tự động tạo nếu để trống"
                  style={{
                    padding: '8px 11px',
                    borderRadius: 9,
                    border: '1px solid rgba(148,163,184,0.35)',
                    background: 'transparent',
                    color: 'inherit'
                  }}
                />
              </label>
              <label style={{ display: 'grid', gap: 5 }}>
                <span>Hạng GPLX</span>
                <select
                  value={newDriverForm.licenseClass}
                  onChange={(e) =>
                    setNewDriverForm((f) => ({ ...f, licenseClass: e.target.value }))
                  }
                  style={{
                    padding: '8px 11px',
                    borderRadius: 9,
                    border: '1px solid rgba(148,163,184,0.35)',
                    background: isDark ? '#0f172a' : '#f8fafc',
                    color: 'inherit'
                  }}
                >
                  <option value="FC">Hạng FC (Đầu kéo Container)</option>
                  <option value="C">Hạng C (Xe tải nặng)</option>
                </select>
              </label>
              <label style={{ display: 'grid', gap: 5 }}>
                <span>Số GPLX</span>
                <input
                  type="text"
                  value={newDriverForm.licenseNumber}
                  onChange={(e) =>
                    setNewDriverForm((f) => ({ ...f, licenseNumber: e.target.value }))
                  }
                  placeholder="7901-8899-1122"
                  style={{
                    padding: '8px 11px',
                    borderRadius: 9,
                    border: '1px solid rgba(148,163,184,0.35)',
                    background: 'transparent',
                    color: 'inherit'
                  }}
                />
              </label>
              <label style={{ display: 'grid', gap: 5 }}>
                <span>Số CCCD định danh</span>
                <input
                  type="text"
                  value={newDriverForm.nationalId}
                  onChange={(e) => setNewDriverForm((f) => ({ ...f, nationalId: e.target.value }))}
                  style={{
                    padding: '8px 11px',
                    borderRadius: 9,
                    border: '1px solid rgba(148,163,184,0.35)',
                    background: 'transparent',
                    color: 'inherit'
                  }}
                />
              </label>
              <label style={{ display: 'grid', gap: 5 }}>
                <span>Khu vực thường trú</span>
                <input
                  type="text"
                  value={newDriverForm.hometown}
                  onChange={(e) => setNewDriverForm((f) => ({ ...f, hometown: e.target.value }))}
                  style={{
                    padding: '8px 11px',
                    borderRadius: 9,
                    border: '1px solid rgba(148,163,184,0.35)',
                    background: 'transparent',
                    color: 'inherit'
                  }}
                />
              </label>
              <label style={{ display: 'grid', gap: 5 }}>
                <span>Biển số đầu kéo giao khoán</span>
                <input
                  type="text"
                  value={newDriverForm.assignedVehiclePlate}
                  onChange={(e) =>
                    setNewDriverForm((f) => ({ ...f, assignedVehiclePlate: e.target.value }))
                  }
                  style={{
                    padding: '8px 11px',
                    borderRadius: 9,
                    border: '1px solid rgba(148,163,184,0.35)',
                    background: 'transparent',
                    color: 'inherit'
                  }}
                />
              </label>
            </div>

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10, paddingTop: 8 }}>
              <button
                type="button"
                onClick={() => setShowAddDriverModal(false)}
                className="lp-btn lp-btn--ghost lp-btn--sm"
              >
                Hủy
              </button>
              <button type="submit" className="lp-btn lp-btn--primary lp-btn--sm">
                <UserPlus size={14} /> Lưu Hồ Sơ Tài Xế
              </button>
            </div>
          </form>
        </div>
      )}

      {/* ── MODAL 3: PHÂN CÔNG CONTAINER CHO TÀI XẾ ── */}
      {assignModalDriver && (
        <div
          style={{
            position: 'fixed',
            inset: 0,
            zIndex: 115,
            background: 'rgba(2, 12, 9, 0.72)',
            backdropFilter: 'blur(8px)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: 18
          }}
        >
          <div
            style={{
              width: '100%',
              maxWidth: 540,
              borderRadius: 20,
              background: isDark ? '#061611' : '#ffffff',
              border: '1.5px solid rgba(56, 189, 248, 0.45)',
              boxShadow: '0 24px 55px rgba(0,0,0,0.48)',
              padding: 24,
              color: isDark ? '#f8fafc' : '#0f172a',
              display: 'grid',
              gap: 14
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <div>
                <div style={{ fontSize: '0.68rem', fontWeight: 800, color: '#38bdf8' }}>
                  ĐIỀU PHỐI CONTAINER &amp; NHÂN SỰ
                </div>
                <h3 style={{ fontSize: '1.12rem', fontWeight: 800, margin: '2px 0 0' }}>
                  Gán Container cho Tài Xế: {assignModalDriver.fullName}
                </h3>
              </div>
              <button
                type="button"
                onClick={() => setAssignModalDriver(null)}
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: 'inherit',
                  cursor: 'pointer',
                  fontSize: '1rem',
                  fontWeight: 800
                }}
              >
                ✕
              </button>
            </div>

            <div style={{ fontSize: '0.78rem', opacity: 0.8 }}>
              Chọn vỏ container / vận đơn bên dưới để bàn giao trực tiếp cho tài xế{' '}
              <strong>{assignModalDriver.fullName}</strong> ({assignModalDriver.phone}).
            </div>

            <div style={{ display: 'grid', gap: 9, maxHeight: 300, overflowY: 'auto' }}>
              {userOwnShipments.map((s) => (
                <div
                  key={s.shipmentCode}
                  style={{
                    padding: '11px 14px',
                    borderRadius: 12,
                    background: subtleBg,
                    border: '1px solid rgba(148, 163, 184, 0.22)',
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    gap: 10,
                    fontSize: '0.76rem'
                  }}
                >
                  <div>
                    <div style={{ fontWeight: 800 }}>
                      <span style={{ color: '#38bdf8' }}>{s.containerCode}</span> •{' '}
                      <code>{s.shipmentCode}</code>
                    </div>
                    <div style={{ opacity: 0.78, marginTop: 2 }}>
                      {s.originName} ➔ {s.destinationName}
                    </div>
                    <div style={{ fontSize: '0.7rem', opacity: 0.72, marginTop: 2 }}>
                      Hiện tại: <strong>{s.driverName || 'Chưa phân công'}</strong>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => handleAssignDriverToShipment(assignModalDriver, s.shipmentCode)}
                    style={{
                      padding: '6px 12px',
                      borderRadius: 8,
                      border: 'none',
                      background: '#059669',
                      color: '#ffffff',
                      fontSize: '0.74rem',
                      fontWeight: 700,
                      cursor: 'pointer',
                      whiteSpace: 'nowrap'
                    }}
                  >
                    Giao Chuyến Này
                  </button>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* ── FLOATING CCADRO MESSENGER LAUNCHER ── */}
      {!chatModalOpen && (
        <button
          type="button"
          onClick={() => openDriverChat(chatTargetDriverCode)}
          style={{
            position: 'fixed',
            right: 22,
            bottom: 22,
            zIndex: 95,
            display: 'inline-flex',
            alignItems: 'center',
            gap: 10,
            padding: '11px 17px',
            borderRadius: 999,
            border: '1.5px solid rgba(255,255,255,0.28)',
            background: 'linear-gradient(135deg, #0084ff 0%, #059669 100%)',
            color: '#ffffff',
            fontSize: '0.82rem',
            fontWeight: 800,
            cursor: 'pointer',
            boxShadow: '0 14px 32px rgba(0, 132, 255, 0.38)'
          }}
        >
          <MessageSquare size={17} />
          <span>Messenger</span>
          {unreadDriverChatCount > 0 && (
            <span
              style={{
                minWidth: 20,
                height: 20,
                padding: '0 6px',
                borderRadius: 999,
                background: '#ef4444',
                color: '#ffffff',
                fontSize: '0.7rem',
                fontWeight: 800,
                display: 'inline-flex',
                alignItems: 'center',
                justifyContent: 'center'
              }}
            >
              {unreadDriverChatCount}
            </span>
          )}
        </button>
      )}

      {/* ── MODAL 4: GRAB / XANH SM 2-WAY DRIVER CHAT DRAWER ── */}
      <GrabDriverChatModal
        isOpen={chatModalOpen}
        onClose={() => setChatModalOpen(false)}
        isDark={isDark}
        drivers={enrichedDrivers}
        shipments={userOwnShipments}
        chatThreads={chatThreads}
        initialDriverCode={chatTargetDriverCode}
        user={user}
      />

      {/* ── MODAL 4B: B2B E-CONTRACT, SHA-256 SIGNATURE & SLA SETTLEMENT MODAL ── */}
      <CustomerContractModal
        isOpen={Boolean(activeContractModal)}
        onClose={() => setActiveContractModal(null)}
        isDark={isDark}
        contract={activeContractModal?.contract || null}
        shipment={activeContractModal?.shipment || null}
        user={user}
        onSignContract={handleSignContract}
        onRecordSlaEvent={handleRecordSlaEvent}
        onSettleWithEpod={handleSettleContractWithEpod}
        onOpenPayment={openPaymentForOrder}
        onTrack3D={(shipmentCode) => {
          setSelectedCode(shipmentCode);
          setActiveTab('tracking');
        }}
      />

      {/* ── MODAL 5: CUSTOMER B2B PAYMENT & VAT INVOICE MODAL ── */}
      <CustomerPaymentModal
        isOpen={paymentModalState.isOpen}
        onClose={() =>
          setPaymentModalState({ isOpen: false, targetOrder: null, targetPayment: null })
        }
        isDark={isDark}
        targetOrder={paymentModalState.targetOrder}
        targetPayment={paymentModalState.targetPayment}
        user={user}
        onCreateAndConfirm={handleCreateAndConfirmPayment}
        onConfirmExisting={handleConfirmExistingPayment}
        onRefundExisting={handleRefundExistingPayment}
        onWebhookConfirm={handleWebhookPaymentConfirm}
      />

      <AccountSettingsModal isOpen={openSettings} onClose={() => setOpenSettings(false)} />
    </div>
  );
}
