import { lazy } from 'react';
import { Spinner } from 'react-bootstrap';
import { Navigate, Route, Routes } from 'react-router';
import { ChatProvider } from './chatbot/chat.jsx';
import Layout from './components/Layout.jsx';
import Login from './pages/Login.jsx';
import Register from './pages/Register.jsx';
import { useAuth } from './services/auth.jsx';

// lazy = the browser downloads a page's code only when somebody opens that page
const Dashboard = lazy(() => import('./pages/Dashboard.jsx'));
const LiveMonitoring = lazy(() => import('./pages/LiveMonitoring.jsx'));
const TemperatureControl = lazy(() => import('./pages/TemperatureControl.jsx'));
const Shipments = lazy(() => import('./pages/Shipments.jsx'));
const GpsTracking = lazy(() => import('./pages/GpsTracking.jsx'));
const SpoilageRisk = lazy(() => import('./pages/SpoilageRisk.jsx'));
const Alerts = lazy(() => import('./pages/Alerts.jsx'));
const Reports = lazy(() => import('./pages/Reports.jsx'));
const Devices = lazy(() => import('./pages/Devices.jsx'));
const Products = lazy(() => import('./pages/Products.jsx'));
const Users = lazy(() => import('./pages/Users.jsx'));
const Chatbot = lazy(() => import('./pages/Chatbot.jsx'));

export default function App() {
  const { user, checking, isAdmin } = useAuth();

  if (checking) return <div className="full-page"><Spinner /></div>;

  if (!user) {
    return (
      <Routes>
        <Route path="/register" element={<Register />} />
        <Route path="*" element={<Login />} />
      </Routes>
    );
  }

  return (
    <Routes>
      <Route element={<ChatProvider><Layout /></ChatProvider>}>
        <Route index element={<Dashboard />} />
        <Route path="monitoring" element={<LiveMonitoring />} />
        <Route path="control" element={<TemperatureControl />} />
        <Route path="shipments" element={<Shipments />} />
        <Route path="tracking" element={<GpsTracking />} />
        <Route path="risk" element={<SpoilageRisk />} />
        <Route path="alerts" element={<Alerts />} />
        <Route path="reports" element={<Reports />} />
        <Route path="devices" element={<Devices />} />
        <Route path="chatbot" element={<Chatbot />} />
        {/* Hiding a page is only for convenience. The backend checks the role on every request. */}
        {isAdmin && <Route path="products" element={<Products />} />}
        {isAdmin && <Route path="users" element={<Users />} />}
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  );
}
