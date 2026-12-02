import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const failures4xx = new Counter('expected_client_4xx');
const failures5xx = new Counter('server_5xx');
const unexpected = new Counter('unexpected_status');

export const options = {
  scenarios: {
    task_api: { executor: 'constant-vus', vus: Number(__ENV.VUS || 5), duration: __ENV.DURATION || '30s' },
  },
  thresholds: {
    checks: ['rate==1'],
    server_5xx: ['count==0'],
    unexpected_status: ['count==0'],
  },
};

function call(name, method, path, body, token, expected) {
  const res = http.request(method, `${BASE_URL}${path}`, body ? JSON.stringify(body) : null, {
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
    tags: { name, operation: name },
  });
  if (res.status >= 400 && res.status < 500) failures4xx.add(1, { operation: name });
  if (res.status >= 500) failures5xx.add(1, { operation: name });
  if (!expected.includes(res.status)) unexpected.add(1, { operation: name });
  check(res, { [`${name} expected HTTP status`]: r => expected.includes(r.status) });
  return res;
}

export function setup() {
  const suffix = `api-fixed-${Date.now()}`;
  const password = 'K6-Local-Test-Pass-2026!';
  const reg = http.post(`${BASE_URL}/api/auth/register`, JSON.stringify({
    email: `${suffix}@example.test`, password, organizationName: 'Local API Measurement',
  }), { headers: { 'Content-Type': 'application/json' } });
  if (reg.status !== 201) throw new Error(`Fixture registration failed: HTTP ${reg.status}`);
  const identityToken = reg.json('accessToken');
  const tenantId = reg.json('tenants.0.tenantId');
  const selected = http.post(`${BASE_URL}/api/auth/select-tenant`, JSON.stringify({ tenantId }), {
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${identityToken}` },
  });
  if (selected.status !== 200) throw new Error(`Tenant selection failed: HTTP ${selected.status}`);
  const token = selected.json('accessToken');
  const project = http.post(`${BASE_URL}/api/projects`, JSON.stringify({ name: 'Fixed Dataset Task Benchmark' }), {
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
  });
  if (project.status !== 201) throw new Error(`Project fixture failed: HTTP ${project.status}`);
  return { token, projectId: project.json('id') };
}

export default function (data) {
  const unique = `${__VU}-${__ITER}`;
  const created = call('task_create', 'POST', `/api/projects/${data.projectId}/tasks`, {
    title: `Benchmark task ${unique}`,
  }, data.token, [201]);
  if (created.status !== 201) return;
  const task = created.json();
  const updated = call('task_update', 'PUT', `/api/tasks/${task.id}`, {
    title: `Updated task ${unique}`, version: task.version,
  }, data.token, [200]);
  if (updated.status !== 200) return;
  call('task_transition', 'PATCH', `/api/tasks/${task.id}/status`, {
    status: 'IN_PROGRESS',
  }, data.token, [200]);
}
