import { isDrawerViewport } from '@/hooks/useResponsiveSidebar';
import React from 'react';
import { NavLink, useNavigate } from 'react-router-dom';
import {
  Building2,
  Database,
  ClipboardCheck,
  Fuel,
  Home,
  LayoutDashboard,
  MapPin,
  Package,
  Route,
  Navigation,
  Leaf,
  BarChart3,
  PlusCircle,
  ShieldCheck,
  Lock,
  Radio,
  Truck,
  UserCheck,
  PanelLeftClose,
  PanelLeftOpen
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import CcadroLogo from '../components/ui/CcadroLogo';
import SidebarAccountCard from '../components/account/SidebarAccountCard';

export default function Sidebar({ collapsed = false, onToggleCollapse }) {
  const navigate = useNavigate();
  const { user, logout } = useAuth();

  const handleLogoutClick = async () => {
    const outcome = await logout();
      if (outcome?.success === false) return;
    navigate('/login');
  };

  return (
    <aside className={`sidebar ${collapsed ? 'collapsed' : ''}`}>
      {/* Brand Header */}
      <div
        className="sidebar-header"
        style={{ justifyContent: collapsed ? 'center' : 'space-between' }}
      >
        <CcadroLogo size={40} showText={!collapsed} subtitle="Điều hành nội bộ" />
        {onToggleCollapse && !collapsed && (
          <button
            type="button"
            onClick={onToggleCollapse}
            title="Thu gọn thanh bên"
            style={{
              background: 'rgba(148, 163, 184, 0.1)',
              border: '1px solid var(--border-color)',
              color: 'var(--text-muted)',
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

      {collapsed && onToggleCollapse && (
        <div style={{ display: 'flex', justifyContent: 'center', padding: '8px 0 2px' }}>
          <button
            type="button"
            onClick={onToggleCollapse}
            title="Mở rộng thanh bên"
            style={{
              background: 'rgba(16, 185, 129, 0.12)',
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

      {/* Navigation Groups (RBAC filtered cleanly by role) */}
      <nav
        className="sidebar-nav"
        onClick={(e) => {
          if (
            isDrawerViewport() &&
            e.target?.closest?.('a.nav-link') &&
            onToggleCollapse &&
            !collapsed
          ) {
            onToggleCollapse();
          }
        }}
      >
        {user?.role === 'REVIEWER' && <div className="sidebar-section-title">Kiểm duyệt</div>}
        {['ADMIN', 'REVIEWER'].includes(user?.role) && (
          <NavLink
            to="/review"
            title="Kiểm duyệt & chất lượng"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
          >
            <ClipboardCheck size={17} />
            <span>Kiểm duyệt & chất lượng</span>
          </NavLink>
        )}
        {user?.role !== 'REVIEWER' && (
          <>
            {/* SECTION 1: OPERATIONS */}
            <div className="sidebar-section-title">Vận hành đội xe</div>

            {user?.role === 'ADMIN' && (
              <NavLink
                to="/admin/observability"
                title="Quan sát hệ thống"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Radio size={17} />
                <span>Quan sát hệ thống</span>
              </NavLink>
            )}
            <NavLink
              to="/"
              title="Trang chủ"
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              end
            >
              <Home size={17} />
              <span>Trang chủ</span>
            </NavLink>

            {['ADMIN', 'OPERATOR', 'DISPATCHER', 'SAFETY_MANAGER', 'ESG_AUDITOR'].includes(
              user?.role
            ) && (
              <NavLink
                to="/portal"
                title="Tổng quan"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                end
              >
                <LayoutDashboard size={17} />
                <span>Tổng quan</span>
              </NavLink>
            )}

            {['ADMIN', 'OPERATOR', 'DISPATCHER', 'ESG_AUDITOR'].includes(user?.role) && (
              <NavLink
                to="/shipments"
                title="Vận đơn"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                end
              >
                <Package size={17} />
                <span>Vận đơn</span>
              </NavLink>
            )}

            {['ADMIN', 'OPERATOR', 'DISPATCHER', 'CUSTOMER'].includes(user?.role) && (
              <NavLink
                to="/warehouses"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Building2 size={17} />
                <span>Kho & bàn giao</span>
              </NavLink>
            )}
            {['ADMIN', 'OPERATOR', 'DISPATCHER', 'SAFETY_MANAGER'].includes(user?.role) && (
              <NavLink
                to="/containers"
                title="Quản lý Container"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Truck size={17} />
                <span>Quản lý Container</span>
              </NavLink>
            )}

            {['ADMIN', 'OPERATOR', 'DISPATCHER', 'SAFETY_MANAGER'].includes(user?.role) && (
              <NavLink
                to="/container-inspections"
                title="Kiểm tra Container"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <ClipboardCheck size={17} />
                <span>Kiểm tra Container</span>
              </NavLink>
            )}

            {['ADMIN', 'OPERATOR', 'DISPATCHER'].includes(user?.role) && (
              <NavLink
                to="/shipments/new"
                title="Tạo vận đơn"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <PlusCircle size={17} />
                <span>Tạo vận đơn</span>
              </NavLink>
            )}

            {['ADMIN', 'OPERATOR', 'DISPATCHER'].includes(user?.role) && (
              <NavLink
                to="/operations/dispatch"
                title="Điều phối chuyến"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Navigation size={17} />
                <span>Điều phối chuyến</span>
              </NavLink>
            )}

            {['ADMIN', 'OPERATOR', 'DISPATCHER', 'SAFETY_MANAGER', 'ESG_AUDITOR'].includes(
              user?.role
            ) && (
              <NavLink
                to="/operations/tracking"
                title="Theo dõi hành trình"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                end
              >
                <Radio size={17} />
                <span>Theo dõi hành trình</span>
              </NavLink>
            )}

            {user?.role === 'DRIVER' && (
              <NavLink
                to="/driver"
                title="Khoang Lái Tài Xế (Driver)"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Truck size={17} />
                <span>Khoang Lái Tài Xế (Driver)</span>
              </NavLink>
            )}

            {/* SECTION 2: GREEN INTELLIGENCE */}
            {['ADMIN', 'OPERATOR', 'DISPATCHER', 'SAFETY_MANAGER', 'ESG_AUDITOR'].includes(
              user?.role
            ) && <div className="sidebar-section-title">Lộ trình & phát thải</div>}

            {['ADMIN', 'OPERATOR', 'DISPATCHER'].includes(user?.role) && (
              <NavLink
                to="/operations/planning"
                title="Lập kế hoạch tuyến"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Route size={17} />
                <span>Lập kế hoạch tuyến</span>
              </NavLink>
            )}

            {['ADMIN', 'OPERATOR', 'DISPATCHER', 'ESG_AUDITOR'].includes(user?.role) && (
              <NavLink
                to="/operations/carbon"
                title="Ước tính phát thải"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Leaf size={17} />
                <span>Ước tính phát thải</span>
              </NavLink>
            )}

            {['ADMIN', 'OPERATOR', 'DISPATCHER', 'ESG_AUDITOR'].includes(user?.role) && (
              <NavLink
                to="/analytics/benchmark"
                title="Đối chiếu phát thải"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <BarChart3 size={17} />
                <span>Đối chiếu phát thải</span>
              </NavLink>
            )}

            {['ADMIN', 'OPERATOR', 'DISPATCHER', 'SAFETY_MANAGER', 'ESG_AUDITOR'].includes(
              user?.role
            ) && (
              <NavLink
                to="/vehicle-fuels"
                title="Nhiên Liệu & CO₂ Đội Xe"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Fuel size={17} />
                <span>Nhiên Liệu &amp; CO₂ Xe</span>
              </NavLink>
            )}

            {/* SECTION 3: GOVERNANCE & SECURITY */}
            {[
              'ADMIN',
              'SAFETY_MANAGER',
              'CUSTOMER',
              'HUB_MANAGER',
              'HUB_SHIPPER',
              'HUB_AUDITOR',
              'SHIPPER'
            ].includes(user?.role) && (
              <div className="sidebar-section-title">Quản Trị Tổ Chức &amp; An Toàn</div>
            )}

            {user?.role === 'ADMIN' && (
              <>
                <NavLink
                  to="/admin/data"
                  title="Kiểm kê dữ liệu và nguồn hệ thống (/admin/data)"
                  className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                >
                  <Database size={17} />
                  <span>Dữ liệu hệ thống</span>
                </NavLink>

                <NavLink
                  to="/admin/users"
                  title="Quản Lý Tài Khoản IAM (/admin/users)"
                  className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                >
                  <UserCheck size={17} />
                  <span>Tài Khoản &amp; IAM</span>
                </NavLink>

                <NavLink
                  to="/admin/drivers"
                  title="Danh Sách Nhân Viên Lái Xe & Kiểm Duyệt (/admin/drivers)"
                  className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                >
                  <Truck size={17} />
                  <span>Nhân Viên Lái Xe</span>
                </NavLink>

                <NavLink
                  to="/admin/controllers"
                  title="Danh Sách Nhân Viên Kiểm Soát & Audit (/admin/controllers)"
                  className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                >
                  <ClipboardCheck size={17} />
                  <span>Nhân Viên Kiểm Soát</span>
                </NavLink>

                <NavLink
                  to="/admin/staff"
                  title="Quản Lý Nhân Viên Theo Từng Vai Trò (/admin/staff)"
                  className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                >
                  <Lock size={17} />
                  <span>Nhân Viên Theo Vai Trò</span>
                </NavLink>

                <NavLink
                  to="/admin/branches"
                  title="Quản Lý Chi Nhánh & Văn Phòng (/admin/branches)"
                  className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                >
                  <MapPin size={17} />
                  <span>Chi Nhánh &amp; Hub</span>
                </NavLink>

                <NavLink
                  to="/admin/applications"
                  title="Đơn Xin Việc & Tuyển Dụng (/admin/applications)"
                  className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                >
                  <ShieldCheck size={17} />
                  <span>Đơn Xin Việc &amp; Tuyển Dụng</span>
                </NavLink>

                <NavLink
                  to="/admin/companies"
                  title="Quản Lý Công Ty & Đối Tác B2B (/admin/companies)"
                  className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                >
                  <Building2 size={17} />
                  <span>Công Ty &amp; Đối Tác B2B</span>
                </NavLink>
              </>
            )}

            {['ADMIN', 'OPERATOR', 'SAFETY_MANAGER'].includes(user?.role) && (
              <NavLink
                to="/governance"
                title="Quản Trị IAM & An Toàn Đội Xe (/governance)"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <ShieldCheck size={17} />
                <span>An toàn &amp; Sự cố</span>
              </NavLink>
            )}

            {user?.role === 'CUSTOMER' && (
              <NavLink
                to="/customer"
                title="Cổng Khách Hàng B2B"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Building2 size={17} />
                <span>Cổng Khách Hàng B2B</span>
              </NavLink>
            )}

            {['HUB_MANAGER', 'HUB_SHIPPER', 'HUB_AUDITOR', 'SHIPPER'].includes(user?.role) && (
              <NavLink
                to="/shipper"
                title="Cổng Shipper Đích (3PL)"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Package size={17} />
                <span>Cổng Shipper Đích (3PL)</span>
              </NavLink>
            )}
          </>
        )}
      </nav>

      {/* Sidebar Footer Account Info Card with Settings */}
      <SidebarAccountCard collapsed={collapsed} onAfterLogout={handleLogoutClick} />
    </aside>
  );
}
