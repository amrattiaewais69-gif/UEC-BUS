import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Bell, BookOpen, KeyRound, Languages, LogOut, Menu, UserRound } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { applyDocumentDirection, LANG_KEY } from '../i18n';
import { primaryRole, useAuth } from '../contexts/AuthContext';

interface TopbarProps {
  onMenuClick: () => void;
}

export function Topbar({ onMenuClick }: TopbarProps) {
  const { t, i18n } = useTranslation();
  const { user, logout } = useAuth();
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!menuOpen) return;
    const onClick = (event: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(event.target as Node)) {
        setMenuOpen(false);
      }
    };
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setMenuOpen(false);
    };
    document.addEventListener('mousedown', onClick);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onClick);
      document.removeEventListener('keydown', onKey);
    };
  }, [menuOpen]);

  const toggleLanguage = () => {
    const next = i18n.language === 'ar' ? 'en' : 'ar';
    void i18n.changeLanguage(next);
    applyDocumentDirection(next);
    try {
      localStorage.setItem(LANG_KEY, next);
    } catch {
      /* ignore */
    }
  };

  const initials = (user?.displayName ?? user?.email ?? '?')
    .split(/[\s.@_-]+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join('');

  return (
    <header className="sticky top-0 z-20 border-b-2 border-b-gold-500 bg-white/90 backdrop-blur">
      <div className="flex h-16 items-center justify-between gap-3 px-4 sm:px-6 lg:px-8">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={onMenuClick}
            className="rounded-lg p-2 text-gray-600 hover:bg-gray-100 lg:hidden"
            aria-label={t('common.openMenu')}
            aria-controls="app-sidebar"
          >
            <Menu className="h-5 w-5" aria-hidden="true" />
          </button>
          <div className="hidden sm:block">
            <p className="text-sm font-semibold text-primary-800">{t('common.appFullName')}</p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <a
            href="/help/index.html"
            target="_blank"
            rel="noopener noreferrer"
            className="rounded-lg p-2 text-gray-600 hover:bg-gray-100"
            aria-label={t('nav.userGuide')}
            title={t('nav.userGuide')}
          >
            <BookOpen className="h-5 w-5" aria-hidden="true" />
          </a>
          <Link
            to="/notifications"
            className="rounded-lg p-2 text-gray-600 hover:bg-gray-100"
            aria-label={t('nav.notifications')}
            title={t('nav.notifications')}
          >
            <Bell className="h-5 w-5" aria-hidden="true" />
          </Link>
          <button
            type="button"
            onClick={toggleLanguage}
            className="btn-secondary gap-1.5 px-3 py-1.5"
            aria-label={t('common.switchLanguage')}
            title={t('common.switchLanguage')}
          >
            <Languages className="h-4 w-4" aria-hidden="true" />
            <span className="text-xs font-semibold">{i18n.language === 'ar' ? 'EN' : 'AR'}</span>
          </button>

          <div className="relative" ref={menuRef}>
            <button
              type="button"
              onClick={() => setMenuOpen((open) => !open)}
              className="flex items-center gap-2 rounded-lg px-2 py-1.5 hover:bg-gray-100"
              aria-haspopup="menu"
              aria-expanded={menuOpen}
              aria-controls="user-menu"
            >
              <span className="flex h-8 w-8 items-center justify-center rounded-full bg-navy text-xs font-bold text-white">
                {initials || <UserRound className="h-4 w-4" aria-hidden="true" />}
              </span>
              <span className="hidden max-w-[160px] flex-col items-start text-start sm:flex">
                <span className="truncate text-sm font-medium text-gray-800">{user?.displayName}</span>
                <span className="truncate text-xs text-gray-400">{user ? primaryRole(user) : ''}</span>
              </span>
            </button>

            {menuOpen ? (
              <div
                id="user-menu"
                role="menu"
                className="absolute end-0 top-full mt-2 w-56 rounded-xl border border-gray-100 bg-white p-2 shadow-lg"
              >
                <div className="border-b border-gray-100 px-3 py-2">
                  <p className="truncate text-sm font-semibold text-gray-800">{user?.displayName}</p>
                  <p className="truncate text-xs text-gray-400">{user?.email}</p>
                </div>
                <Link
                  to="/"
                  onClick={() => setMenuOpen(false)}
                  role="menuitem"
                  className="mt-1 block rounded-lg px-3 py-2 text-sm text-gray-700 hover:bg-gray-50"
                >
                  {t('nav.home')}
                </Link>
                <Link
                  to="/account/password"
                  onClick={() => setMenuOpen(false)}
                  role="menuitem"
                  className="mt-1 flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-gray-700 hover:bg-gray-50"
                >
                  <KeyRound className="h-4 w-4" aria-hidden="true" />
                  {t('nav.changePassword')}
                </Link>
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => {
                    setMenuOpen(false);
                    void logout();
                  }}
                  className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-sm text-red-600 hover:bg-red-50"
                >
                  <LogOut className="h-4 w-4" aria-hidden="true" />
                  {t('common.logout')}
                </button>
              </div>
            ) : null}
          </div>
        </div>
      </div>
    </header>
  );
}

export default Topbar;
