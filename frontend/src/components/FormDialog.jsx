import { useState } from 'react';
import { Alert, Button, Col, Form, Modal, Row } from 'react-bootstrap';

/** Turns form text into the types the backend expects. An empty box becomes null. */
function toValue(field, raw) {
  if (field.type === 'checkbox') return Boolean(raw);
  if (raw === '' || raw === undefined || raw === null) return null;
  if (field.type === 'number' || field.numeric) return Number(raw);
  if (field.type === 'datetime-local') return new Date(raw).toISOString();
  return field.type === 'password' ? raw : String(raw).trim();
}

function FormBody({ fields, initial, action, onSubmit, onClose, children }) {
  const [values, setValues] = useState(() =>
    Object.fromEntries(fields.map((f) => [f.name, initial?.[f.name] ?? (f.type === 'checkbox' ? false : '')])));
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setErrors({});
    setMessage('');
    try {
      await onSubmit(Object.fromEntries(fields.map((f) => [f.name, toValue(f, values[f.name])])));
      onClose();
    } catch (e) {
      setErrors(e.fieldErrors || {});
      setMessage(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Form onSubmit={submit}>
      <Modal.Body>
        {children}
        <Row className="g-3">
          {fields.map((f) => {
            const common = {
              value: values[f.name],
              onChange: (e) => setValues({ ...values, [f.name]: f.type === 'checkbox' ? e.target.checked : e.target.value }),
              isInvalid: Boolean(errors[f.name]),
              required: f.required,
              disabled: f.disabled,
            };
            return (
              <Col sm={f.wide ? 12 : 6} key={f.name}>
                <Form.Group controlId={`field-${f.name}`}>
                  {f.type === 'checkbox' ? (
                    <Form.Check label={f.label} checked={values[f.name]} onChange={common.onChange} />
                  ) : (
                    <>
                      <Form.Label>{f.label}{f.unit && <span className="unit"> ({f.unit})</span>}</Form.Label>
                      {f.options ? (
                        <Form.Select {...common}>
                          <option value="">Choose…</option>
                          {f.options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
                        </Form.Select>
                      ) : (
                        <Form.Control {...common} type={f.type || 'text'} step={f.type === 'number' ? (f.step || 'any') : undefined}
                          min={f.min} max={f.max} maxLength={f.maxLength} autoComplete={f.autoComplete || 'off'} />
                      )}
                    </>
                  )}
                  {f.help && <Form.Text>{f.help}</Form.Text>}
                  <Form.Control.Feedback type="invalid">{errors[f.name]}</Form.Control.Feedback>
                </Form.Group>
              </Col>
            );
          })}
        </Row>
        {message && <Alert variant="danger" className="mt-3 mb-0">{message}</Alert>}
      </Modal.Body>
      <Modal.Footer>
        <Button variant="light" onClick={onClose}>Cancel</Button>
        <Button type="submit" disabled={busy}>{busy ? 'Saving…' : action}</Button>
      </Modal.Footer>
    </Form>
  );
}

/** A form in a pop-up. Pass a list of fields; the backend's field errors appear under each box. */
export default function FormDialog({ show, title, onClose, size, ...body }) {
  return (
    <Modal show={show} onHide={onClose} size={size} centered backdrop="static">
      <Modal.Header closeButton><Modal.Title as="h2">{title}</Modal.Title></Modal.Header>
      <FormBody onClose={onClose} {...body} />
    </Modal>
  );
}
