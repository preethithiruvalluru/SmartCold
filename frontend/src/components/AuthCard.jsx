import { Alert, Spinner } from 'react-bootstrap';
import Icon from './Icon.jsx';
import { useServerReady } from '../services/useServerReady.js';

/** The frame around the login and registration forms. */
export default function AuthCard({ title, children }) {
  const serverReady = useServerReady();
  return (
    <div className="auth-page">
      <div className="auth-card">
        <div className="brand"><Icon name="snow" size={28} />SmartCold</div>
        <h1>{title}</h1>
        {!serverReady && (
          <Alert variant="info">
            <Spinner size="sm" className="me-2" />
            The server is starting. After a quiet time this can take a few minutes. This message disappears when it is ready.
          </Alert>
        )}
        {children}
      </div>
    </div>
  );
}
