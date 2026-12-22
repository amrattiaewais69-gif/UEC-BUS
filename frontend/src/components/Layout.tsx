import { useEffect, useState } from 'react';
import { Outlet, useLocation } from 'react-router-dom';
import Sidebar from './Sidebar';
import Topbar from './Topbar';

export function Layout() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const location = useLocation();

  useEffect(() => {
    setMobileOpen(false);
  }, [location.pathname]);

  return (
    <div className="min-h-screen bg-gray-50">
      <Sidebar open={mobileOpen} onNavigate={() => setMobileOpen(false)} />
      <div className="flex min-h-screen flex-col lg:ps-64">
        <Topbar onMenuClick={() => setMobileOpen((open) => !open)} />
        <main id="main-content" className="flex-1 px-4 py-6 sm:px-6 lg:px-8">
          <Outlet />
        </main>
        <footer className="border-t border-gray-100 bg-white px-4 py-4 text-center text-xs text-gray-400 sm:px-6 lg:px-8">
          © {new Date().getFullYear()} UTMS
        </footer>
      </div>
    </div>
  );
}

export default Layout;
