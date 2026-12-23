import Icon from './Icon.jsx';

/** The frame around the login and registration forms. */
export default function AuthCard({ title, children }) {
  return (
    <div className="auth-page">
      <div className="auth-card">
        <div className="brand"><Icon name="snow" size={28} />SmartCold</div>
        <h1>{title}</h1>
        {children}
      </div>
    </div>
  );
}
