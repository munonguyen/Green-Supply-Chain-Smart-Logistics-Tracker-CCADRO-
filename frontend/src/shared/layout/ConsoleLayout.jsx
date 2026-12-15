import { BRAND_NAME } from '@/config/brand';
import React from 'react';
import { useResponsiveSidebar } from '@/hooks/useResponsiveSidebar';
import { useLocation } from 'react-router-dom';
import Header from './Header';
import Sidebar from './Sidebar';

export function getConsolePageTitle(pathname) {
  const titles = {
    '/review': 'Kiểm duyệt & chất lượng',
    '/portal': 'Tổng quan vận hành',
    '/dashboard': 'Tổng quan vận hành',
    '/shipments': 'Vận đơn',
    '/shipments/new': 'Tạo vận đơn',
    '/warehouses': 'Kho & bàn giao',
    '/vehicle-fuels': 'Nhiên liệu & ước tính CO₂',
    '/containers': 'Container',
    '/container-inspections': 'Kiểm tra container',
    '/operations/planning': 'Lập kế hoạch tuyến',
    '/operations/dispatch': 'Điều phối chuyến',
    '/operations/tracking': 'Theo dõi hành trình',
    '/operations/carbon': 'Ước tính phát thải',
    '/analytics/benchmark': 'Đối chiếu phát thải',
    '/admin/users': 'Tài khoản & phân quyền',
    '/admin/data': 'Dữ liệu hệ thống',
    '/admin/drivers': 'Hồ sơ tài xế',
    '/admin/controllers': 'Hồ sơ kiểm soát',
    '/admin/staff': 'Nhân sự',
    '/admin/branches': 'Chi nhánh',
    '/admin/applications': 'Hồ sơ ứng tuyển',
    '/admin/companies': 'Doanh nghiệp',
    '/admin/observability': 'Tình trạng dịch vụ',
    '/governance': 'An toàn & sự cố'
  };
  if (titles[pathname]) return titles[pathname];
  if (pathname.startsWith('/planning/')) return 'Lập kế hoạch tuyến';
  if (pathname.startsWith('/dispatch/')) return 'Điều phối chuyến';
  if (pathname.startsWith('/trips/') && pathname.endsWith('/tracking')) return 'Theo dõi chuyến';
  if (pathname.startsWith('/trips/') && pathname.endsWith('/carbon'))
    return 'Ước tính CO₂ của chuyến';
  return `Điều hành ${BRAND_NAME}`;
}

export default function ConsoleLayout({ children }) {
  const [sidebarCollapsed, setSidebarCollapsed] = useResponsiveSidebar();
  const { pathname } = useLocation();
  const headerTitle = getConsolePageTitle(pathname);

  return (
    <div className="app-container lv-console">
      <Sidebar
        collapsed={sidebarCollapsed}
        onToggleCollapse={() => setSidebarCollapsed((v) => !v)}
      />
      {!sidebarCollapsed && (
        <button
          className="mobile-sidebar-backdrop"
          aria-label="Đóng menu"
          onClick={() => setSidebarCollapsed(true)}
        />
      )}
      <main className="main-content">
        <Header
          title={headerTitle}
          sidebarCollapsed={sidebarCollapsed}
          onToggleSidebar={() => setSidebarCollapsed((v) => !v)}
        />
        <div key={pathname} className="halvi-route-stage">
          {children}
        </div>
      </main>
    </div>
  );
}
