import { useState } from 'react';
import { Alert, Button, Form } from 'react-bootstrap';
import { Link } from 'react-router';
import AuthCard from '../components/AuthCard.jsx';
import { useAuth } from '../services/auth.jsx';

export default function Login() {
  const { login, notice } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError('');
    try {
      await login(email.trim(), password);
    } catch (e) {
      setError(e.message);
      setBusy(false);
    }
  }

  return (
    <AuthCard title="Log in">
      {(error || notice) && <Alert variant={error ? 'danger' : 'warning'}>{error || notice}</Alert>}
      <Form onSubmit={submit}>
        <Form.Group controlId="email" className="mb-3">
          <Form.Label>Email</Form.Label>
          <Form.Control type="email" autoComplete="username" required autoFocus value={email} onChange={(e) => setEmail(e.target.value)} />
        </Form.Group>
        <Form.Group controlId="password" className="mb-4">
          <Form.Label>Password</Form.Label>
          <Form.Control type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
        </Form.Group>
        <Button type="submit" className="w-100" disabled={busy}>{busy ? 'Logging in…' : 'Log in'}</Button>
      </Form>
      <p className="auth-link">No account yet? <Link to="/register">Register</Link></p>
    </AuthCard>
  );
}
