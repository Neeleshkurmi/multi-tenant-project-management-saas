import http from 'k6/http';
import { check } from 'k6';

// Run: k6 run monitoring/k6/all-endpoints.js
// Set BASE_URL, IDENTITY_TOKEN, TENANT_ID, LOGIN_EMAIL, and LOGIN_PASSWORD.
const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const IDENTITY_TOKEN = __ENV.IDENTITY_TOKEN || '';
const TENANT_ID = __ENV.TENANT_ID || '1';
const LOGIN_EMAIL = __ENV.LOGIN_EMAIL || '';
const LOGIN_PASSWORD = __ENV.LOGIN_PASSWORD || '';

export const options = {
  scenarios: {
    all_api_endpoints: {
      executor: 'constant-vus',
      vus: 10,
      duration: __ENV.DURATION || '2m',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.10'],
  },
};

const headers = (token = '') => ({
  'Content-Type': 'application/json',
  ...(token ? { Authorization: `Bearer ${token}` } : {}),
});

function request(name, method, path, body, expected, token) {
  const response = http.request(method, `${BASE_URL}${path}`, body ? JSON.stringify(body) : null, {
    headers: headers(token),
    tags: { name, method, endpoint: path.replace(/\/(\d+)(?=\/|$)/g, '/:id') },
    timeout: '15s',
  });
  console.log(`${name} -> HTTP ${response.status}`);
  check(response, { [`${name}: expected status`]: (r) => expected.includes(r.status) });
  return response;
}

export default function () {
  const unique = `${__VU}-${__ITER}-${Date.now()}`;
  const email = `k6-${unique}@example.test`;
  const password = 'K6-Load-Test-Pass-2026!';

  // Public authentication endpoints.

  let identityToken = '';
  const registration = request('POST /api/auth/register', 'POST', '/api/auth/register', {
    email, password, organizationName: `k6-${unique}`,
  }, [201, 400, 409]);
  const login = request('POST /api/auth/login', 'POST', '/api/auth/login', {
    email: LOGIN_EMAIL || email,
    password: LOGIN_PASSWORD || password,
  }, [200, 401]);
  if (login.status === 200) {
    identityToken = login.json('accessToken') || '';
  } else if (registration.status === 201) {
    identityToken = registration.json('accessToken') || '';
  }


  // Tenant selection is the only endpoint using the identity-scoped JWT.
  // All other authenticated API endpoints use the tenant-scoped JWT.
  const selection = request('POST /api/auth/select-tenant', 'POST', '/api/auth/select-tenant', {
    tenantId: Number(TENANT_ID),
  }, [200, 400, 403], identityToken);
  let tenantToken = '';
  if (selection.status === 200) {
    try {
      tenantToken = selection.json('accessToken') || '';
    } catch (_) {
      console.error('Tenant selection response did not contain valid JSON');
    }
  }
  if (!tenantToken) {
    console.error('Skipping tenant-scoped requests: tenant selection did not return accessToken');
    return;
  }

  const createdProject = request('POST /api/projects', 'POST', '/api/projects', {
    name: `k6 project ${unique}`,
  }, [201, 400, 401, 403], tenantToken);
  request('GET /api/projects', 'GET', '/api/projects', null, [200, 401, 403], tenantToken);
  const projectId = createdProject.status === 201 ? createdProject.json('id') : null;
  if (projectId) {
    request('GET /api/projects/{projectId}', 'GET', `/api/projects/${projectId}`, null, [200, 401, 403, 404], tenantToken);
    request('PUT /api/projects/{projectId}', 'PUT', `/api/projects/${projectId}`, {
      name: `k6 updated ${unique}`,
    }, [200, 400, 401, 403, 404], tenantToken);
    request('DELETE /api/projects/{projectId}', 'DELETE', `/api/projects/${projectId}`, null, [204, 401, 403, 404], tenantToken);
  } else {
    console.error('Project create failed; skipping project ID endpoints for this iteration');
  }

  const inviteeEmail = __ENV.INVITEE_EMAIL || 'k6-invitee@example.test';

  const createdInvitation = request('POST /api/tenant-invitations', 'POST', '/api/tenant-invitations', {
    email: inviteeEmail, role: 'MEMBER',
  }, [201, 400, 401, 403], tenantToken);

  request('GET /api/tenant-invitations', 'GET', `/api/tenant-invitations?tenantId=${encodeURIComponent(TENANT_ID)}`, null, [200, 400, 401, 403], tenantToken);
  if (createdInvitation.status === 201) {
    const invitationId = createdInvitation.json('invitationId');
    request('POST /api/tenant-invitations/accept', 'POST', '/api/tenant-invitations/accept', {
      token: createdInvitation.json('invitationToken'),
    }, [400, 403], tenantToken);
    // Acceptance requires the invitee's identity; this tenant owner is the inviter,
    // so leave it pending and use revoke to exercise the successful mutation.
    request('DELETE /api/tenant-invitations/{invitationId}', 'DELETE', `/api/tenant-invitations/${invitationId}`, null, [204, 401, 403, 404], tenantToken);
  } else {
    console.error('Invitation create failed; skipping revoke for this iteration');
  }
}
