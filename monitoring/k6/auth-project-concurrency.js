import http from 'k6/http';
import { check } from 'k6';

// Focused load test for registration, login, and all project endpoints.
// Run: k6 run monitoring/k6/auth-project-concurrency.js
const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const LOGIN_EMAIL = __ENV.LOGIN_EMAIL || '';
const LOGIN_PASSWORD = __ENV.LOGIN_PASSWORD || '';
const TENANT_ID = __ENV.TENANT_ID || '1';

export const options = {
  scenarios: {
    auth_and_projects: {
      executor: 'constant-vus',
      vus: 50,
      duration: __ENV.DURATION || '1m',
    },
  },
};

function call(name, method, path, body, expected, token = '') {
  const response = http.request(method, `${BASE_URL}${path}`, body ? JSON.stringify(body) : null, {
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    tags: { name, endpoint: name },
    timeout: '15s',
  });
  check(response, { [`${name} status`]: (r) => expected.includes(r.status) });
  return response;
}

export default function () {
  const suffix = `${__VU}-${__ITER}-${Date.now()}`;
  const email = `k6-${suffix}@example.test`;
  const password = 'K6-Load-Test-Pass-2026!';

  // Unique users avoid duplicate-email conflicts and exercise successful writes.
  const registration = call('POST /api/auth/register', 'POST', '/api/auth/register', {
    email,
    password,
    organizationName: `k6-org-${suffix}`,
  }, [201]);

  // Login uses the configured stable account when provided, otherwise this
  // iteration's newly registered account.
  const login = call('POST /api/auth/login', 'POST', '/api/auth/login', {
    email: LOGIN_EMAIL || email,
    password: LOGIN_PASSWORD || password,
  }, [200]);
  const identityToken = login.status === 200
    ? login.json('accessToken')
    : registration.json('accessToken');

  const tenants = registration.json('tenants')
  const newlyCreated = tenants && tenants.length > 0 ? tenants[0]['tenantId'] : null;

  const selection = call('POST /api/auth/select-tenant', 'POST', '/api/auth/select-tenant', {
    tenantId: newlyCreated,
  }, [200], identityToken);
  const tenantToken = selection.json('accessToken');

  // Create a fresh project, exercise read/update, then archive it last.
  const create = call('POST /api/projects', 'POST', '/api/projects', {
    name: `k6-project-${suffix}`,
  }, [201], tenantToken);
  call('GET /api/projects', 'GET', '/api/projects', null, [200], tenantToken);

  if (create.status === 201) {
    const projectId = create.json('id');
    call('GET /api/projects/{projectId}', 'GET', `/api/projects/${projectId}`, null, [200], tenantToken);
    call('PUT /api/projects/{projectId}', 'PUT', `/api/projects/${projectId}`, {
      name: `k6-project-updated-${suffix}`,
    }, [200], tenantToken);
    call('DELETE /api/projects/{projectId}', 'DELETE', `/api/projects/${projectId}`, null, [204], tenantToken);
  }
}
