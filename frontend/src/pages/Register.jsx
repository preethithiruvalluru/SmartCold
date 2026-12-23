import { useState } from 'react';
import { Alert, Button, Form } from 'react-bootstrap';
import { Link } from 'react-router';
import AuthCard from '../components/AuthCard.jsx';
import { api } from '../services/api.js';

const FIELDS = [
  { name: 'fullName', label: 'Full name', type: 'text', autoComplete: 'name' },
  { name: 'email', label: 'Email', type: 'email', autoComplete: 'username' },
  { name: 'password', label: 'Password', type: 'password', autoComplete: 'new-password', help: '8 to 72 characters' },
  { name: 'repeat', label: 'Password again', type: 'password', autoComplete: 'new-password' },
];

export default function Register() {
  const [values, setValues] = useState({ fullName: '', email: '', password: '', repeat: '' });
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [done, setDone] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setErrors({});
    setError('');
    if (values.password !== values.repeat) {
      setErrors({ repeat: 'The two passwords are different' });
      return;
    }
    setBusy(true);
    try {
      const { fullName, email, password } = values;
      const result = await api.post('/auth/register', { fullName: fullName.trim(), email: email.trim(), password });
      setDone(result.message);
    } catch (e) {
      setErrors(e.fieldErrors || {});
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  if (done) {
    return (
      <AuthCard title="Account created">
        <Alert variant="success">{done}</Alert>
        <Link to="/login" className="btn btn-primary w-100">Go to login</Link>
      </AuthCard>
    );
  }

  return (
    <AuthCard title="Register">
      <p className="text-secondary">An Admin must approve your account before you can log in.</p>
      {error && <Alert variant="danger">{error}</Alert>}
      <Form onSubmit={submit}>
        {FIELDS.map((f) => (
          <Form.Group controlId={f.name} className="mb-3" key={f.name}>
            <Form.Label>{f.label}</Form.Label>
            <Form.Control type={f.type} autoComplete={f.autoComplete} required value={values[f.name]}
              isInvalid={Boolean(errors[f.name])} onChange={(e) => setValues({ ...values, [f.name]: e.target.value })} />
            {f.help && <Form.Text>{f.help}</Form.Text>}
            <Form.Control.Feedback type="invalid">{errors[f.name]}</Form.Control.Feedback>
          </Form.Group>
        ))}
        <Button type="submit" className="w-100 mt-2" disabled={busy}>{busy ? 'Sending…' : 'Register'}</Button>
      </Form>
      <p className="auth-link">Already registered? <Link to="/login">Log in</Link></p>
    </AuthCard>
  );
}
