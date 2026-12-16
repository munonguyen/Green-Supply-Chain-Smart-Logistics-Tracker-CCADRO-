import HubFinancialLedger from '../earnings/HubFinancialLedger';
import { useHubWorkspaceQuery } from '../../../../hooks/useHubWorkspaceQuery';
import Pagination from '../../../../shared/components/pagination/Pagination';
import { runHubCommand, readCurrentPosition } from './hubCommand';
import CodConfirmationPanel from '../earnings/CodConfirmationPanel';
import { AuthenticatedEventSource } from '../../../../utils/AuthenticatedEventSource.js';
import { ReceiptForm } from '@/systems/operations/features/warehouses/WarehousePage';
import { isDrawerViewport, useResponsiveSidebar } from '@/hooks/useResponsiveSidebar';
import { BRAND_NAME } from '@/config/brand';
import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Box,
  Building2,
  CheckCircle2,
  ClipboardList,
  Compass,
  Cpu,
  Lock,
  MessageCircle,
  MessageSquare,
  Moon,
  PackageCheck,
  PanelLeftClose,
  PanelLeftOpen,
  RefreshCw,
  Send,
  Settings,
  Sparkles,
  Sun,
  Webhook
} from 'lucide-react';
import { useAuth } from '../../../../context/AuthContext';
import { useTheme } from '../../../../context/ThemeContext';
import { api } from '../../../../services/api';
import CcadroLogo from '../../../../shared/components/ui/CcadroLogo';
import UserAccountMenu from '../../../../shared/components/account/UserAccountMenu';
import AccountSettingsModal from '../../../../shared/components/account/AccountSettingsModal';
import SidebarAccountCard from '../../../../shared/components/account/SidebarAccountCard';
import { getRoleHeaderMeta } from '../../../../utils/userSettings';
import { formatVnd } from '../../../../utils/formatters';

import { elasticSearchMatch } from '../../../../utils/elasticSearch';
import GrabDriverAvatar from '../../../../shared/components/account/GrabDriverAvatar';
import HubShipperIsolationPanel from '../isolation/HubShipperIsolationPanel';
import HubIamAccountsTab from '../iam/HubIamAccountsTab';
import ShipperDossierPanel from '../shippers/ShipperDossierPanel';
import ShipperAvatar from '../shippers/ShipperAvatar';

import ShipperEarningsAndSlaPanel from '../earnings/ShipperEarningsAndSlaPanel';
import PhotoPodModal from '../../shared/PhotoPodModal';
import MessengerWorkspaceModal from '../../../../shared/chat/MessengerWorkspaceModal';
import RoleNotificationBell from '../../../../shared/notifications/RoleNotificationBell';
import { publishCrossRoleNotification } from '../../../../utils/roleNotificationSync';
import {
  INITIAL_HUB_POLICIES,
  INITIAL_TASK_RANGE_BATCHES,
  enrichSenderMetadata,
  parseTrackingTimeline
} from '../../shared/hubShipperSeedData';
import {
  getUnreadCountForViewer,
  loadChatThreadsMap,
  markChatThreadRead,
  sendGrabChatMessage,
  subscribeDriverChat,
  syncChatThreadFromDb
} from '../../../../utils/driverChatSync';

import {
  calculateHaversineKm,
  INITIAL_DISTRIBUTION_HUBS,
  INITIAL_HUB_LOCAL_SHIPPERS,
  INITIAL_MANIFEST_ITEMS,
  INITIAL_THIRD_PARTY_HANDOVERS,
  SHIPPER_SIDEBAR_SECTIONS,
  STORAGE_KEY_HANDOVERS,
  STORAGE_KEY_MANIFEST_ITEMS,
  STORAGE_KEY_HUB_SHIPPERS,
  STORAGE_KEY_TASK_RANGES,
  STORAGE_KEY_COD_REMITTANCES,
  loadStoredJson,
  saveStoredJson
} from './shipperPortalModel';
import ShipperPortalDispatchPanel from './panels/ShipperPortalDispatchPanel';
import ShipperPortalContainersPanel from './panels/ShipperPortalContainersPanel';
import ShipperPortalHubsPanel from './panels/ShipperPortalHubsPanel';
export { calculateHaversineKm } from './shipperPortalModel';
export default function ShipperPortalPage() {
  const {
    user,
    logout,
    accounts = [],
    hubAuthAuditLogs = [],
    demoIdentity,
    provisionHubAccount,
    toggleHubAccountStatus,
    adminDeleteAccount,
    adminRestoreAccount
  } = useAuth();
  const { isDark, toggleTheme } = useTheme();
  const navigate = useNavigate();

  const userRole = user?.role || 'HUB_SHIPPER';
  const isAdminRole = userRole === 'ADMIN';
  const isHubManager = userRole === 'HUB_MANAGER' || userRole === 'OPERATOR';
  const isHubShipper =
    userRole === 'HUB_SHIPPER' || userRole === 'SHIPPER' || userRole === 'DRIVER';
  const isReadOnlyAuditor = userRole === 'HUB_AUDITOR';
  const canIngestAndDispatch = isAdminRole || isHubManager;
  const canAssignCodeRange = isAdminRole || isHubManager;
  const canUpdateDeliveryPod = (isAdminRole || isHubManager || isHubShipper) && !isReadOnlyAuditor;
  const canManageHubIam = isAdminRole || isHubManager;

  const boundShipperDefault = useMemo(() => {
    const uname = (user?.username || '').toLowerCase();
    const explicitHub = user?.assignedHubCode;
    const explicitShipper = user?.assignedShipperCode;
    if (explicitHub) {
      return {
        hubCode: explicitHub,
        shipperCode: explicitShipper || null,
        enforced: !isAdminRole
      };
    }
    if (
      uname === 'shipper' ||
      uname.startsWith('shipper_bn') ||
      uname.includes('dinhbang') ||
      uname === 'hub_inspector_bn'
    ) {
      return {
        hubCode: 'HUB-DINHBANG-BN',
        shipperCode:
          uname === 'shipper_bn2'
            ? 'SHP-BN-002'
            : uname === 'shipper_bn3'
              ? 'SHP-BN-003'
              : isHubShipper
                ? 'SHP-BN-001'
                : null,
        enforced: !isAdminRole
      };
    }
    if (uname === 'shipper_amata' || uname === 'hub_mgr_amata') {
      return {
        hubCode: 'HUB-AMATA-BH',
        shipperCode: isHubShipper ? 'SHP-BH-101' : null,
        enforced: !isAdminRole
      };
    }
    return { hubCode: 'HUB-AMATA-BH', shipperCode: null, enforced: false };
  }, [user, isAdminRole, isHubShipper]);

  const strictHubIsolationEnforced = !isAdminRole;

  const [isSidebarCollapsed, setIsSidebarCollapsed] = useResponsiveSidebar();
  const [activeTab, setActiveTab] = useState('dispatch');
  const [warehouseReceiptOpen, setWarehouseReceiptOpen] = useState(false);
  const [receiving, setReceiving] = useState(false);

  const selectShipperTab = useCallback(
    (tabId) => {
      setActiveTab(tabId);
      if (isDrawerViewport()) {
        setIsSidebarCollapsed(true);
      }
    },
    [setIsSidebarCollapsed]
  );
  const [hubs, setHubs] = useState(demoIdentity ? INITIAL_DISTRIBUTION_HUBS : []);
  const [selectedHubCode, setSelectedHubCode] = useState(boundShipperDefault.hubCode);

  useEffect(() => {
    if (!isAdminRole && boundShipperDefault.hubCode) {
      setSelectedHubCode(boundShipperDefault.hubCode);
    }
  }, [isAdminRole, boundShipperDefault.hubCode]);

  const [handovers, setHandovers] = useState(() =>
    demoIdentity ? loadStoredJson(STORAGE_KEY_HANDOVERS, INITIAL_THIRD_PARTY_HANDOVERS) : []
  );
  const [shippers, setShippers] = useState(() =>
    demoIdentity ? loadStoredJson(STORAGE_KEY_HUB_SHIPPERS, INITIAL_HUB_LOCAL_SHIPPERS) : []
  );
  const [manifestItems, setManifestItems] = useState(() =>
    demoIdentity ? loadStoredJson(STORAGE_KEY_MANIFEST_ITEMS, INITIAL_MANIFEST_ITEMS) : []
  );
  const [hubPolicies, setHubPolicies] = useState(demoIdentity ? INITIAL_HUB_POLICIES : {});
  const [rangeAssignments, setRangeAssignments] = useState(() =>
    demoIdentity ? loadStoredJson(STORAGE_KEY_TASK_RANGES, INITIAL_TASK_RANGE_BATCHES) : []
  );
  const [shiftSettlements, setShiftSettlements] = useState([]);
  const [codRemittances, setCodRemittances] = useState(() =>
    demoIdentity ? loadStoredJson(STORAGE_KEY_COD_REMITTANCES, []) : []
  );
  const [dbConnected, setDbConnected] = useState(false);
  const [sseConnected, setSseConnected] = useState(false);
  const [lastDbSyncAt, setLastDbSyncAt] = useState(null);
  const [photoPodModalItem, setPhotoPodModalItem] = useState(null);
  const [zoomedPhotoItem, setZoomedPhotoItem] = useState(null);

  const [selectedShipperFilter, setSelectedShipperFilter] = useState('ALL');
  const [dispatchStatusFilter, setDispatchStatusFilter] = useState('ALL');
  const [searchQuery, setSearchQuery] = useState('');
  const [showDeletedManifest, setShowDeletedManifest] = useState(false);
  const [toast, setToast] = useState(null);
  const [syncingAction, setSyncingAction] = useState(null);

  // Two-way chat with container driver & Verdant Messenger
  const [messengerOpen, setMessengerOpen] = useState(false);
  const [openSettings, setOpenSettings] = useState(false);
  const [chatThreadsMap, setChatThreadsMap] = useState(() => loadChatThreadsMap());
  const [chatContainerCode, setChatContainerCode] = useState(null);
  const [chatDraft, setChatDraft] = useState('');
  const chatScrollRef = useRef(null);

  const showToast = useCallback((message) => {
    setToast({ message });
    setTimeout(() => setToast(null), 4200);
  }, []);

  const [remoteSummary, setRemoteSummary] = useState(null);
  const [remoteActiveShipper, setRemoteActiveShipper] = useState(null);
  const [pageMetadata, setPageMetadata] = useState({});
  const [debouncedHubSearch, setDebouncedHubSearch] = useState('');
  useEffect(() => {
    const timer = setTimeout(() => setDebouncedHubSearch(searchQuery), 300);
    return () => clearTimeout(timer);
  }, [searchQuery]);
  const scopeKey = JSON.stringify([
    selectedHubCode,
    selectedShipperFilter,
    dispatchStatusFilter,
    showDeletedManifest,
    debouncedHubSearch
  ]);
  const [pageSelection, setPageSelection] = useState({ scope: '', pages: {} });
  const hubPages = pageSelection.scope === scopeKey ? pageSelection.pages : {};
  const queryWorkspace = useHubWorkspaceQuery({
    hubCode: selectedHubCode === 'ALL' ? undefined : selectedHubCode,
    shipperCode: selectedShipperFilter === 'ALL' ? undefined : selectedShipperFilter,
    status: dispatchStatusFilter,
    deletedOnly: showDeletedManifest,
    q: debouncedHubSearch,
    size: 20,
    ...hubPages
  });

  useEffect(() => {
    if (demoIdentity) return;
    setManifestItems([]);
    setShippers([]);
    setHandovers([]);
    setRangeAssignments([]);
    setShiftSettlements([]);
    setCodRemittances([]);
    setRemoteSummary(null);
    setRemoteActiveShipper(null);
    setPageMetadata({});
    setDbConnected(false);
  }, [scopeKey, demoIdentity]);

  const refreshHubEcosystem = useCallback(
    async (force = false) => {
      try {
        if (!demoIdentity) {
          const workspace = await queryWorkspace(force);
          if (!workspace) return;
          const result = workspace.result ?? workspace.data;
          const data = result?.workspace;
          setPageMetadata(result?.pages || {});
          setRemoteSummary(result?.summary || null);
          setRemoteActiveShipper(data?.activeShipper || null);
          if (!data || !Array.isArray(data.manifestItems))
            throw new Error('Không nhận được dữ liệu hub đã xác thực');
          setHubs(data.hub ? [data.hub] : []);
          setHandovers(data.incomingHandovers || []);
          setManifestItems(data.manifestItems);
          setShippers(data.hubShippers || []);
          setRangeAssignments(data.rangeAssignments || []);
          setShiftSettlements(data.shiftSettlements || []);
          setCodRemittances(data.codRemittances || []);
          setHubPolicies(data.policy ? { [data.policy.hubCode]: data.policy } : {});
          setDbConnected(true);
          setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
          if (data.isolatedHubCode && strictHubIsolationEnforced)
            setSelectedHubCode(data.isolatedHubCode);
          return;
        }

        const [hubRes, handoverRes, shipperRes, itemRes, workspaceRes] = await Promise.all([
          Promise.resolve(api.getDistributionHubs?.()).catch(() => null),
          Promise.resolve(api.getShipperHandovers?.()).catch(() => null),
          Promise.resolve(api.getHubLocalShippers?.()).catch(() => null),
          Promise.resolve(api.getContainerManifestItems?.()).catch(() => null),
          Promise.resolve(
            api.getHubShipperWorkspace?.({
              username: user?.username,
              hubCode: selectedHubCode === 'ALL' ? undefined : selectedHubCode,
              includeDeleted: true
            })
          ).catch(() => null)
        ]);

        const hubList = hubRes?.result ?? hubRes?.data;
        if (Array.isArray(hubList) && hubList.length > 0) {
          setHubs(hubList);
        }
        const handoverList = handoverRes?.result ?? handoverRes?.data;
        if (Array.isArray(handoverList) && handoverList.length > 0) {
          setHandovers((prev) => {
            const merged = handoverList.map((dbItem) => {
              const localMatch = prev.find((p) => p.containerCode === dbItem.containerCode) || {};
              return { ...localMatch, ...dbItem };
            });
            saveStoredJson(STORAGE_KEY_HANDOVERS, merged);
            return merged;
          });
        }

        const workspaceData = workspaceRes?.result ?? workspaceRes?.data;
        if (workspaceData) {
          setDbConnected(true);
          setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
        } else if (Array.isArray(shipperRes?.result ?? shipperRes?.data)) {
          setDbConnected(true);
          setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
        }

        // Merge asset-service base lists first, then overlay authoritative hub-shipper-service MySQL rows
        const shipperList = shipperRes?.result ?? shipperRes?.data;
        const wsShippers = workspaceData?.hubShippers;
        if (
          (Array.isArray(shipperList) && shipperList.length > 0) ||
          (Array.isArray(wsShippers) && wsShippers.length > 0)
        ) {
          setShippers((prev) => {
            const byCode = new Map(prev.map((s) => [s.shipperCode, s]));
            if (Array.isArray(shipperList)) {
              shipperList.forEach((dbS) => {
                const seed =
                  INITIAL_HUB_LOCAL_SHIPPERS.find((x) => x.shipperCode === dbS.shipperCode) || {};
                byCode.set(dbS.shipperCode, {
                  ...seed,
                  ...(byCode.get(dbS.shipperCode) || {}),
                  ...dbS
                });
              });
            }
            if (Array.isArray(wsShippers)) {
              wsShippers.forEach((wsS) => {
                const seed =
                  INITIAL_HUB_LOCAL_SHIPPERS.find((x) => x.shipperCode === wsS.shipperCode) || {};
                byCode.set(wsS.shipperCode, {
                  ...seed,
                  ...(byCode.get(wsS.shipperCode) || {}),
                  ...wsS
                });
              });
            }
            const next = Array.from(byCode.values());
            saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
            return next;
          });
        }

        const itemList = itemRes?.result ?? itemRes?.data;
        const wsItems = workspaceData?.manifestItems;
        if (
          (Array.isArray(itemList) && itemList.length > 0) ||
          (Array.isArray(wsItems) && wsItems.length > 0)
        ) {
          setManifestItems((prev) => {
            const byCode = new Map(prev.map((i) => [i.itemCode, i]));
            if (Array.isArray(itemList)) {
              itemList.forEach((dbI) => {
                const seed = INITIAL_MANIFEST_ITEMS.find((x) => x.itemCode === dbI.itemCode) || {};
                byCode.set(dbI.itemCode, { ...seed, ...(byCode.get(dbI.itemCode) || {}), ...dbI });
              });
            }
            if (Array.isArray(wsItems)) {
              wsItems.forEach((wsI) => {
                const seed = INITIAL_MANIFEST_ITEMS.find((x) => x.itemCode === wsI.itemCode) || {};
                byCode.set(wsI.itemCode, { ...seed, ...(byCode.get(wsI.itemCode) || {}), ...wsI });
              });
            }
            const next = Array.from(byCode.values());
            saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
            return next;
          });
        }

        if (workspaceData?.hub) {
          setHubs((prev) =>
            prev.map((h) =>
              h.hubCode === workspaceData.hub.hubCode ? { ...h, ...workspaceData.hub } : h
            )
          );
        }
        if (workspaceData?.policy) {
          setHubPolicies((prev) => ({
            ...prev,
            [workspaceData.policy.hubCode]: workspaceData.policy
          }));
        }
        if (Array.isArray(workspaceData?.rangeAssignments)) {
          setRangeAssignments(workspaceData.rangeAssignments);
          saveStoredJson(STORAGE_KEY_TASK_RANGES, workspaceData.rangeAssignments);
        }
        if (Array.isArray(workspaceData?.shiftSettlements)) {
          setShiftSettlements(workspaceData.shiftSettlements);
        }
        if (Array.isArray(workspaceData?.codRemittances)) {
          setCodRemittances(workspaceData.codRemittances);
          saveStoredJson(STORAGE_KEY_COD_REMITTANCES, workspaceData.codRemittances);
        }
        if (workspaceData?.isolatedHubCode && strictHubIsolationEnforced) {
          setSelectedHubCode(workspaceData.isolatedHubCode);
        }
      } catch {
        if (!demoIdentity) {
          setDbConnected(false);
          return false;
        }
        // Demonstration data is restricted to explicit demo identity.
      }
    },
    [selectedHubCode, strictHubIsolationEnforced, user?.username, demoIdentity, queryWorkspace]
  );

  useEffect(() => {
    refreshHubEcosystem();
    const pollTimer = setInterval(() => {
      if (document.visibilityState !== 'hidden') refreshHubEcosystem();
    }, 30000);
    return () => clearInterval(pollTimer);
  }, [refreshHubEcosystem]);

  const latestWorkspaceRefresh = useRef(refreshHubEcosystem);
  useEffect(() => {
    latestWorkspaceRefresh.current = refreshHubEcosystem;
  }, [refreshHubEcosystem]);

  // Real-time Server-Sent Events (SSE) subscription directly from hub-shipper-service (:8089 via API Gateway)
  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.EventSource !== 'function') return undefined;
    let token = '';
    try {
      token = window.localStorage?.getItem?.('ccadro_token') || '';
    } catch {
      token = '';
    }
    if (
      !token ||
      token.startsWith('iam-jwt-') ||
      token.startsWith('customer-jwt-') ||
      token.startsWith('test-token-') ||
      typeof api.getHubShipperStreamUrl !== 'function'
    ) {
      return undefined;
    }

    let es = null;
    let refreshTimer;
    try {
      es = new AuthenticatedEventSource(
        api.getHubShipperStreamUrl({
          hubCode: selectedHubCode,
          token
        })
      );
      es.addEventListener('hub-stream-connected', () => {
        setSseConnected(true);
        setDbConnected(true);
      });
      es.addEventListener('hub-heartbeat', () => {
        setSseConnected(true);
      });
      es.addEventListener('hub-workspace-update', () => {
        setSseConnected(true);
        clearTimeout(refreshTimer);
        refreshTimer = setTimeout(() => {
          if (document.visibilityState !== 'hidden') latestWorkspaceRefresh.current(true);
        }, 250);
      });
      es.onerror = () => {
        setSseConnected(false);
      };
    } catch {
      setSseConnected(false);
    }

    return () => {
      clearTimeout(refreshTimer);
      es?.close();
    };
  }, [selectedHubCode]);

  useEffect(() => {
    const unsub = subscribeDriverChat((nextMap) => {
      setChatThreadsMap({ ...nextMap });
    });
    return unsub;
  }, []);

  const currentNavMeta = useMemo(() => {
    for (const sec of SHIPPER_SIDEBAR_SECTIONS) {
      const found = sec.items.find((i) => i.id === activeTab);
      if (found) return found;
    }
    return SHIPPER_SIDEBAR_SECTIONS[0].items[0];
  }, [activeTab]);

  const activeHub = useMemo(
    () => hubs.find((h) => h.hubCode === selectedHubCode) || hubs[0],
    [hubs, selectedHubCode]
  );

  const hubHandovers = useMemo(() => {
    if (selectedHubCode === 'ALL') return handovers;
    return handovers.filter((h) => h.hubCode === selectedHubCode);
  }, [handovers, selectedHubCode]);

  const activeContainer = useMemo(() => hubHandovers[0] || handovers[0], [hubHandovers, handovers]);

  const hubShippers = useMemo(() => {
    if (selectedHubCode === 'ALL') return shippers;
    return shippers.filter((s) => s.hubCode === selectedHubCode);
  }, [shippers, selectedHubCode]);

  const activePolicy = useMemo(
    () => hubPolicies[activeHub?.hubCode] || hubPolicies['HUB-DINHBANG-BN'],
    [hubPolicies, activeHub]
  );

  const activeShipperProfile = useMemo(() => {
    if (!demoIdentity) return remoteActiveShipper;
    if (isHubShipper && boundShipperDefault.shipperCode) {
      return (
        hubShippers.find((s) => s.shipperCode === boundShipperDefault.shipperCode) ||
        hubShippers[0] ||
        null
      );
    }
    if (selectedShipperFilter !== 'ALL') {
      return hubShippers.find((s) => s.shipperCode === selectedShipperFilter) || null;
    }
    if (strictHubIsolationEnforced) {
      return (
        hubShippers.find(
          (s) =>
            s.accountUsername === user?.username ||
            s.shipperCode === boundShipperDefault.shipperCode
        ) ||
        hubShippers[0] ||
        null
      );
    }
    return hubShippers[0] || null;
  }, [
    demoIdentity,
    remoteActiveShipper,
    hubShippers,
    selectedShipperFilter,
    strictHubIsolationEnforced,
    isHubShipper,
    user?.username,
    boundShipperDefault.shipperCode
  ]);

  // Compute live proximity table for each manifest item against all shippers in its Hub
  // When logged in as HUB_SHIPPER / SHIPPER, enforce strict shipper-level item scoping
  const handleSoftDeleteManifestItem = useCallback(
    async (itemCode) => {
      if (!demoIdentity)
        return runHubCommand(
          () => api.softDeleteHubManifestItem(itemCode),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã xóa kiện chưa phân công.'
        );
      const actor = user?.username || 'hub_manager';
      const deletedAt = new Date().toISOString();
      setManifestItems((prev) => {
        const updated = prev.map((it) =>
          it.itemCode === itemCode ? { ...it, isDeleted: true, deletedAt, deletedBy: actor } : it
        );
        try {
          window.localStorage.setItem(STORAGE_KEY_MANIFEST_ITEMS, JSON.stringify(updated));
        } catch {
          // ignore
        }
        return updated;
      });
      api.softDeleteHubManifestItem(itemCode, actor).catch(() => {});
      showToast(`Đã xóa mềm kiện hàng ${itemCode} (chuyển vào Thùng rác).`);
    },
    [demoIdentity, refreshHubEcosystem, user?.username, showToast]
  );

  const handleRestoreManifestItem = useCallback(
    async (itemCode) => {
      if (!demoIdentity)
        return runHubCommand(
          () => api.restoreHubManifestItem(itemCode),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã khôi phục kiện.'
        );
      setManifestItems((prev) => {
        const updated = prev.map((it) =>
          it.itemCode === itemCode
            ? { ...it, isDeleted: false, deletedAt: null, deletedBy: null }
            : it
        );
        try {
          window.localStorage.setItem(STORAGE_KEY_MANIFEST_ITEMS, JSON.stringify(updated));
        } catch {
          // ignore
        }
        return updated;
      });
      api.restoreHubManifestItem(itemCode).catch(() => {});
      showToast(`Đã khôi phục kiện hàng ${itemCode} về danh sách giao nhận.`);
    },
    [demoIdentity, refreshHubEcosystem, showToast]
  );

  const handleUpdateShipperProfile = useCallback(
    async (shipperCode, payload) => {
      if (!demoIdentity)
        return runHubCommand(
          () => api.updateHubShipperProfile(shipperCode, payload),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã lưu hồ sơ.'
        );
      try {
        const res = await api.updateHubShipperProfile?.(shipperCode, payload).catch(() => null);
        const serverShipper = res?.result ?? res?.data;
        setShippers((prev) => {
          const updated = prev.map((s) =>
            s.shipperCode === shipperCode ? { ...s, ...payload, ...(serverShipper || {}) } : s
          );
          saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, updated);
          return updated;
        });
        showToast(`Đã cập nhật hồ sơ xác thực & phương tiện cho ${shipperCode}.`);
      } catch (err) {
        showToast(err?.message || 'Không cập nhật được hồ sơ Shipper.');
      }
    },
    [demoIdentity, refreshHubEcosystem, showToast]
  );

  const handleVerifyShipperKyc = useCallback(
    async (shipperCode, payload) => {
      if (!demoIdentity)
        return runHubCommand(
          () => api.verifyHubShipperKyc(shipperCode, payload),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã cập nhật kết quả kiểm tra hồ sơ.'
        );
      try {
        const res = await api.verifyHubShipperKyc?.(shipperCode, payload).catch(() => null);
        const serverShipper = res?.result ?? res?.data;
        const verifiedAt = payload.kycStatus === 'VERIFIED' ? new Date().toISOString() : null;
        setShippers((prev) => {
          const updated = prev.map((s) =>
            s.shipperCode === shipperCode
              ? {
                  ...s,
                  kycStatus: payload.kycStatus,
                  kycNote: payload.kycNote,
                  kycVerifiedBy: user?.username || 'hub_manager',
                  kycVerifiedAt: verifiedAt,
                  ...(serverShipper || {})
                }
              : s
          );
          saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, updated);
          return updated;
        });
        showToast(
          payload.kycStatus === 'VERIFIED'
            ? `Đã phê duyệt xác thực eKYC chuẩn cho ${shipperCode}.`
            : `Đã cập nhật trạng thái hồ sơ ${shipperCode}.`
        );
      } catch (err) {
        showToast(err?.message || 'Không phê duyệt được hồ sơ Shipper.');
      }
    },
    [demoIdentity, refreshHubEcosystem, showToast, user?.username]
  );

  const cockpitRouteItems = useMemo(() => {
    return manifestItems
      .filter((item) => {
        if (item.isDeleted) return false;
        if (selectedHubCode !== 'ALL' && item.hubCode !== selectedHubCode) return false;
        if (isHubShipper && boundShipperDefault.shipperCode) {
          return item.assignedShipperCode === boundShipperDefault.shipperCode;
        }
        if (selectedShipperFilter !== 'ALL') {
          return item.assignedShipperCode === selectedShipperFilter;
        }
        return Boolean(item.assignedShipperCode);
      })
      .map((raw) => enrichSenderMetadata(raw));
  }, [
    manifestItems,
    selectedHubCode,
    isHubShipper,
    boundShipperDefault.shipperCode,
    selectedShipperFilter
  ]);

  const scopedManifestItemsBase = useMemo(() => {
    return manifestItems.filter((item) => {
      if (selectedHubCode !== 'ALL' && item.hubCode !== selectedHubCode) return false;
      if (isHubShipper && boundShipperDefault.shipperCode) {
        if (item.assignedShipperCode !== boundShipperDefault.shipperCode) return false;
      }
      if (selectedShipperFilter !== 'ALL' && item.assignedShipperCode !== selectedShipperFilter) {
        return false;
      }
      if (dispatchStatusFilter !== 'ALL' && item.dispatchStatus !== dispatchStatusFilter) {
        return false;
      }
      return true;
    });
  }, [
    manifestItems,
    selectedHubCode,
    isHubShipper,
    boundShipperDefault.shipperCode,
    selectedShipperFilter,
    dispatchStatusFilter
  ]);

  const deletedManifestCount = useMemo(
    () =>
      !demoIdentity
        ? Number(remoteSummary?.deletedItems || 0)
        : scopedManifestItemsBase.filter((item) => Boolean(item.isDeleted)).length,
    [demoIdentity, remoteSummary, scopedManifestItemsBase]
  );

  const activeOrDeletedManifestItems = useMemo(
    () =>
      scopedManifestItemsBase.filter((item) =>
        showDeletedManifest ? Boolean(item.isDeleted) : !item.isDeleted
      ),
    [scopedManifestItemsBase, showDeletedManifest]
  );

  const elasticManifestResult = useMemo(
    () =>
      elasticSearchMatch(activeOrDeletedManifestItems, demoIdentity ? searchQuery : '', [
        'itemCode',
        'cargoName',
        'consigneeName',
        'senderName',
        'deliveryZoneName',
        'deliveryAddress',
        'assignedShipperName',
        'assignedShipperCode'
      ]),
    [demoIdentity, activeOrDeletedManifestItems, searchQuery]
  );

  const enrichedManifestItems = useMemo(() => {
    return elasticManifestResult.items.map((rawItem) => {
      const item = enrichSenderMetadata(rawItem);
      const sameHubShippers = shippers.filter((s) => s.hubCode === item.hubCode);
      const shipperCandidates = sameHubShippers
        .map((s) => {
          const distanceKm = calculateHaversineKm(
            item.deliveryLat,
            item.deliveryLng,
            s.assignedLat,
            s.assignedLng
          );
          const inZone = distanceKm <= (s.coverageRadiusKm || 2.5);
          const coldOk = !item.requiresColdChain || Boolean(s.coldChainCapable);
          return {
            ...s,
            distanceKm: Math.round(distanceKm * 100) / 100,
            inZone,
            coldOk
          };
        })
        .sort((a, b) => {
          if (a.coldOk !== b.coldOk) return a.coldOk ? -1 : 1;
          return a.distanceKm - b.distanceKm;
        });

      return {
        ...item,
        trackingTimeline: parseTrackingTimeline(item),
        shipperCandidates,
        recommendedShipper: shipperCandidates[0] || null
      };
    });
  }, [elasticManifestResult.items, shippers]);

  const kpiStats = useMemo(() => {
    if (!demoIdentity)
      return {
        totalItems: 0,
        inContainerCount: 0,
        syncedToHubCount: 0,
        assignedOrOutCount: 0,
        deliveredCount: 0,
        ...remoteSummary
      };
    const scopeItems = manifestItems.filter((i) => {
      if (selectedHubCode !== 'ALL' && i.hubCode !== selectedHubCode) return false;
      if (isHubShipper && boundShipperDefault.shipperCode) {
        return i.assignedShipperCode === boundShipperDefault.shipperCode;
      }
      return true;
    });
    const inContainerCount = scopeItems.filter((i) => i.dispatchStatus === 'IN_CONTAINER').length;
    const syncedToHubCount = scopeItems.filter((i) => i.dispatchStatus === 'SYNCED_TO_HUB').length;
    const assignedOrOutCount = scopeItems.filter(
      (i) => i.dispatchStatus === 'ASSIGNED_TO_SHIPPER' || i.dispatchStatus === 'OUT_FOR_DELIVERY'
    ).length;
    const deliveredCount = scopeItems.filter((i) => i.dispatchStatus === 'DELIVERED_POD').length;
    return {
      totalItems: scopeItems.length,
      inContainerCount,
      syncedToHubCount,
      assignedOrOutCount,
      deliveredCount
    };
  }, [
    demoIdentity,
    remoteSummary,
    manifestItems,
    selectedHubCode,
    isHubShipper,
    boundShipperDefault.shipperCode
  ]);

  // Step 1: Send Container Cargo Manifest Data to the Hub System
  const handleIngestManifestToHub = async (containerCode) => {
    if (!containerCode) return;
    setSyncingAction(`INGEST_${containerCode}`);
    if (!demoIdentity) {
      try {
        await api.ingestContainerManifest(containerCode);
        await refreshHubEcosystem(true);
        showToast(
          'Đã nhận thông báo hàng sắp đến. Cần biên bản nhận hàng thực tế trước khi phân công.'
        );
      } catch (error) {
        showToast(error.message);
      } finally {
        setSyncingAction(null);
      }
      return;
    }

    try {
      const res = await Promise.resolve(api.ingestContainerManifest?.(containerCode)).catch(
        () => null
      );
      const nowIso = new Date().toISOString();

      setManifestItems((prev) => {
        const next = prev.map((item) => {
          if (item.containerCode !== containerCode) return item;
          const ingestedItems = res?.result ?? res?.data;
          const dbMatch = Array.isArray(ingestedItems)
            ? ingestedItems.find((d) => d.itemCode === item.itemCode)
            : null;
          if (dbMatch) return dbMatch;
          return {
            ...item,
            dispatchStatus:
              item.dispatchStatus === 'IN_CONTAINER' ? 'SYNCED_TO_HUB' : item.dispatchStatus
          };
        });
        saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
        return next;
      });

      setHandovers((prev) => {
        const next = prev.map((h) =>
          h.containerCode === containerCode
            ? {
                ...h,
                manifestIngested: true,
                manifestIngestedAt: nowIso,
                handoverStatus:
                  h.handoverStatus === 'AWAITING_ARRIVAL' ? 'AT_GATE_DOCKED' : h.handoverStatus,
                lastSyncStatus: 'MANIFEST_INGESTED',
                lastSyncPayload: JSON.stringify({
                  event: 'CONTAINER_MANIFEST_INGESTED_TO_HUB',
                  containerCode,
                  hubCode: h.hubCode,
                  itemCount: 3,
                  syncedAt: nowIso
                }),
                lastSyncedAt: nowIso
              }
            : h
        );
        saveStoredJson(STORAGE_KEY_HANDOVERS, next);
        return next;
      });

      showToast(
        `Đã gửi dữ liệu các món hàng từ Container ${containerCode} sang hệ thống ${activeHub?.hubName}!`
      );
    } finally {
      setSyncingAction(null);
    }
  };

  // Step 2: Geo-Proximity Auto-Dispatch to Local Shippers in the Hub
  const handleAutoDispatchByProximity = async (hubCode, containerCode) => {
    setSyncingAction(`DISPATCH_${hubCode || containerCode}`);
    if (!demoIdentity) {
      setActiveTab('policy');
      setSyncingAction(null);
      showToast('Chọn shipper và giao dải mã trong luồng hub đã kiểm tra tải trọng.');
      return;
    }

    try {
      const res = await Promise.resolve(
        api.autoDispatchByProximity?.({ hubCode, containerCode })
      ).catch(() => null);
      const nowIso = new Date().toISOString();

      setManifestItems((prev) => {
        const next = prev.map((item) => {
          const inScope =
            (containerCode && item.containerCode === containerCode) ||
            (!containerCode && (!hubCode || hubCode === 'ALL' || item.hubCode === hubCode));
          if (!inScope) return item;
          if (
            item.dispatchStatus === 'DELIVERED_POD' ||
            item.dispatchStatus === 'OUT_FOR_DELIVERY'
          ) {
            return item;
          }

          const ingestedItems = res?.result ?? res?.data;
          const dbMatch = Array.isArray(ingestedItems)
            ? ingestedItems.find((d) => d.itemCode === item.itemCode)
            : null;
          if (dbMatch && dbMatch.assignedShipperCode) return dbMatch;

          // Local deterministic Haversine proximity computation
          const candidateShippers = shippers.filter((s) => s.hubCode === item.hubCode);
          const eligible = candidateShippers.filter(
            (s) => !item.requiresColdChain || Boolean(s.coldChainCapable)
          );
          const pool = eligible.length > 0 ? eligible : candidateShippers;
          let best = pool[0];
          let minKm = Infinity;
          pool.forEach((s) => {
            const dist = calculateHaversineKm(
              item.deliveryLat,
              item.deliveryLng,
              s.assignedLat,
              s.assignedLng
            );
            if (dist < minKm) {
              minKm = dist;
              best = s;
            }
          });

          if (!best) return item;
          const roundedKm = Math.round(minKm * 100) / 100;
          const score = Math.min(99.8, Math.round((99.5 - roundedKm * 8.5 + 1.2) * 10) / 10);
          return {
            ...item,
            dispatchStatus: 'ASSIGNED_TO_SHIPPER',
            assignedShipperCode: best.shipperCode,
            assignedShipperName: best.fullName,
            proximityDistanceKm: roundedKm,
            matchScore: score,
            dispatchReason: `Gần vị trí phân công nhất (${roundedKm.toFixed(2)} km) • ${best.assignedZoneName} • ${
              item.requiresColdChain ? 'Đạt chuẩn Xe bảo ôn lạnh' : 'Khớp tải trọng tuyến nội khu'
            }`,
            assignedAt: nowIso
          };
        });
        saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
        return next;
      });

      if (containerCode) {
        setHandovers((prev) => {
          const next = prev.map((h) =>
            h.containerCode === containerCode
              ? {
                  ...h,
                  manifestIngested: true,
                  handoverStatus:
                    h.handoverStatus === 'AWAITING_ARRIVAL' ? 'AT_GATE_DOCKED' : h.handoverStatus,
                  lastSyncStatus: 'AUTO_DISPATCHED_BY_PROXIMITY',
                  lastSyncedAt: nowIso
                }
              : h
          );
          saveStoredJson(STORAGE_KEY_HANDOVERS, next);
          return next;
        });
      }

      showToast(
        'Đã tự động phân công từng món hàng cho các Shipper có vị trí phân công gần điểm giao nhất!'
      );
    } finally {
      setSyncingAction(null);
    }
  };

  // Manual reassign to a specific shipper in the Hub
  const handleManualAssignShipper = async (item, shipperCode) => {
    if (!demoIdentity) {
      try {
        await api.assignHubTaskRange({
          hubCode: item.hubCode,
          shipperCode,
          fromItemCode: item.itemCode,
          toItemCode: item.itemCode,
          assignedBy: user?.username
        });
        await refreshHubEcosystem(true);
        showToast('Đã phân công theo xác nhận của hệ thống.');
      } catch (error) {
        showToast(error.message);
      }
      return;
    }

    const targetShipper = shippers.find((s) => s.shipperCode === shipperCode);
    if (!targetShipper) return;

    await Promise.resolve(api.assignManifestItemToShipper?.(item.itemCode, shipperCode)).catch(
      () => null
    );
    const distKm =
      Math.round(
        calculateHaversineKm(
          item.deliveryLat,
          item.deliveryLng,
          targetShipper.assignedLat,
          targetShipper.assignedLng
        ) * 100
      ) / 100;

    setManifestItems((prev) => {
      const next = prev.map((m) =>
        m.itemCode === item.itemCode
          ? {
              ...m,
              dispatchStatus: 'ASSIGNED_TO_SHIPPER',
              assignedShipperCode: targetShipper.shipperCode,
              assignedShipperName: targetShipper.fullName,
              proximityDistanceKm: distKm,
              matchScore: Math.max(70, Math.round((99.2 - distKm * 8.5) * 10) / 10),
              dispatchReason: `Điều phối theo vị trí (${distKm.toFixed(2)} km tới chốt ${targetShipper.assignedZoneName})`
            }
          : m
      );
      saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
      return next;
    });

    showToast(
      `Đã phân công kiện ${item.itemCode} cho Shipper ${targetShipper.fullName} (cách vị trí phân công ${distKm.toFixed(2)} km)`
    );
  };

  // Step 3: Shipper Last-Mile Status Progression (Persisted directly to MySQL)
  const handleUpdateItemStatus = async (item, nextStatus) => {
    if (!demoIdentity) {
      try {
        if (nextStatus !== 'OUT_FOR_DELIVERY')
          throw new Error('Vui lòng hoàn tất bước xác nhận bằng chứng giao hàng.');
        await api.executeHubItemFieldAction(item.itemCode, { action: 'PICKUP_DEPART' });
        await refreshHubEcosystem(true);
        showToast('Đã ghi nhận xuất trạm từ hệ thống.');
      } catch (error) {
        showToast(error.message);
      }
      return;
    }

    const podName =
      nextStatus === 'DELIVERED_POD' ? `${item.consigneeName} (Ký nhận POD)` : undefined;
    const [fieldRes] = await Promise.all([
      nextStatus === 'OUT_FOR_DELIVERY'
        ? Promise.resolve(
            api.executeHubItemFieldAction?.(item.itemCode, { action: 'PICKUP_DEPART' })
          ).catch(() => null)
        : Promise.resolve(null),
      Promise.resolve(api.updateManifestItemStatus?.(item.itemCode, nextStatus, podName)).catch(
        () => null
      )
    ]);
    const dbSavedItem = fieldRes?.result ?? fieldRes?.data;
    if (dbSavedItem?.itemCode) {
      setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
    }

    const timeLabel = new Date().toLocaleTimeString('vi-VN', {
      hour: '2-digit',
      minute: '2-digit'
    });
    setManifestItems((prev) => {
      const next = prev.map((m) => {
        if (m.itemCode !== item.itemCode) return m;
        if (dbSavedItem?.itemCode) return { ...m, ...dbSavedItem };
        const timeline = parseTrackingTimeline(m);
        return {
          ...m,
          dispatchStatus: nextStatus,
          recipientPodName: podName || m.recipientPodName,
          deliveredAt: nextStatus === 'DELIVERED_POD' ? new Date().toISOString() : m.deliveredAt,
          trackingHistoryJson: JSON.stringify([
            ...timeline,
            {
              time: timeLabel,
              status: nextStatus,
              note:
                nextStatus === 'OUT_FOR_DELIVERY'
                  ? `Đã quét nhận kiện tại Trụ sở & xuất phát đi giao tới ${item.consigneeName}`
                  : `Cập nhật trạng thái giao nhận: ${nextStatus}`
            }
          ])
        };
      });
      saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);

      const containerItems = next.filter((i) => i.containerCode === item.containerCode);
      if (
        containerItems.length > 0 &&
        containerItems.every((i) => i.dispatchStatus === 'DELIVERED_POD')
      ) {
        setHandovers((hPrev) => {
          const hNext = hPrev.map((h) =>
            h.containerCode === item.containerCode
              ? {
                  ...h,
                  handoverStatus: 'SYNCED_3PL',
                  lastSyncStatus: 'SYNCED_3PL',
                  epodSignedBy: `Trụ sở ${h.hubCode} (Hoàn tất 100% kiện hàng Last-Mile)`
                }
              : h
          );
          saveStoredJson(STORAGE_KEY_HANDOVERS, hNext);
          return hNext;
        });
      }

      return next;
    });

    if (nextStatus === 'OUT_FOR_DELIVERY' && item.assignedShipperCode) {
      setShippers((sPrev) => {
        const sNext = sPrev.map((s) =>
          s.shipperCode === item.assignedShipperCode ? { ...s, shiftStatus: 'ON_DELIVERY' } : s
        );
        saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, sNext);
        return sNext;
      });
    }

    showToast(
      nextStatus === 'DELIVERED_POD'
        ? `Shipper ${item.assignedShipperName || ''} đã giao hoàn tất kiện ${item.itemCode} & ký POD!`
        : `Đã quét nhận xuất trạm & bắt đầu đi giao kiện ${item.itemCode}!`
    );
  };

  // Hub-shipper-service (:8089): Assign Task by Item Code Range (fromItemCode -> toItemCode)
  const handleAssignCodeRange = async ({ hubCode, shipperCode, fromItemCode, toItemCode }) => {
    if (!demoIdentity) {
      try {
        await api.assignHubTaskRange({
          hubCode,
          shipperCode,
          fromItemCode,
          toItemCode,
          assignedBy: user?.username
        });
        await refreshHubEcosystem(true);
        showToast('Đã phân công dải mã được hệ thống xác nhận.');
      } catch (error) {
        showToast(error.message);
      }
      return;
    }

    const shipper = shippers.find((s) => s.shipperCode === shipperCode && s.hubCode === hubCode);
    if (!shipper) {
      showToast(`Lỗi cô lập Trụ sở: Shipper ${shipperCode} không thuộc Trụ sở ${hubCode}.`);
      return;
    }

    const res = await Promise.resolve(
      api.assignHubTaskRange?.({
        hubCode,
        shipperCode,
        fromItemCode,
        toItemCode,
        assignedBy: user?.username || 'HUB_SUPERVISOR'
      })
    ).catch(() => null);

    const matchedItems = manifestItems.filter(
      (m) =>
        m.hubCode === hubCode &&
        m.itemCode.localeCompare(fromItemCode) >= 0 &&
        m.itemCode.localeCompare(toItemCode) <= 0
    );
    const totalWeightKg = matchedItems.reduce((acc, m) => acc + (Number(m.weightKg) || 0), 0);
    const nowIso = new Date().toISOString();

    setManifestItems((prev) => {
      const next = prev.map((m) => {
        if (
          m.hubCode === hubCode &&
          m.itemCode.localeCompare(fromItemCode) >= 0 &&
          m.itemCode.localeCompare(toItemCode) <= 0
        ) {
          const distKm =
            Math.round(
              calculateHaversineKm(
                m.deliveryLat,
                m.deliveryLng,
                shipper.assignedLat,
                shipper.assignedLng
              ) * 100
            ) / 100;
          const prevTimeline = parseTrackingTimeline(m);
          return {
            ...m,
            dispatchStatus:
              m.dispatchStatus === 'DELIVERED_POD' ? 'DELIVERED_POD' : 'ASSIGNED_TO_SHIPPER',
            assignedShipperCode: shipper.shipperCode,
            assignedShipperName: shipper.fullName,
            proximityDistanceKm: distKm,
            dispatchReason: `Giao theo dải mã ${fromItemCode} → ${toItemCode} • Phạm vi: ${shipper.todayDeliveryScope || shipper.assignedZoneName}`,
            trackingHistoryJson: JSON.stringify([
              ...prevTimeline,
              {
                time: new Date().toLocaleTimeString('vi-VN', {
                  hour: '2-digit',
                  minute: '2-digit'
                }),
                status: 'ASSIGNED_TO_SHIPPER',
                note: `Giao dải mã ${fromItemCode} → ${toItemCode} cho ${shipper.fullName}`
              }
            ])
          };
        }
        return m;
      });
      saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
      return next;
    });

    const rangeData = res?.result ?? res?.data;
    const createdBatch = rangeData || {
      id: `range-${Date.now()}`,
      batchCode: `BATCH-${hubCode.replace('HUB-', '')}-${String(rangeAssignments.length + 1).padStart(2, '0')}`,
      hubCode,
      shipperCode: shipper.shipperCode,
      shipperName: shipper.fullName,
      fromItemCode,
      toItemCode,
      totalItems: matchedItems.length,
      totalWeightKg: Math.round(totalWeightKg * 10) / 10,
      assignedZoneScope: shipper.todayDeliveryScope || shipper.assignedZoneName,
      batchStatus: 'ACTIVE_IN_SHIFT',
      assignedBy: user?.username || 'HUB_SUPERVISOR',
      assignedAt: nowIso
    };

    setRangeAssignments((prev) => {
      const next = [createdBatch, ...prev];
      saveStoredJson(STORAGE_KEY_TASK_RANGES, next);
      return next;
    });

    setShippers((prev) => {
      const next = prev.map((s) =>
        s.shipperCode === shipper.shipperCode
          ? { ...s, assignedCodeRangeFrom: fromItemCode, assignedCodeRangeTo: toItemCode }
          : s
      );
      saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
      return next;
    });

    publishCrossRoleNotification({
      eventType: 'HUB_RANGE_ASSIGNED',
      severity: 'INFO',
      senderRole: userRole,
      senderUsername: user?.username,
      senderName: user?.fullName || 'Điều hành Bưu cục',
      targetRoles: ['DRIVER', 'OPERATOR'],
      hubCode,
      shipperCode: shipper.shipperCode,
      title: `Giao dải đơn ${fromItemCode} → ${toItemCode} (${matchedItems.length} kiện)`,
      message: `Điều hành bưu cục đã phân công ${matchedItems.length} kiện hàng cho ${shipper.fullName}. Vui lòng quét nhận kiện tại trạm trước khi xuất phát.`
    });
    showToast(
      `Đã giao dải mã ${fromItemCode} → ${toItemCode} (${matchedItems.length} kiện) cho Shipper ${shipper.fullName}`
    );
  };

  // Hub-shipper-service (:8089): Submit Item Tracking, Handover Method, Cold-Chain Temp & Mandatory Photo POD to MySQL
  const handleConfirmPhotoPod = async ({
    itemCode,
    dispatchStatus,
    proofImageUrl,
    proofImageCaption,
    recipientPodName,
    handoverMethod,
    measuredTempC,
    codCollectionMethod,
    recipientOtpInput,
    podSignatureNote
  }) => {
    if (!demoIdentity) {
      try {
        await api.submitItemPhotoPod(itemCode, {
          dispatchStatus,
          proofImageUrl,
          proofImageCaption,
          recipientPodName,
          handoverMethod,
          measuredTempC,
          codCollectionMethod,
          recipientOtpInput,
          podSignatureNote
        });
        await refreshHubEcosystem(true);
        setPhotoPodModalItem(null);
        showToast('Đã xác thực bằng chứng và ghi nhận kết quả giao hàng.');
      } catch (error) {
        showToast(error.message);
      }
      return;
    }
    const res = await Promise.resolve(
      api.submitItemPhotoPod?.(itemCode, {
        dispatchStatus,
        proofImageUrl,
        proofImageCaption,
        recipientPodName,
        handoverMethod,
        measuredTempC,
        codCollectionMethod,
        recipientOtpInput,
        podSignatureNote
      })
    ).catch(() => null);

    const podUpdated = res?.result ?? res?.data;
    if (podUpdated?.itemCode) {
      setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
    }
    const nowIso = new Date().toISOString();
    let deliveredCoords = null;
    let shipperOwnerCode = null;
    let remainingInTransit = 0;
    let itemCodAmount = 0;

    setManifestItems((prev) => {
      const next = prev.map((m) => {
        if (m.itemCode !== itemCode) return m;
        shipperOwnerCode = m.assignedShipperCode;
        itemCodAmount = Number(m.codAmountVnd || 0);
        if (m.deliveryLat != null && m.deliveryLng != null) {
          deliveredCoords = [m.deliveryLat, m.deliveryLng];
        }
        if (podUpdated?.itemCode) return podUpdated;
        const timeline = parseTrackingTimeline(m);
        return {
          ...m,
          dispatchStatus,
          arrivedAtStop: true,
          proofImageUrl,
          proofImageCaption,
          proofUploadedAt: nowIso,
          deliveredAt: nowIso,
          recipientPodName,
          codStatus: codCollectionMethod || m.codStatus,
          trackingHistoryJson: JSON.stringify([
            ...timeline,
            {
              time: new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }),
              status: 'DELIVERED_POD',
              note: `Hoàn tất giao hàng kèm ảnh POD • ${recipientPodName}`
            }
          ])
        };
      });
      remainingInTransit = next.filter(
        (i) =>
          !i.isDeleted &&
          i.assignedShipperCode === shipperOwnerCode &&
          i.dispatchStatus === 'OUT_FOR_DELIVERY'
      ).length;
      saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
      return next;
    });

    if (shipperOwnerCode) {
      setShippers((prev) => {
        const next = prev.map((s) => {
          if (s.shipperCode !== shipperOwnerCode) return s;
          let nextCodHolding = Number(s.codHoldingVnd || 0);
          let nextCodQr = Number(s.codCollectedQrTodayVnd || 0);
          if (itemCodAmount > 0) {
            if (codCollectionMethod === 'COLLECTED_QR') {
              nextCodQr += itemCodAmount;
            } else {
              nextCodHolding += itemCodAmount;
            }
          }
          return {
            ...s,
            currentLat: deliveredCoords ? deliveredCoords[0] : s.currentLat,
            currentLng: deliveredCoords ? deliveredCoords[1] : s.currentLng,
            shiftStatus: remainingInTransit > 0 ? 'ON_DELIVERY' : 'AVAILABLE',
            codHoldingVnd: nextCodHolding,
            codCollectedQrTodayVnd: nextCodQr
          };
        });
        saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
        return next;
      });
    }

    setPhotoPodModalItem(null);
    publishCrossRoleNotification({
      eventType: 'LAST_MILE_POD_COMPLETED',
      severity: 'INFO',
      senderRole: userRole,
      senderUsername: user?.username,
      senderName: activeShipperProfile?.fullName || user?.fullName || 'Shipper Bưu cục',
      targetRoles: ['OPERATOR', 'CUSTOMER', 'ADMIN'],
      hubCode: selectedHubCode,
      title: `Đã giao thành công kiện ${itemCode} (Có ảnh POD)`,
      message: `Người nhận ${recipientPodName || 'tại điểm giao'} đã nhận đủ hàng và xác thực ảnh chứng từ giao nhận.`
    });
    showToast(`Đã lưu Ảnh xác thực POD & hoàn tất giao kiện ${itemCode}!`);
  };

  // GrabDriver / SPX Field Operations: Direct MySQL Persistence + Real-time SSE Sync
  const handleChangeShiftStatus = useCallback(
    async (shipperCode, nextShiftStatus) => {
      if (!demoIdentity)
        return runHubCommand(
          () =>
            nextShiftStatus === 'OFF_SHIFT'
              ? api.endHubShipperShift(shipperCode)
              : nextShiftStatus === 'AVAILABLE'
                ? api.checkInHubShipperShift(shipperCode)
                : api.updateHubShipperTelemetry(shipperCode, { shiftStatus: nextShiftStatus }),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã cập nhật ca theo phản hồi máy chủ.'
        );
      if (!shipperCode) return;
      const activeInTransit = manifestItems.filter(
        (m) =>
          !m.isDeleted &&
          m.assignedShipperCode === shipperCode &&
          m.dispatchStatus === 'OUT_FOR_DELIVERY'
      ).length;
      if (activeInTransit > 0 && nextShiftStatus !== 'ON_DELIVERY') {
        showToast(
          `Không thể chuyển trạng thái khi đang giữ ${activeInTransit} kiện Đang đi giao trên xe — vui lòng hoàn tất giao hàng hoặc lập biên bản sự cố trước!`
        );
        return;
      }
      const res = await Promise.resolve(
        api.updateHubShipperTelemetry
          ? api.updateHubShipperTelemetry(shipperCode, { shiftStatus: nextShiftStatus })
          : api.updateHubShipperProfile?.(shipperCode, { shiftStatus: nextShiftStatus })
      ).catch(() => null);
      const savedShipper = res?.result ?? res?.data;
      if (savedShipper?.shipperCode) {
        setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
      }
      setShippers((prev) => {
        const next = prev.map((s) =>
          s.shipperCode === shipperCode
            ? { ...s, shiftStatus: nextShiftStatus, ...(savedShipper || {}) }
            : s
        );
        saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
        return next;
      });
      const labelMap = {
        AVAILABLE: 'Đang nhận tuyến (Trực tuyến)',
        ON_DELIVERY: 'Đang đi giao trên tuyến',
        OFF_SHIFT: 'Tạm nghỉ ca'
      };
      showToast(`Đã cập nhật trạng thái: ${labelMap[nextShiftStatus] || nextShiftStatus}`);
    },
    [demoIdentity, refreshHubEcosystem, manifestItems, showToast]
  );

  const handleCheckInStopArrival = useCallback(
    async (item) => {
      if (!item?.itemCode) return;
      if (!demoIdentity)
        return runHubCommand(
          async () => {
            const position = await readCurrentPosition();
            return api.executeHubItemFieldAction(item.itemCode, {
              action: 'CHECKIN_ARRIVAL',
              ...position
            });
          },
          () => refreshHubEcosystem(true),
          showToast,
          'Đã ghi nhận vị trí thiết bị tại điểm giao.'
        );
      const timeLabel = new Date().toLocaleTimeString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit'
      });
      const res = await Promise.resolve(
        api.executeHubItemFieldAction?.(item.itemCode, {
          action: 'CHECKIN_ARRIVAL',
          currentLat: item.deliveryLat,
          currentLng: item.deliveryLng
        })
      ).catch(() => null);
      const dbItem = res?.result ?? res?.data;
      if (dbItem?.itemCode) {
        setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
      }

      setManifestItems((prev) => {
        const next = prev.map((m) => {
          if (m.itemCode !== item.itemCode) return m;
          if (dbItem?.itemCode) return { ...m, ...dbItem };
          const timeline = parseTrackingTimeline(m);
          if (timeline.some((t) => t.status === 'ARRIVED_AT_STOP')) {
            return { ...m, arrivedAtStop: true };
          }
          return {
            ...m,
            arrivedAtStop: true,
            trackingHistoryJson: JSON.stringify([
              ...timeline,
              {
                time: timeLabel,
                status: 'ARRIVED_AT_STOP',
                note: `Check-in GPS tại điểm giao ${item.consigneeName} (sai số < 35m)`
              }
            ])
          };
        });
        saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
        return next;
      });

      if (item.assignedShipperCode && item.deliveryLat != null && item.deliveryLng != null) {
        setShippers((prev) => {
          const next = prev.map((s) =>
            s.shipperCode === item.assignedShipperCode
              ? { ...s, currentLat: item.deliveryLat, currentLng: item.deliveryLng }
              : s
          );
          saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
          return next;
        });
      }
      showToast(`Đã ghi nhận đến điểm giao kiện ${item.itemCode} thành công!`);
    },
    [demoIdentity, refreshHubEcosystem, showToast]
  );

  const handleBatchPickupScan = useCallback(
    async (readyItems = []) => {
      if (!readyItems.length) return;
      if (!demoIdentity) {
        try {
          await api.batchPickupHubItems(readyItems.map((i) => i.itemCode));
          await refreshHubEcosystem(true);
          showToast('Đã xác nhận xuất trạm.');
        } catch (error) {
          showToast(error.message);
        }
        return;
      }

      const itemCodes = readyItems.map((r) => r.itemCode);
      const codes = new Set(itemCodes);
      const timeLabel = new Date().toLocaleTimeString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit'
      });

      const [batchRes] = await Promise.all([
        Promise.resolve(api.batchPickupHubItems?.(itemCodes)).catch(() => null),
        ...readyItems.map((it) =>
          Promise.resolve(api.updateManifestItemStatus?.(it.itemCode, 'OUT_FOR_DELIVERY')).catch(
            () => null
          )
        )
      ]);
      const dbItems = batchRes?.result ?? batchRes?.data;
      const dbMap = new Map(Array.isArray(dbItems) ? dbItems.map((d) => [d.itemCode, d]) : []);
      if (dbMap.size > 0) {
        setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
      }

      setManifestItems((prev) => {
        const next = prev.map((m) => {
          if (!codes.has(m.itemCode)) return m;
          if (dbMap.has(m.itemCode)) return { ...m, ...dbMap.get(m.itemCode) };
          const timeline = parseTrackingTimeline(m);
          return {
            ...m,
            dispatchStatus: 'OUT_FOR_DELIVERY',
            trackingHistoryJson: JSON.stringify([
              ...timeline,
              {
                time: timeLabel,
                status: 'OUT_FOR_DELIVERY',
                note: 'Quét mã vạch nhận hàng xuất trạm đồng loạt'
              }
            ])
          };
        });
        saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
        return next;
      });

      if (activeShipperProfile?.shipperCode) {
        setShippers((prev) => {
          const next = prev.map((s) =>
            s.shipperCode === activeShipperProfile.shipperCode
              ? { ...s, shiftStatus: 'ON_DELIVERY' }
              : s
          );
          saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
          return next;
        });
      }

      showToast(`Đã quét nhận xuất trạm ${readyItems.length} kiện hàng & cập nhật lộ trình giao!`);
    },
    [activeShipperProfile?.shipperCode, showToast, demoIdentity, refreshHubEcosystem]
  );

  const handleScanSingleCode = useCallback(
    async (code) => {
      const normalized = String(code || '')
        .trim()
        .toUpperCase();
      if (!normalized) return;
      let found = cockpitRouteItems.find((i) => i.itemCode.toUpperCase() === normalized);
      if (!found && !demoIdentity) {
        try {
          const result = await api.getHubManifestItem(normalized);
          found = result.data ?? result.result;
        } catch (error) {
          showToast(error.message);
          return;
        }
      }
      if (!found) {
        showToast(`Không tìm thấy mã kiện ${normalized} trong lộ trình phân công của ca trực này.`);
        return;
      }
      if (found.dispatchStatus === 'ASSIGNED_TO_SHIPPER') {
        handleUpdateItemStatus(found, 'OUT_FOR_DELIVERY');
        return;
      }
      if (found.dispatchStatus === 'OUT_FOR_DELIVERY') {
        setPhotoPodModalItem(found);
        showToast(`Đã quét mã ${found.itemCode} tại điểm giao — Vui lòng xác thực Ảnh POD.`);
        return;
      }
      showToast(`Kiện ${found.itemCode} đã hoàn tất giao hàng (POD).`);
    },
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [cockpitRouteItems, showToast, demoIdentity]
  );

  const handleReportNdrException = useCallback(
    async (item, reason, mode = 'ON_HOLD') => {
      if (!item?.itemCode) return;
      if (!demoIdentity)
        return runHubCommand(
          () =>
            api.executeHubItemFieldAction(item.itemCode, {
              action: mode === 'RTS' ? 'REPORT_RETURN_TO_HUB' : 'REPORT_ON_HOLD',
              reason
            }),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã ghi nhận kết quả giao thất bại theo chính sách.'
        );
      const currentAttempt = item.deliveryAttemptCount || 1;
      const maxAttempts = item.maxDeliveryAttempts || 3;
      const isAutoRts = mode === 'ON_HOLD' && currentAttempt >= maxAttempts;
      const effectiveMode = isAutoRts ? 'RTS' : mode;
      const targetStatus = effectiveMode === 'RTS' ? 'RETURN_PENDING' : 'NDR_RESCHEDULED';
      const actionName = effectiveMode === 'RTS' ? 'REPORT_RETURN_TO_HUB' : 'REPORT_NDR';
      const timeLabel = new Date().toLocaleTimeString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit'
      });
      const res = await Promise.resolve(
        api.executeHubItemFieldAction?.(item.itemCode, {
          action: actionName,
          reason
        })
      ).catch(() => null);
      const dbItem = res?.result ?? res?.data;
      if (dbItem?.itemCode) {
        setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
      }

      let remainingInTransit = 0;
      setManifestItems((prev) => {
        const next = prev.map((m) => {
          if (m.itemCode !== item.itemCode) return m;
          if (dbItem?.itemCode)
            return {
              ...m,
              ...dbItem,
              deliveryAttemptCount: currentAttempt + (effectiveMode === 'RTS' ? 0 : 1)
            };
          const timeline = parseTrackingTimeline(m);
          return {
            ...m,
            dispatchStatus: targetStatus,
            deliveryAttemptCount: currentAttempt + (effectiveMode === 'RTS' ? 0 : 1),
            ndrCount: (m.ndrCount || 0) + 1,
            ndrReason: reason,
            slaWindow:
              effectiveMode === 'RTS'
                ? isAutoRts
                  ? `Hết ${maxAttempts} lần phát — Tự động hoàn Bưu cục`
                  : 'Chờ hoàn về Bưu cục'
                : `Hẹn giao lại (Lần ${currentAttempt}/${maxAttempts})`,
            trackingHistoryJson: JSON.stringify([
              ...timeline,
              {
                time: timeLabel,
                status: targetStatus,
                note: isAutoRts
                  ? `Đã hết ${maxAttempts} lần phát — Hệ thống tự động chuyển hoàn Bưu cục: ${reason}`
                  : `${effectiveMode === 'RTS' ? 'Chờ hoàn Bưu cục' : `Sự cố giao hàng lần ${currentAttempt} / Hẹn giao lại`}: ${reason}`
              }
            ])
          };
        });
        remainingInTransit = next.filter(
          (i) =>
            !i.isDeleted &&
            i.assignedShipperCode === item.assignedShipperCode &&
            i.dispatchStatus === 'OUT_FOR_DELIVERY'
        ).length;
        saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
        return next;
      });

      if (item.assignedShipperCode && remainingInTransit === 0) {
        setShippers((prev) => {
          const next = prev.map((s) =>
            s.shipperCode === item.assignedShipperCode ? { ...s, shiftStatus: 'AVAILABLE' } : s
          );
          saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
          return next;
        });
      }
      publishCrossRoleNotification({
        eventType: effectiveMode === 'RTS' ? 'HUB_RETURN_PENDING' : 'LAST_MILE_NDR',
        severity: 'HIGH',
        senderRole: userRole,
        senderUsername: user?.username,
        senderName: activeShipperProfile?.fullName || user?.fullName || 'Shipper Bưu cục',
        targetRoles: ['OPERATOR', 'CUSTOMER', 'ADMIN'],
        hubCode: selectedHubCode,
        title:
          effectiveMode === 'RTS'
            ? `Chờ hoàn bưu cục kiện ${item.itemCode}`
            : `Hẹn giao lại kiện ${item.itemCode} (Lần ${currentAttempt}/${maxAttempts})`,
        message: `Lý do ghi nhận hiện trường: ${reason}`
      });
      showToast(
        isAutoRts
          ? `⚠️ Kiện ${item.itemCode} đã hết ${maxAttempts} lần phát hàng — Hệ thống tự động chuyển Hoàn Bưu cục!`
          : effectiveMode === 'RTS'
            ? `Đã chuyển kiện ${item.itemCode} sang Chờ hoàn Bưu cục.`
            : `Đã ghi nhận biên bản hẹn giao lại kiện ${item.itemCode} (Lần ${currentAttempt}/${maxAttempts}) & chuyển điểm dừng kế tiếp.`
      );
    },
    [
      demoIdentity,
      refreshHubEcosystem,
      activeShipperProfile?.fullName,
      selectedHubCode,
      showToast,
      user?.fullName,
      user?.username,
      userRole
    ]
  );

  const handleLogCall = useCallback(
    async (item) => {
      if (!demoIdentity)
        return runHubCommand(
          () => api.executeHubItemFieldAction(item.itemCode, { action: 'LOG_CALL' }),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã ghi nhận khai báo cuộc gọi.'
        );
      if (!item?.itemCode) return;
      const res = await Promise.resolve(
        api.executeHubItemFieldAction?.(item.itemCode, { action: 'LOG_CALL' })
      ).catch(() => null);
      const dbItem = res?.result ?? res?.data;
      if (dbItem?.itemCode) {
        setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
      }
      const timeLabel = new Date().toLocaleTimeString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit'
      });
      let currentCallCount = 1;
      setManifestItems((prev) => {
        const next = prev.map((m) => {
          if (m.itemCode !== item.itemCode) return m;
          currentCallCount = (m.callAttemptsCount || 0) + 1;
          const timeline = parseTrackingTimeline(m);
          return {
            ...m,
            ...(dbItem || {}),
            callAttemptsCount: currentCallCount,
            lastCalledAt: new Date().toISOString(),
            trackingHistoryJson: JSON.stringify([
              ...timeline,
              {
                time: timeLabel,
                status: 'OUT_FOR_DELIVERY',
                note: `Gọi điện liên hệ người nhận (Cuộc gọi #${currentCallCount})`
              }
            ])
          };
        });
        saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
        return next;
      });
      showToast(`Đã ghi nhận cuộc gọi #${currentCallCount} cho kiện ${item.itemCode}.`);
    },
    [demoIdentity, refreshHubEcosystem, showToast]
  );

  const handleScanHubReturn = useCallback(
    async (item) => {
      if (!demoIdentity)
        return runHubCommand(
          () => api.executeHubItemFieldAction(item.itemCode, { action: 'SCAN_HUB_RETURN' }),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã xác nhận nhận lại hàng tại hub.'
        );
      if (!item?.itemCode) return;
      const nowIso = new Date().toISOString();
      const timeLabel = new Date().toLocaleTimeString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit'
      });
      const res = await Promise.resolve(
        api.executeHubItemFieldAction?.(item.itemCode, {
          action: 'SCAN_HUB_RETURN',
          receivedBy: 'Thủ kho Hub'
        })
      ).catch(() => null);
      const dbItem = res?.result ?? res?.data;
      if (dbItem?.itemCode) {
        setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
      }
      setManifestItems((prev) => {
        const next = prev.map((m) => {
          if (m.itemCode !== item.itemCode) return m;
          const timeline = parseTrackingTimeline(m);
          return {
            ...m,
            ...(dbItem || {}),
            dispatchStatus: 'RETURNED_TO_HUB',
            returnedToHubAt: nowIso,
            hubReturnReceivedBy: 'Thủ kho Hub',
            trackingHistoryJson: JSON.stringify([
              ...timeline,
              {
                time: timeLabel,
                status: 'RETURNED_TO_HUB',
                note: 'Đã quét trả kho Bưu cục — Thủ kho ký nhận kiểm đếm nhập kho'
              }
            ])
          };
        });
        saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
        return next;
      });
      showToast(`Đã quét trả kho Bưu cục cho kiện ${item.itemCode} thành công!`);
    },
    [demoIdentity, refreshHubEcosystem, showToast]
  );

  const handleCheckInShift = useCallback(
    async (shipperCode) => {
      if (!demoIdentity)
        return runHubCommand(
          () => api.checkInHubShipperShift(shipperCode),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã điểm danh ca.'
        );
      if (!shipperCode) return;
      const res = await Promise.resolve(api.checkInHubShipperShift?.(shipperCode)).catch(
        () => null
      );
      const dbShipper = res?.result ?? res?.data;
      const nowIso = new Date().toISOString();
      setShippers((prev) => {
        const next = prev.map((s) =>
          s.shipperCode === shipperCode
            ? {
                ...s,
                ...(dbShipper || {}),
                shiftStatus: 'AVAILABLE',
                shiftCheckedInAt: nowIso
              }
            : s
        );
        saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
        return next;
      });
      showToast('Đã điểm danh nhận ca làm việc tại Bưu cục thành công!');
    },
    [demoIdentity, refreshHubEcosystem, showToast]
  );

  const handleEndShift = useCallback(
    async (shipperCode) => {
      if (!demoIdentity)
        return runHubCommand(
          () => api.endHubShipperShift(shipperCode),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã kết ca sau đối soát hàng và COD.'
        );
      if (!shipperCode) return;
      const res = await Promise.resolve(api.endHubShipperShift?.(shipperCode)).catch(() => null);
      const dbShipper = res?.result ?? res?.data;
      const nowIso = new Date().toISOString();
      setShippers((prev) => {
        const next = prev.map((s) =>
          s.shipperCode === shipperCode
            ? {
                ...s,
                ...(dbShipper || {}),
                shiftStatus: 'OFF_SHIFT',
                shiftEndedAt: nowIso
              }
            : s
        );
        saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
        return next;
      });
      showToast('Đã hoàn tất kiểm tra 3 cổng và Kết ca làm việc tại Bưu cục!');
    },
    [demoIdentity, refreshHubEcosystem, showToast]
  );

  const handleRemitCodCash = useCallback(
    async (payload) => {
      if (!demoIdentity)
        return runHubCommand(
          () => api.remitHubShipperCod(payload),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã gửi yêu cầu nộp COD, chờ Điều hành xác nhận chứng từ. Công nợ chưa được xóa.'
        );
      const res = await Promise.resolve(api.remitHubShipperCod?.(payload)).catch(() => null);
      const dbRemit = res?.result ?? res?.data;
      const remittedAmount = Number(payload.remittedAmountVnd || 0);

      if (dbRemit?.remittanceCode) {
        setCodRemittances((prev) => {
          const next = [dbRemit, ...prev];
          saveStoredJson(STORAGE_KEY_COD_REMITTANCES, next);
          return next;
        });
      } else {
        const localRemit = {
          id: Date.now(),
          remittanceCode: `REMIT-${payload.shipperCode}-${Date.now().toString().slice(-4)}`,
          hubCode: payload.hubCode,
          shipperCode: payload.shipperCode,
          remittedAmountVnd: remittedAmount,
          remittanceMethod: payload.remittanceMethod,
          cashierName: payload.cashierName,
          status: 'CONFIRMED',
          remittedAt: new Date().toISOString()
        };
        setCodRemittances((prev) => {
          const next = [localRemit, ...prev];
          saveStoredJson(STORAGE_KEY_COD_REMITTANCES, next);
          return next;
        });
      }

      setShippers((prev) => {
        const next = prev.map((s) => {
          if (s.shipperCode !== payload.shipperCode) return s;
          const prevHolding = Number(s.codHoldingVnd || 0);
          const newHolding = Math.max(0, prevHolding - remittedAmount);
          return {
            ...s,
            codHoldingVnd: newHolding
          };
        });
        saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
        return next;
      });

      showToast(
        `Đã nộp ${formatVnd(remittedAmount)} COD về Bưu cục thành công! Số dư COD tiền mặt đã được cập nhật.`
      );
      return dbRemit;
    },
    [demoIdentity, refreshHubEcosystem, showToast]
  );

  const handleRetryNdrDelivery = useCallback(
    async (item) => {
      if (!demoIdentity)
        return runHubCommand(
          () => api.executeHubItemFieldAction(item.itemCode, { action: 'RETRY_NDR' }),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã ghi nhận giao lại.'
        );
      if (!item?.itemCode) return;
      const timeLabel = new Date().toLocaleTimeString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit'
      });
      const res = await Promise.resolve(
        api.executeHubItemFieldAction?.(item.itemCode, { action: 'RETRY_NDR' })
      ).catch(() => null);
      const dbItem = res?.result ?? res?.data;
      if (dbItem?.itemCode) {
        setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
      }

      setManifestItems((prev) => {
        const next = prev.map((m) => {
          if (m.itemCode !== item.itemCode) return m;
          if (dbItem?.itemCode) return { ...m, ...dbItem };
          const timeline = parseTrackingTimeline(m);
          return {
            ...m,
            dispatchStatus: 'OUT_FOR_DELIVERY',
            slaWindow: 'Đang giao lại lần 2 trong ca',
            trackingHistoryJson: JSON.stringify([
              ...timeline,
              {
                time: timeLabel,
                status: 'OUT_FOR_DELIVERY',
                note: 'Người nhận xác nhận nhận hàng — Shipper mở lại lộ trình giao kiện'
              }
            ])
          };
        });
        saveStoredJson(STORAGE_KEY_MANIFEST_ITEMS, next);
        return next;
      });
      if (item.assignedShipperCode) {
        setShippers((prev) => {
          const next = prev.map((s) =>
            s.shipperCode === item.assignedShipperCode ? { ...s, shiftStatus: 'ON_DELIVERY' } : s
          );
          saveStoredJson(STORAGE_KEY_HUB_SHIPPERS, next);
          return next;
        });
      }
      showToast(`Đã kích hoạt lại lộ trình giao kiện ${item.itemCode}!`);
    },
    [demoIdentity, refreshHubEcosystem, showToast]
  );

  const handleSettleShiftPod = useCallback(
    async (shipper, calc) => {
      if (!demoIdentity)
        return runHubCommand(
          () =>
            api.settleHubShipperShift({
              hubCode: shipper.hubCode,
              shipperCode: shipper.shipperCode,
              note: 'Đối soát ca từ dữ liệu đầy đủ trong DB'
            }),
          () => refreshHubEcosystem(true),
          showToast,
          'Đã lưu phiếu đối soát nội bộ; chưa phải thanh toán ngân hàng.'
        );
      if (!shipper?.shipperCode) return;
      const res = await Promise.resolve(
        api.settleHubShipperShift?.({
          hubCode: shipper.hubCode,
          shipperCode: shipper.shipperCode,
          note: `Đối soát cuối ca ${calc.deliveredCount}/${calc.totalStops} chứng từ POD`
        })
      ).catch(() => null);
      const dbSettlement = res?.result ?? res?.data;
      if (dbSettlement?.settlementCode) {
        setLastDbSyncAt(new Date().toLocaleTimeString('vi-VN'));
        setShiftSettlements((prev) => [
          dbSettlement,
          ...prev.filter((s) => s.settlementCode !== dbSettlement.settlementCode)
        ]);
      }
      showToast(
        dbSettlement?.settlementCode
          ? `Đã xác nhận phiếu đối soát ${dbSettlement.settlementCode} cho ${shipper.fullName}!`
          : `Đã nộp đối soát chứng từ cuối ca cho ${shipper.fullName} (${calc.deliveredCount} POD hợp lệ)!`
      );
    },
    [demoIdentity, refreshHubEcosystem, showToast]
  );

  // Container Driver Chat helpers
  const activeChatHandover = useMemo(
    () => handovers.find((h) => h.containerCode === chatContainerCode) || null,
    [handovers, chatContainerCode]
  );

  const activeChatMessages = useMemo(() => {
    if (!chatContainerCode) return [];
    return chatThreadsMap[chatContainerCode] || [];
  }, [chatThreadsMap, chatContainerCode]);

  const openDriverChat = useCallback(async (handover) => {
    setChatContainerCode(handover.containerCode);
    markChatThreadRead(handover.containerCode, 'CUSTOMER');
    setChatThreadsMap(loadChatThreadsMap());
    if (handover.driverCode) {
      await syncChatThreadFromDb(handover.containerCode, handover.driverCode);
      setChatThreadsMap(loadChatThreadsMap());
    }
  }, []);

  const handleSendDriverChat = async (e) => {
    e?.preventDefault();
    if (!chatDraft.trim() || !activeChatHandover) return;
    const text = chatDraft.trim();
    setChatDraft('');
    await sendGrabChatMessage(activeChatHandover.containerCode, {
      senderRole: 'CUSTOMER',
      senderName: `${activeHub?.hubName || 'Trụ sở Giao nhận'} (${user?.username || 'shipper'})`,
      driverCode: activeChatHandover.driverCode,
      text
    });
    setChatThreadsMap(loadChatThreadsMap());
  };

  const handleSignOut = async () => {
    const outcome = await logout();
      if (outcome?.success === false) return;
    navigate('/login');
  };

  // Theme tokens matching CustomerPortalPage.jsx exactly
  const cardBg = isDark ? 'rgba(11, 25, 20, 0.92)' : '#ffffff';
  const cardBorder = isDark
    ? '1px solid rgba(110, 231, 183, 0.16)'
    : '1px solid rgba(15, 23, 42, 0.09)';
  const subtleBg = isDark ? 'rgba(15, 23, 42, 0.58)' : '#f8fafc';
  const textPrimary = isDark ? '#f1f5f9' : '#0f172a';
  const textMuted = isDark ? '#94a3b8' : '#64748b';

  return (
    <div
      className="lp-root app-container lv-hub"
      style={{
        background: isDark ? '#040f0c' : '#f1f7f4',
        color: textPrimary,
        fontFamily: "'Plus Jakarta Sans', 'Inter', sans-serif"
      }}
    >
      {/* ══════════════════════════════════════════════════════════════════
          1. COLLAPSIBLE SIDEBAR (ĐỒNG BỘ CHUẨN ADMIN & MOBILE DRAWER)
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
                subtitle="Giao nhận tại bưu cục"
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

          {/* Active Hub Workspace Badge */}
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
                ● BƯU CỤC ĐANG TRỰC
              </div>
              <div
                title={activeHub?.hubName}
                style={{
                  fontSize: '0.84rem',
                  fontWeight: 800,
                  marginTop: 2,
                  whiteSpace: 'nowrap',
                  overflow: 'hidden',
                  textOverflow: 'ellipsis'
                }}
              >
                {activeHub?.shortName || activeHub?.hubName}
              </div>
              <div
                style={{
                  fontSize: '0.72rem',
                  opacity: 0.72,
                  marginTop: 2,
                  display: 'flex',
                  justifyContent: 'space-between'
                }}
              >
                <span>
                  Mã: <code>{activeHub?.hubCode}</code>
                </span>
                <span>
                  <code>@{user?.username || 'shipper'}</code>
                </span>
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
            >
              HUB
            </div>
          )}
        </div>

        {/* Sidebar Scrollable Navigation */}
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
          {SHIPPER_SIDEBAR_SECTIONS.map((section) => (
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
                {section.items
                  .filter((item) => !item.allowedRoles || item.allowedRoles.includes(userRole))
                  .map((item) => {
                    const Icon = item.icon;
                    const active = activeTab === item.id;
                    return (
                      <button
                        key={item.id}
                        type="button"
                        onClick={() => selectShipperTab(item.id)}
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
                            {item.id === 'dispatch' && (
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
                                {kpiStats.totalItems} kiện
                              </span>
                            )}
                            {item.id === 'shippers' && (
                              <span
                                style={{
                                  fontSize: '0.7rem',
                                  fontWeight: 800,
                                  padding: '1px 7px',
                                  borderRadius: 999,
                                  background: isHubShipper
                                    ? 'rgba(16, 185, 129, 0.16)'
                                    : 'rgba(2, 132, 199, 0.16)',
                                  color: isHubShipper ? '#059669' : '#0284c7'
                                }}
                              >
                                {isHubShipper ? 'Cá nhân' : `${hubShippers.length} người`}
                              </span>
                            )}
                            {item.id === 'containers' && (
                              <span
                                style={{
                                  fontSize: '0.7rem',
                                  fontWeight: 800,
                                  padding: '1px 7px',
                                  borderRadius: 999,
                                  background: 'rgba(245, 158, 11, 0.18)',
                                  color: '#d97706'
                                }}
                              >
                                {hubHandovers.length} cont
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
                                {hubs.length} HUB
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

          {/* Hub Switcher (ADMIN only) or Quick Verified Shipper Dossier Card (Isolated Roles) */}
          {!isSidebarCollapsed && !strictHubIsolationEnforced && (
            <div style={{ marginTop: 4 }}>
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
                CHUYỂN TRỤ SỞ LÀM VIỆC
              </div>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
                {hubs.map((hub) => {
                  const isCurrent = selectedHubCode === hub.hubCode;
                  return (
                    <button
                      key={hub.hubCode}
                      type="button"
                      onClick={() => {
                        setSelectedHubCode(hub.hubCode);
                        setSelectedShipperFilter('ALL');
                      }}
                      style={{
                        padding: '8px 11px',
                        borderRadius: 10,
                        border: isCurrent
                          ? '1px solid rgba(16, 185, 129, 0.45)'
                          : '1px solid transparent',
                        background: isCurrent ? subtleBg : 'transparent',
                        color: isCurrent ? '#10b981' : textPrimary,
                        textAlign: 'left',
                        cursor: 'pointer',
                        fontSize: '0.77rem',
                        fontWeight: isCurrent ? 800 : 600
                      }}
                    >
                      <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                        <span>{hub.hubCode}</span>
                        {isCurrent && <span>●</span>}
                      </div>
                      <div
                        style={{
                          fontSize: '0.68rem',
                          color: textMuted,
                          whiteSpace: 'nowrap',
                          overflow: 'hidden',
                          textOverflow: 'ellipsis'
                        }}
                      >
                        {hub.districtZone}
                      </div>
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {!isSidebarCollapsed && strictHubIsolationEnforced && activeShipperProfile && (
            <div
              style={{
                marginTop: 4,
                padding: '11px 12px',
                borderRadius: 12,
                background: subtleBg,
                border: cardBorder,
                display: 'grid',
                gap: 6
              }}
            >
              <div
                style={{
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  gap: 6
                }}
              >
                <span
                  style={{
                    fontSize: '0.65rem',
                    fontWeight: 800,
                    color: '#059669',
                    letterSpacing: '0.06em'
                  }}
                >
                  HỒ SƠ XÁC THỰC eKYC
                </span>
                <span
                  style={{
                    fontSize: '0.65rem',
                    fontWeight: 800,
                    color: activeShipperProfile.kycStatus === 'VERIFIED' ? '#059669' : '#d97706'
                  }}
                >
                  {activeShipperProfile.kycStatus === 'VERIFIED' ? '✓ Đạt chuẩn' : 'Chờ duyệt'}
                </span>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <ShipperAvatar shipper={activeShipperProfile} size={38} showBadge />
                <div style={{ minWidth: 0 }}>
                  <div
                    style={{
                      fontSize: '0.8rem',
                      fontWeight: 800,
                      color: textPrimary,
                      whiteSpace: 'nowrap',
                      overflow: 'hidden',
                      textOverflow: 'ellipsis'
                    }}
                  >
                    {activeShipperProfile.fullName}
                  </div>
                  <div style={{ fontSize: '0.71rem', color: textMuted }}>
                    {activeShipperProfile.shipperCode} · {activeShipperProfile.vehiclePlate} · Hạng{' '}
                    {activeShipperProfile.driverLicenseClass || 'B2'}
                  </div>
                </div>
              </div>
              <button
                type="button"
                onClick={() => selectShipperTab('shippers')}
                style={{
                  marginTop: 2,
                  padding: '6px 9px',
                  borderRadius: 8,
                  border: '1px solid rgba(16, 185, 129, 0.35)',
                  background: 'rgba(16, 185, 129, 0.1)',
                  color: '#059669',
                  fontSize: '0.73rem',
                  fontWeight: 800,
                  cursor: 'pointer',
                  textAlign: 'center'
                }}
              >
                Xem chi tiết hồ sơ xác thực →
              </button>
            </div>
          )}
        </div>

        {/* Sidebar Bottom Summary & Account Card */}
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
                <span style={{ opacity: 0.75 }}>Trạng thái kết nối:</span>
                <strong style={{ color: sseConnected || dbConnected ? '#10b981' : '#d97706' }}>
                  ● {sseConnected || dbConnected ? 'Trực tuyến (Thời gian thực)' : 'Đang kết nối'}
                </strong>
              </div>
              {lastDbSyncAt && (
                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    marginBottom: 4,
                    fontSize: '0.69rem',
                    color: textMuted
                  }}
                >
                  <span>Cập nhật lúc:</span>
                  <strong>{lastDbSyncAt}</strong>
                </div>
              )}
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span style={{ opacity: 0.75 }}>
                  {isHubShipper ? 'Phương tiện trực:' : 'Shipper đang trực:'}
                </span>
                <strong>
                  {isHubShipper
                    ? activeShipperProfile?.vehiclePlate || '99C-182.68'
                    : `${hubShippers.length} Shipper`}
                </strong>
              </div>
            </div>
          ) : (
            <div
              style={{ textAlign: 'center', fontSize: '0.7rem', color: '#10b981', fontWeight: 800 }}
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
          2. MAIN WORKSPACE (2-TIER HEADER + TAB VIEWS)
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
        {/* 2-Tier Sticky Header matching CustomerPortalPage */}
        <header
          style={{
            position: 'sticky',
            top: 0,
            zIndex: 50,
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
          {/* Tier 1: Primary Command Strip */}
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
            {/* Left: Sidebar Toggle + Breadcrumb & Page Title */}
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
                  <span style={{ color: getRoleHeaderMeta(userRole).accentColor }}>
                    {getRoleHeaderMeta(userRole).shortBadge}
                  </span>
                  <span style={{ opacity: 0.45 }}>/</span>
                  <span>{activeHub?.hubCode}</span>
                  <span style={{ opacity: 0.45 }}>/</span>
                  <span style={{ color: isDark ? '#cbd5e1' : '#334155' }}>
                    {currentNavMeta.shortLabel}
                  </span>
                </div>
                <h1
                  className="topbar-title"
                  title={`${currentNavMeta.label} — ${activeHub?.shortName || activeHub?.hubName}`}
                >
                  {currentNavMeta.label}
                </h1>
              </div>
            </div>

            {/* Right: Immutable RBAC Scope Badge + Hub Selector Pills + Sync + Messenger + Theme + Settings */}
            <div className="topbar-actions">
              <span
                data-testid="hub-rbac-scope-badge"
                className="topbar-status-pill"
                title={
                  isReadOnlyAuditor
                    ? `CHỈ ĐỌC (AUDITOR) • ${selectedHubCode}`
                    : strictHubIsolationEnforced
                      ? `Tài xế Bưu cục • ${selectedHubCode}${boundShipperDefault.shipperCode ? ` • ${boundShipperDefault.shipperCode}` : ''}`
                      : `QUẢN TRỊ TOÀN HUB (${userRole})`
                }
                style={{
                  borderColor: strictHubIsolationEnforced
                    ? 'rgba(5, 150, 105, 0.55)'
                    : 'var(--border-color)',
                  background: isReadOnlyAuditor
                    ? 'rgba(245, 158, 11, 0.14)'
                    : strictHubIsolationEnforced
                      ? 'rgba(16, 185, 129, 0.14)'
                      : subtleBg,
                  color: isReadOnlyAuditor
                    ? '#d97706'
                    : strictHubIsolationEnforced
                      ? '#059669'
                      : textPrimary
                }}
              >
                <Lock size={13} />
                {isReadOnlyAuditor
                  ? `AUDITOR • ${selectedHubCode}`
                  : strictHubIsolationEnforced
                    ? `${boundShipperDefault.shipperCode || userRole} • ${selectedHubCode}`
                    : `TOÀN HUB (${userRole})`}
              </span>

              <div
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 3,
                  padding: 3,
                  borderRadius: 10,
                  background: subtleBg,
                  border: cardBorder,
                  flexShrink: 0
                }}
              >
                {hubs
                  .filter((h) => !strictHubIsolationEnforced || h.hubCode === selectedHubCode)
                  .map((hub) => {
                    const active = selectedHubCode === hub.hubCode;
                    return (
                      <button
                        key={hub.hubCode}
                        type="button"
                        data-testid={`hub-pill-${hub.hubCode}`}
                        onClick={() => {
                          if (strictHubIsolationEnforced) return;
                          setSelectedHubCode(hub.hubCode);
                          setSelectedShipperFilter('ALL');
                        }}
                        style={{
                          padding: '5px 9px',
                          borderRadius: 7,
                          border: 'none',
                          background: active
                            ? 'linear-gradient(135deg, #10b981, #059669)'
                            : 'transparent',
                          color: active ? '#ffffff' : textMuted,
                          fontSize: '0.72rem',
                          fontWeight: 800,
                          whiteSpace: 'nowrap',
                          cursor: strictHubIsolationEnforced ? 'default' : 'pointer'
                        }}
                      >
                        {hub.hubCode.replace('HUB-', '')}
                      </button>
                    );
                  })}
              </div>

              <button
                type="button"
                className="topbar-btn"
                onClick={refreshHubEcosystem}
                title="Đồng bộ dữ liệu Trụ sở"
              >
                <RefreshCw size={14} />
                <span className="topbar-label topbar-label-compact">Đồng bộ</span>
              </button>

              <button
                type="button"
                className="topbar-btn topbar-btn-messenger"
                onClick={() => setMessengerOpen(true)}
                title="Mở Tin nhắn Điều phối & Bưu cục"
              >
                <MessageCircle size={15} />
                <span className="topbar-label">Messenger</span>
                {getUnreadCountForViewer(chatThreadsMap, userRole) > 0 && (
                  <span className="topbar-count-pill">
                    {getUnreadCountForViewer(chatThreadsMap, userRole)}
                  </span>
                )}
              </button>

              <RoleNotificationBell
                user={user}
                isDark={isDark}
                compactLabel="Thông báo"
                panelTitle="Thông báo Bưu cục & Giao nhận"
              />

              <button
                type="button"
                className="topbar-btn topbar-btn-icon"
                onClick={toggleTheme}
                title={isDark ? 'Chuyển sang giao diện Sáng' : 'Chuyển sang giao diện Tối'}
                aria-label="Đổi giao diện Sáng / Tối"
              >
                {isDark ? <Sun size={15} color="#f59e0b" /> : <Moon size={15} color="#6366f1" />}
              </button>

              <button
                type="button"
                data-testid="topbar-quick-settings"
                className="topbar-btn topbar-btn-icon"
                onClick={() => setOpenSettings(true)}
                title="Cài đặt Trụ sở, Geofence GPS & Tài khoản"
                aria-label="Cài đặt tài khoản & nghiệp vụ"
              >
                <Settings size={15} />
              </button>

              <span className="topbar-divider" aria-hidden="true" />

              <UserAccountMenu variant="portal" compact />
            </div>
          </div>

          {/* Tier 2: Contextual Navigation Tabs & Quick Pipeline Actions */}
          <div
            className="portal-subnav"
            style={{
              minHeight: 46,
              borderTop: isDark
                ? '1px solid rgba(255, 255, 255, 0.05)'
                : '1px solid rgba(15, 23, 42, 0.05)',
              flexWrap: 'wrap'
            }}
          >
            {/* Navigation Tab Pills */}
            <div className="hub-tab-list">
              {SHIPPER_SIDEBAR_SECTIONS.flatMap((s) => s.items)
                .filter((item) => !item.allowedRoles || item.allowedRoles.includes(userRole))
                .map((item) => {
                  const Icon = item.icon;
                  const active = activeTab === item.id;
                  return (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => setActiveTab(item.id)}
                      style={{
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 7,
                        padding: '6px 13px',
                        borderRadius: 9,
                        border: active
                          ? '1px solid rgba(16, 185, 129, 0.45)'
                          : '1px solid transparent',
                        background: active ? 'rgba(16, 185, 129, 0.14)' : 'transparent',
                        color: active ? '#059669' : textMuted,
                        fontSize: '0.78rem',
                        fontWeight: active ? 800 : 600,
                        cursor: 'pointer'
                      }}
                    >
                      <Icon size={14} />
                      <span>{item.label}</span>
                    </button>
                  );
                })}
            </div>

            {/* 2-Step Pipeline CTA Buttons restricted to HUB_MANAGER / ADMIN */}
            {activeContainer && canIngestAndDispatch && (
              <div className="hub-dispatch-actions">
                <button type="button" onClick={() => setWarehouseReceiptOpen(true)}>
                  Xác nhận nhận hàng thực tế
                </button>
                <button
                  type="button"
                  data-testid="btn-ingest-manifest"
                  disabled={syncingAction === `INGEST_${activeContainer.containerCode}`}
                  onClick={() => handleIngestManifestToHub(activeContainer.containerCode)}
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 6,
                    padding: '6px 12px',
                    borderRadius: 9,
                    border: '1px solid rgba(217, 119, 6, 0.4)',
                    background: 'rgba(245, 158, 11, 0.13)',
                    color: isDark ? '#fbbf24' : '#b45309',
                    fontSize: '0.75rem',
                    fontWeight: 800,
                    cursor: 'pointer'
                  }}
                >
                  <Webhook size={13} />
                  1. Nhận dữ liệu Hàng hóa từ Container ({activeContainer.containerCode})
                </button>

                <button
                  type="button"
                  data-testid="btn-auto-dispatch-proximity"
                  disabled={
                    syncingAction ===
                    `DISPATCH_${activeHub?.hubCode || activeContainer.containerCode}`
                  }
                  onClick={() =>
                    handleAutoDispatchByProximity(activeHub?.hubCode, activeContainer.containerCode)
                  }
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 6,
                    padding: '6px 14px',
                    borderRadius: 9,
                    border: 'none',
                    background: 'linear-gradient(135deg, #10b981, #059669)',
                    color: '#ffffff',
                    fontSize: '0.75rem',
                    fontWeight: 800,
                    cursor: 'pointer',
                    boxShadow: '0 4px 12px rgba(16, 185, 129, 0.25)'
                  }}
                >
                  <Sparkles size={13} />
                  {demoIdentity
                    ? '2. Tự động chia đơn cho Shipper gần vị trí nhất'
                    : '2. Giao dải mã cho Shipper'}
                </button>
              </div>
            )}
          </div>
        </header>

        {toast && (
          <div
            style={{
              position: 'fixed',
              bottom: 24,
              right: 24,
              zIndex: 3500,
              padding: '13px 20px',
              borderRadius: 12,
              background: '#059669',
              color: '#fff',
              fontWeight: 700,
              fontSize: 13,
              boxShadow: '0 14px 34px rgba(0,0,0,0.3)',
              display: 'flex',
              alignItems: 'center',
              gap: 9
            }}
          >
            <CheckCircle2 size={17} />
            {toast.message}
          </div>
        )}

        {/* ── MAIN CONTENT CONTAINER ── */}
        <main
          className="page-body"
          style={{ maxWidth: 1480, width: '100%', margin: '0 auto', position: 'relative' }}
        >
          {/* Active Hub Context Banner + Bento 4 KPI Cards (Same clean rhythm as CustomerPortalPage) */}
          {activeHub && (
            <div className="lv-hub-banner lv-pane-in">
              <div style={{ display: 'flex', alignItems: 'center', gap: 14 }}>
                <div
                  style={{
                    width: 44,
                    height: 44,
                    borderRadius: 12,
                    background: 'rgba(16, 185, 129, 0.14)',
                    color: '#059669',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    flexShrink: 0
                  }}
                >
                  <Building2 size={22} />
                </div>
                <div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                    <h2>{activeHub.hubName}</h2>
                    <span
                      style={{
                        fontSize: '0.7rem',
                        fontWeight: 800,
                        padding: '2px 9px',
                        borderRadius: 999,
                        background: 'rgba(16, 185, 129, 0.14)',
                        color: '#059669'
                      }}
                    >
                      {activeHub.externalSystemName}
                    </span>
                  </div>
                  <div style={{ fontSize: '0.78rem', color: textMuted, marginTop: 3 }}>
                    {activeHub.address} • Tọa độ tâm: ({activeHub.centerLat.toFixed(4)},{' '}
                    {activeHub.centerLng.toFixed(4)}) • Bán kính phủ:{' '}
                    <strong>{activeHub.coverageRadiusKm} km</strong>
                  </div>
                </div>
              </div>

              {activeContainer && (
                <div
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: 12,
                    padding: '8px 14px',
                    borderRadius: 12,
                    background: subtleBg,
                    border: cardBorder
                  }}
                >
                  <div>
                    <div style={{ fontSize: '0.7rem', color: textMuted, fontWeight: 700 }}>
                      CONTAINER ĐANG CẬP TRỤ SỞ
                    </div>
                    <div style={{ fontSize: '0.84rem', fontWeight: 800 }}>
                      {activeContainer.containerCode} • {activeContainer.dockGate}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => openDriverChat(activeContainer)}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 6,
                      padding: '7px 12px',
                      borderRadius: 9,
                      border: '1px solid rgba(16, 185, 129, 0.35)',
                      background: 'rgba(16, 185, 129, 0.12)',
                      color: '#059669',
                      fontSize: '0.75rem',
                      fontWeight: 800,
                      cursor: 'pointer'
                    }}
                  >
                    <MessageSquare size={13} />
                    Chat Tài xế ({activeContainer.driverName})
                    {getUnreadCountForViewer(
                      chatThreadsMap,
                      activeContainer.containerCode,
                      'CUSTOMER'
                    ) > 0 && (
                      <span
                        style={{
                          padding: '1px 6px',
                          borderRadius: 999,
                          background: '#ef4444',
                          color: '#fff',
                          fontSize: 10
                        }}
                      >
                        {getUnreadCountForViewer(
                          chatThreadsMap,
                          activeContainer.containerCode,
                          'CUSTOMER'
                        )}
                      </span>
                    )}
                  </button>
                </div>
              )}
            </div>
          )}

          {/* Hub Isolation Policy + Today Delivery Scope Quick Bar */}
          {activeHub && activePolicy && (
            <div
              data-testid="hub-scope-policy-bar"
              style={{
                background: isDark ? 'rgba(6, 78, 59, 0.22)' : 'rgba(16, 185, 129, 0.06)',
                border: '1px solid rgba(16, 185, 129, 0.28)',
                borderRadius: 14,
                padding: '12px 18px',
                marginBottom: 18,
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: 12
              }}
            >
              <div
                style={{
                  display: 'flex',
                  flexDirection: 'column',
                  gap: 3,
                  minWidth: 0,
                  flex: '1 1 420px'
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                  <span
                    style={{
                      fontSize: '0.7rem',
                      fontWeight: 800,
                      color: '#059669',
                      textTransform: 'uppercase'
                    }}
                  >
                    {strictHubIsolationEnforced
                      ? '🔒 CÔ LẬP DỮ LIỆU TRỤ SỞ'
                      : '📋 PHẠM VI & CHÍNH SÁCH SHIPPER'}{' '}
                    • {activePolicy.policyCode}
                  </span>
                  {activeShipperProfile?.assignedCodeRangeFrom && (
                    <span
                      style={{
                        fontSize: '0.7rem',
                        fontWeight: 800,
                        padding: '2px 8px',
                        borderRadius: 999,
                        background: 'rgba(2, 132, 199, 0.14)',
                        color: '#0284c7'
                      }}
                    >
                      Dải mã hôm nay: {activeShipperProfile.assignedCodeRangeFrom} →{' '}
                      {activeShipperProfile.assignedCodeRangeTo ||
                        activeShipperProfile.assignedCodeRangeFrom}
                    </span>
                  )}
                </div>
                <div style={{ fontSize: '0.8rem', fontWeight: 700, color: textPrimary }}>
                  Phạm vi giao hôm nay:{' '}
                  {activeShipperProfile?.todayDeliveryScope || activeHub.districtZone}
                </div>
                <div style={{ fontSize: '0.74rem', color: textMuted }}>
                  {activePolicy.photoPodRule}
                </div>
              </div>

              <button
                type="button"
                data-testid="btn-open-policy-tab"
                onClick={() => setActiveTab('policy')}
                style={{
                  padding: '8px 13px',
                  borderRadius: 10,
                  border: '1px solid rgba(5, 150, 105, 0.4)',
                  background: cardBg,
                  color: '#059669',
                  fontSize: '0.76rem',
                  fontWeight: 800,
                  cursor: 'pointer',
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 6,
                  flexShrink: 0
                }}
              >
                <ClipboardList size={14} /> Chính sách & Giao dải mã (
                {rangeAssignments.filter((r) => r.hubCode === activeHub.hubCode).length})
              </button>
            </div>
          )}

          {!demoIdentity && (
            <section aria-label="Phân trang dữ liệu hub" style={{ marginBottom: 16 }}>
              <p>
                Mỗi danh sách hiển thị tối đa 20 dòng. Tổng KPI lấy từ toàn bộ phạm vi được phép
                xem; lộ trình và thao tác hàng loạt chỉ áp dụng các kiện đang hiển thị.
              </p>
              {Object.entries({
                manifestItems: 'kiện hàng',
                hubShippers: 'shipper',
                rangeAssignments: 'phân công',
                shiftSettlements: 'đối soát',
                codRemittances: 'biên nhận COD',
                incomingHandovers: 'hàng sắp đến'
              }).map(
                ([name, label]) =>
                  pageMetadata[name] && (
                    <Pagination
                      key={name}
                      label={label}
                      pagination={pageMetadata[name]}
                      page={hubPages[name + 'Page'] || 0}
                      size={20}
                      setPage={(page) =>
                        setPageSelection({
                          scope: scopeKey,
                          pages: { ...hubPages, [name + 'Page']: page }
                        })
                      }
                    />
                  )
              )}
            </section>
          )}

          {/* 4 Bento KPI Cards */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
              gap: 14,
              marginBottom: 20
            }}
          >
            {[
              {
                label: 'Tổng kiện hàng từ Container',
                value: kpiStats.totalItems,
                sub: `Thuộc ${activeHub?.hubCode || 'Trụ sở'}`,
                color: '#0284c7',
                icon: Box
              },
              {
                label: 'Đã gửi dữ liệu sang Trụ sở',
                value: kpiStats.totalItems - kpiStats.inContainerCount,
                sub: `${kpiStats.inContainerCount} kiện còn chờ đồng bộ`,
                color: '#d97706',
                icon: Cpu
              },
              {
                label: 'Đã chia cho Shipper gần nhất',
                value: kpiStats.assignedOrOutCount,
                sub: `${hubShippers.length} Shipper chốt trực tại các phân khu`,
                color: '#7c3aed',
                icon: Compass
              },
              {
                label: 'Shipper đã giao hoàn tất (POD)',
                value: kpiStats.deliveredCount,
                sub: 'Đồng bộ hoàn tất về Container CCADRO',
                color: '#059669',
                icon: PackageCheck
              }
            ].map((item) => {
              const Icon = item.icon;
              return (
                <div
                  key={item.label}
                  style={{
                    background: cardBg,
                    border: cardBorder,
                    borderRadius: 15,
                    padding: '16px 18px',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    boxShadow: isDark
                      ? '0 6px 20px rgba(0,0,0,0.22)'
                      : '0 2px 8px rgba(15, 23, 42, 0.03)'
                  }}
                >
                  <div>
                    <div style={{ fontSize: '0.76rem', color: textMuted, fontWeight: 700 }}>
                      {item.label}
                    </div>
                    <div
                      style={{
                        fontSize: '1.65rem',
                        fontWeight: 800,
                        color: item.color,
                        marginTop: 4,
                        lineHeight: 1.1
                      }}
                    >
                      {item.value}
                    </div>
                    <div style={{ fontSize: '0.72rem', color: textMuted, marginTop: 4 }}>
                      {item.sub}
                    </div>
                  </div>
                  <div
                    style={{
                      width: 42,
                      height: 42,
                      borderRadius: 12,
                      background: `${item.color}18`,
                      color: item.color,
                      display: 'flex',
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
              TAB 1: ĐIỀU PHỐI HÀNG THEO VỊ TRÍ (DEFAULT)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'dispatch' && (
            <ShipperPortalDispatchPanel
              demoIdentity={demoIdentity}
              isHubShipper={isHubShipper}
              selectedShipperFilter={selectedShipperFilter}
              remoteSummary={remoteSummary}
              activeHub={activeHub}
              activeShipperProfile={activeShipperProfile}
              shippers={shippers}
              hubShippers={hubShippers}
              cockpitRouteItems={cockpitRouteItems}
              canUpdateDeliveryPod={canUpdateDeliveryPod}
              isReadOnlyAuditor={isReadOnlyAuditor}
              isDark={isDark}
              handleChangeShiftStatus={handleChangeShiftStatus}
              handleBatchPickupScan={handleBatchPickupScan}
              handleScanSingleCode={handleScanSingleCode}
              handleUpdateItemStatus={handleUpdateItemStatus}
              handleCheckInStopArrival={handleCheckInStopArrival}
              setPhotoPodModalItem={setPhotoPodModalItem}
              handleReportNdrException={handleReportNdrException}
              handleRetryNdrDelivery={handleRetryNdrDelivery}
              handleLogCall={handleLogCall}
              handleScanHubReturn={handleScanHubReturn}
              handleCheckInShift={handleCheckInShift}
              handleEndShift={handleEndShift}
              cardBg={cardBg}
              cardBorder={cardBorder}
              setSelectedShipperFilter={setSelectedShipperFilter}
              subtleBg={subtleBg}
              manifestItems={manifestItems}
              textPrimary={textPrimary}
              textMuted={textMuted}
              selectShipperTab={selectShipperTab}
              setDispatchStatusFilter={setDispatchStatusFilter}
              dispatchStatusFilter={dispatchStatusFilter}
              searchQuery={searchQuery}
              setSearchQuery={setSearchQuery}
              activeOrDeletedManifestItems={activeOrDeletedManifestItems}
              enrichedManifestItems={enrichedManifestItems}
              showDeletedManifest={showDeletedManifest}
              setShowDeletedManifest={setShowDeletedManifest}
              deletedManifestCount={deletedManifestCount}
              handleRestoreManifestItem={handleRestoreManifestItem}
              handleSoftDeleteManifestItem={handleSoftDeleteManifestItem}
              handleManualAssignShipper={handleManualAssignShipper}
              canIngestAndDispatch={canIngestAndDispatch}
              handleIngestManifestToHub={handleIngestManifestToHub}
              setZoomedPhotoItem={setZoomedPhotoItem}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB: THU NHẬP, THƯỞNG SLA & ĐỐI SOÁT CHỨNG TỪ (CHUẨN GRABDRIVER / SPX)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'earnings' && (
            <>
              {!demoIdentity && (isHubManager || isAdminRole) && (
                <CodConfirmationPanel
                  paged
                  remittances={codRemittances}
                  items={manifestItems}
                  refresh={() => refreshHubEcosystem(true)}
                />
              )}
              {!demoIdentity && (
                <>
                  {!isHubShipper && (
                    <label>
                      Shipper đối soát{' '}
                      <select
                        value={selectedShipperFilter}
                        onChange={(event) => setSelectedShipperFilter(event.target.value)}
                      >
                        <option value="ALL">Chọn shipper</option>
                        {hubShippers.map((shipper) => (
                          <option key={shipper.shipperCode} value={shipper.shipperCode}>
                            {shipper.fullName} ({shipper.shipperCode})
                          </option>
                        ))}
                      </select>
                    </label>
                  )}
                  <HubFinancialLedger
                    shipper={
                      isHubShipper || selectedShipperFilter !== 'ALL' ? activeShipperProfile : null
                    }
                    settlements={shiftSettlements}
                    remittances={codRemittances}
                    onSettle={handleSettleShiftPod}
                    onRemit={handleRemitCodCash}
                    readOnly={isReadOnlyAuditor}
                  />
                </>
              )}
              {demoIdentity && (
                <ShipperEarningsAndSlaPanel
                  activeHub={activeHub}
                  activeShipper={activeShipperProfile}
                  hubShippers={hubShippers}
                  manifestItems={manifestItems}
                  shiftSettlements={shiftSettlements}
                  codRemittances={codRemittances}
                  isHubShipper={isHubShipper}
                  isReadOnlyAuditor={isReadOnlyAuditor}
                  isDark={isDark}
                  onSettleShiftPod={handleSettleShiftPod}
                  onRemitCodCash={handleRemitCodCash}
                />
              )}
            </>
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB: CHÍNH SÁCH TRỤ SỞ, PHẠM VI & GIAO NHIỆM VỤ THEO DẢI MÃ
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'policy' && (
            <HubShipperIsolationPanel
              activeHub={activeHub}
              policy={activePolicy}
              activeShipper={activeShipperProfile}
              hubShippers={hubShippers}
              manifestItems={manifestItems}
              rangeAssignments={rangeAssignments}
              strictHubIsolationEnforced={strictHubIsolationEnforced}
              currentUsername={user?.username || 'shipper'}
              canAssignCodeRange={canAssignCodeRange}
              isReadOnlyAuditor={isReadOnlyAuditor}
              isDark={isDark}
              onAssignCodeRange={handleAssignCodeRange}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB 2: HỒ SƠ CHI TIẾT & XÁC THỰC SHIPPER
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'shippers' && (
            <ShipperDossierPanel
              activeHub={activeHub}
              hubShippers={hubShippers}
              activeShipperProfile={activeShipperProfile}
              manifestItems={manifestItems}
              isHubShipper={isHubShipper}
              canVerifyKyc={canManageHubIam}
              isReadOnlyAuditor={isReadOnlyAuditor}
              isDark={isDark}
              onSaveProfile={handleUpdateShipperProfile}
              onVerifyKyc={handleVerifyShipperKyc}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB 3: CONTAINER CẬP BÃI & MANIFEST
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'containers' && (
            <ShipperPortalContainersPanel
              cardBg={cardBg}
              cardBorder={cardBorder}
              handovers={handovers}
              subtleBg={subtleBg}
              textMuted={textMuted}
              canIngestAndDispatch={canIngestAndDispatch}
              handleIngestManifestToHub={handleIngestManifestToHub}
              setSelectedHubCode={setSelectedHubCode}
              setActiveTab={setActiveTab}
              handleAutoDispatchByProximity={handleAutoDispatchByProximity}
              demoIdentity={demoIdentity}
              openDriverChat={openDriverChat}
              textPrimary={textPrimary}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB 4: MẠNG LƯỚI TRỤ SỞ KHU VỰC
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'hubs' && (
            <ShipperPortalHubsPanel
              cardBg={cardBg}
              cardBorder={cardBorder}
              hubs={hubs}
              subtleBg={subtleBg}
              selectedHubCode={selectedHubCode}
              textMuted={textMuted}
              setSelectedHubCode={setSelectedHubCode}
              setActiveTab={setActiveTab}
            />
          )}

          {/* ══════════════════════════════════════════════════════════════════
              TAB: KHO TÀI KHOẢN & BẢO MẬT IAM (hub_iam)
          ══════════════════════════════════════════════════════════════════ */}
          {activeTab === 'iam' && canManageHubIam && (
            <HubIamAccountsTab
              currentUser={user}
              accounts={accounts}
              hubAuthAuditLogs={hubAuthAuditLogs}
              activeHubCode={activeHub?.hubCode || selectedHubCode}
              availableHubs={hubs}
              hubShippers={hubShippers}
              isDark={isDark}
              onProvisionAccount={provisionHubAccount}
              onToggleStatus={toggleHubAccountStatus}
              onSoftDeleteAccount={demoIdentity ? adminDeleteAccount : api.softDeleteHubIamAccount}
              onRestoreAccount={demoIdentity ? adminRestoreAccount : api.restoreHubIamAccount}
            />
          )}
        </main>
      </div>

      {/* Container Driver Chat Modal */}
      {activeChatHandover && (
        <div
          style={{
            position: 'fixed',
            inset: 0,
            zIndex: 3150,
            background: 'rgba(2, 6, 23, 0.72)',
            backdropFilter: 'blur(6px)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: 18
          }}
        >
          <div
            style={{
              width: '100%',
              maxWidth: 480,
              borderRadius: 20,
              background: isDark ? '#0f172a' : '#fff',
              border: cardBorder,
              overflow: 'hidden',
              boxShadow: '0 24px 54px rgba(0,0,0,0.5)'
            }}
          >
            <div
              style={{
                padding: '14px 18px',
                background: 'linear-gradient(135deg, #10b981, #059669)',
                color: '#fff',
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center'
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <GrabDriverAvatar
                  driverCode={activeChatHandover.driverCode}
                  name={activeChatHandover.driverName}
                  size={36}
                />
                <div>
                  <div style={{ fontWeight: 800, fontSize: 14 }}>
                    {activeChatHandover.driverName} • {activeChatHandover.vehiclePlate}
                  </div>
                  <div style={{ fontSize: 11, opacity: 0.9 }}>
                    Container {activeChatHandover.containerCode} → {activeHub?.hubName}
                  </div>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setChatContainerCode(null)}
                style={{
                  background: 'rgba(255,255,255,0.2)',
                  border: 'none',
                  color: '#fff',
                  borderRadius: 8,
                  padding: '5px 10px',
                  fontSize: 12,
                  fontWeight: 800,
                  cursor: 'pointer'
                }}
              >
                Đóng
              </button>
            </div>

            <div
              ref={chatScrollRef}
              style={{
                height: 290,
                overflowY: 'auto',
                padding: 16,
                display: 'flex',
                flexDirection: 'column',
                gap: 10
              }}
            >
              {activeChatMessages.map((msg) => {
                const isMe = msg.senderRole === 'CUSTOMER';
                return (
                  <div
                    key={msg.id}
                    style={{
                      alignSelf: isMe ? 'flex-end' : 'flex-start',
                      maxWidth: '82%',
                      padding: '9px 13px',
                      borderRadius: 13,
                      background: isMe
                        ? 'linear-gradient(135deg, #10b981, #059669)'
                        : isDark
                          ? '#1e293b'
                          : '#f1f5f9',
                      color: isMe ? '#fff' : textPrimary,
                      fontSize: 12
                    }}
                  >
                    <div style={{ fontWeight: 700, fontSize: 10, opacity: 0.85, marginBottom: 3 }}>
                      {msg.senderName}
                    </div>
                    <div>{msg.text}</div>
                  </div>
                );
              })}
            </div>

            <form
              onSubmit={handleSendDriverChat}
              style={{
                padding: 12,
                borderTop: cardBorder,
                display: 'flex',
                gap: 8
              }}
            >
              <input
                type="text"
                value={chatDraft}
                onChange={(e) => setChatDraft(e.target.value)}
                placeholder="Nhắn tin cho tài xế Container về cổng tiếp nhận tại Trụ sở..."
                style={{
                  flex: 1,
                  padding: '9px 12px',
                  borderRadius: 10,
                  border: cardBorder,
                  background: subtleBg,
                  color: textPrimary,
                  fontSize: 12,
                  outline: 'none'
                }}
              />
              <button
                type="submit"
                style={{
                  padding: '9px 15px',
                  borderRadius: 10,
                  border: 'none',
                  background: '#10b981',
                  color: '#fff',
                  fontWeight: 800,
                  fontSize: 12,
                  cursor: 'pointer',
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 5
                }}
              >
                <Send size={13} /> Gửi
              </button>
            </form>
          </div>
        </div>
      )}

      {/* Photo Proof-of-Delivery Modal */}
      {photoPodModalItem && (
        <PhotoPodModal
          demoIdentity={demoIdentity}
          item={photoPodModalItem}
          policy={activePolicy}
          isDark={isDark}
          onClose={() => setPhotoPodModalItem(null)}
          onConfirmPod={handleConfirmPhotoPod}
        />
      )}

      {warehouseReceiptOpen && (
        <div className="wh-workspace wh-overlay">
          <section
            className="wh-dialog"
            role="dialog"
            aria-modal="true"
            aria-label="Nhận hàng thực tế"
          >
            <button onClick={() => setWarehouseReceiptOpen(false)} disabled={receiving}>
              Đóng
            </button>
            <ReceiptForm
              busy={receiving}
              onSubmit={async (code, body) => {
                setReceiving(true);
                try {
                  await api.warehouseMutation(
                    `containers/${encodeURIComponent(code)}/manifest-receipt`,
                    body
                  );
                  await refreshHubEcosystem(true);
                  setWarehouseReceiptOpen(false);
                  showToast('Đã nhận hàng thực tế tại hub. Có thể bắt đầu phân công.');
                } catch (error) {
                  showToast(error.message);
                } finally {
                  setReceiving(false);
                }
              }}
            />
          </section>
        </div>
      )}
      {/* Photo POD Zoom Lightbox */}
      {zoomedPhotoItem && (
        <div
          role="dialog"
          aria-modal="true"
          onClick={() => setZoomedPhotoItem(null)}
          style={{
            position: 'fixed',
            inset: 0,
            zIndex: 3350,
            background: 'rgba(2, 6, 23, 0.8)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: 24,
            cursor: 'pointer'
          }}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            style={{
              maxWidth: 680,
              width: '100%',
              background: cardBg,
              borderRadius: 16,
              overflow: 'hidden',
              border: cardBorder
            }}
          >
            <img
              src={zoomedPhotoItem.proofImageUrl}
              alt={`Ảnh POD ${zoomedPhotoItem.itemCode}`}
              style={{ width: '100%', maxHeight: 420, objectFit: 'contain', background: '#020617' }}
            />
            <div style={{ padding: 14, fontSize: '0.8rem' }}>
              <div style={{ fontWeight: 800, color: '#059669' }}>
                {zoomedPhotoItem.itemCode} • {zoomedPhotoItem.consigneeName}
              </div>
              <div style={{ color: textMuted, marginTop: 4 }}>
                {zoomedPhotoItem.proofImageCaption || zoomedPhotoItem.recipientPodName}
              </div>
            </div>
          </div>
        </div>
      )}

      <MessengerWorkspaceModal
        isOpen={messengerOpen}
        onClose={() => setMessengerOpen(false)}
        isDark={isDark}
      />

      <AccountSettingsModal isOpen={openSettings} onClose={() => setOpenSettings(false)} />
    </div>
  );
}
