// Every request to the Spring Boot backend goes through this file.

const TOKEN_KEY = 'smartcold.token';

// Where the backend is. Online: the setting VITE_API_URL, for example https://my-backend.onrender.com
// Empty: the same address as the website. Then the dev server or Caddy passes /api on to the backend.
const SERVER = (import.meta.env.VITE_API_URL || '').trim().replace(/\/+$/, '').replace(/\/api$/, '');

// sessionStorage keeps the login while this tab is open and forgets it when the tab closes.
export const getToken = () => sessionStorage.getItem(TOKEN_KEY);
export const setToken = (token) =>
  token ? sessionStorage.setItem(TOKEN_KEY, token) : sessionStorage.removeItem(TOKEN_KEY);

export class ApiError extends Error {
  constructor(status, message, fieldErrors = {}) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors;
    this.unreachable = false;
  }
}

/** The answer did not come from our backend, or there was no answer at all. */
function unreachable(status = 0) {
  let message = 'The SmartCold server does not answer. After a quiet time it needs a few minutes to start. Please try again soon.';
  if (import.meta.env.DEV) message = 'Cannot reach the backend. Check that run_backend.cmd is running.';
  if (navigator.onLine === false) message = 'You have no internet connection.';
  const error = new ApiError(status, message);
  error.unreachable = true;
  return error;
}

async function request(path, { method = 'GET', body, signal } = {}) {
  const token = getToken();
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';

  let response;
  try {
    response = await fetch(`${SERVER}/api${path}`, {
      method, headers, signal, body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch (error) {
    if (error.name === 'AbortError') throw error;
    throw unreachable();
  }
  if (response.ok) return response;

  let details = null;
  try {
    details = await response.json();
  } catch {
    // Not JSON: the answer did not come from our backend
  }
  if (response.status === 401 && token) {
    setToken(null);
    window.dispatchEvent(new Event('smartcold:logged-out'));
  }
  if (!details) throw unreachable(response.status);
  throw new ApiError(response.status, details.message || 'Request failed', details.fieldErrors);
}

async function json(path, options) {
  const response = await request(path, options);
  const text = await response.text();
  return text ? JSON.parse(text) : null;
}

export const api = {
  get: (path, signal) => json(path, { signal }),
  post: (path, body) => json(path, { method: 'POST', body }),
  put: (path, body) => json(path, { method: 'PUT', body }),
  delete: (path) => json(path, { method: 'DELETE' }),

  /** Downloads a file. A plain link cannot be used because it would not carry the login token. */
  async download(path, fileName) {
    const blob = await (await request(path)).blob();
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = fileName;
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
  },
};

/** Builds "?a=1&b=2" and leaves out empty values. */
export function query(values) {
  const used = Object.entries(values).filter(([, v]) => v !== undefined && v !== null && v !== '');
  return used.length ? `?${new URLSearchParams(used)}` : '';
}
