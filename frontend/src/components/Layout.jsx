import { Suspense, useEffect, useState } from 'react';
import { Dropdown, Spinner } from 'react-bootstrap';
import { NavLink, Outlet, useLocation } from 'react-router';
import ErrorBoundary from './ErrorBoundary.jsx';
import Icon from './Icon.jsx';
import ChatWidget from '../chatbot/ChatWidget.jsx';
import FormDialog from './FormDialog.jsx';
import { api } from '../services/api.js';
import { useAuth } from '../services/auth.jsx';
import { ROLE_NAMES } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

const MENU = [
  { to: '/', icon: 'dashboard', text: 'Dashboard' },
  { to: '/monitoring', icon: 'thermometer', text: 'Live monitoring' },
  { to: '/control', icon: 'snow', text: 'Temperature control' },
  { to: '/shipments', icon: 'box', text: 'Shipments' },
  { to: '/tracking', icon: 'map', text: 'GPS tracking' },
  { to: '/risk', icon: 'risk', text: 'Spoilage risk' },
  { to: '/alerts', icon: 'bell', text: 'Alerts' },
  { to: '/reports', icon: 'report', text: 'Reports' },
  { to: '/devices', icon: 'device', text: 'Devices' },
  { to: '/products', icon: 'tag', text: 'Product limits', admin: true },
  { to: '/users', icon: 'users', text: 'Users', admin: true },
  { to: '/chatbot', icon: 'chat', text: 'AI chatbot' },
];

const PASSWORD_FIELDS = [
  { name: 'currentPassword', label: 'Current password', type: 'password', autoComplete: 'current-password', required: true, wide: true },
  { name: 'newPassword', label: 'New password', type: 'password', autoComplete: 'new-password', required: true, wide: true, help: '8 to 72 characters' },
];

export default function Layout() {
  const { user, isAdmin, logout } = useAuth();
  const { pathname } = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const [changingPassword, setChangingPassword] = useState(false);
  const { data: alerts } = usePolling('/alerts?status=OPEN&limit=200', 5);
  const openAlerts = alerts?.length || 0;

  // On a phone, close the menu after choosing a page
  useEffect(() => setMenuOpen(false), [pathname]);

  return (
    <div className="app">
      <aside className={`sidebar ${menuOpen ? 'open' : ''}`}>
        <div className="brand"><Icon name="snow" size={24} />SmartCold</div>
        <nav aria-label="Main menu">
          {MENU.filter((item) => !item.admin || isAdmin).map((item) => (
            <NavLink key={item.to} to={item.to} end={item.to === '/'}>
              <Icon name={item.icon} />
              <span>{item.text}</span>
              {item.to === '/alerts' && openAlerts > 0 && (
                <span className="count" aria-label={`${openAlerts} open`}>{openAlerts}</span>
              )}
            </NavLink>
          ))}
        </nav>
      </aside>
      {menuOpen && <button type="button" className="backdrop" aria-label="Close menu" onClick={() => setMenuOpen(false)} />}

      <div className="main">
        <header className="topbar">
          <button type="button" className="menu-button" aria-label="Open menu" onClick={() => setMenuOpen(true)}>
            <Icon name="menu" />
          </button>
          <Dropdown align="end" className="ms-auto">
            <Dropdown.Toggle variant="link" className="account">
              <span className="avatar">{user.fullName.charAt(0).toUpperCase()}</span>
              <span className="account-text">
                <strong>{user.fullName}</strong>
                <small>{ROLE_NAMES[user.role]}</small>
              </span>
            </Dropdown.Toggle>
            <Dropdown.Menu>
              <Dropdown.Item onClick={() => setChangingPassword(true)}><Icon name="key" size={16} /> Change password</Dropdown.Item>
              <Dropdown.Item onClick={logout}><Icon name="logout" size={16} /> Log out</Dropdown.Item>
            </Dropdown.Menu>
          </Dropdown>
        </header>
        <main>
          {/* The key starts a fresh boundary for each page, so one broken page does not block the others */}
          <ErrorBoundary key={pathname}>
            <Suspense fallback={<div className="full-page"><Spinner /></div>}><Outlet /></Suspense>
          </ErrorBoundary>
        </main>
        {pathname !== '/chatbot' && <ChatWidget />}
      </div>

      <FormDialog show={changingPassword} title="Change password" action="Change password" fields={PASSWORD_FIELDS}
        onSubmit={(values) => api.put('/auth/password', values)} onClose={() => setChangingPassword(false)} />
    </div>
  );
}
