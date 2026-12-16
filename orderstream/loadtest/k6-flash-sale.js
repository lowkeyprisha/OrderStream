import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: {
    flash_sale_burst: {
      executor: 'ramping-vus',
      startVUs: 100,
      stages: [
        { duration: '10s', target: 1000 },
        { duration: '20s', target: 2000 },
        { duration: '10s', target: 0 }
      ]
    }
  },
  thresholds: {
    http_req_duration: ['p(95)<500']
  }
};

export default function () {
  const idemKey = `k6-${__VU}-${__ITER}`;
  const payload = JSON.stringify({
    customerId: `cust-${__VU}`,
    sku: 'GPU-RTX-5090',
    quantity: 1
  });

  const res = http.post('http://localhost:8080/api/v1/orders', payload, {
    headers: {
      'Content-Type': 'application/json',
      'Idempotency-Key': idemKey
    }
  });

  // Only 201 Created (reserved) or 409 Conflict (out of stock) are valid under zero-oversell
  check(res, {
    'valid inventory-safe status (201 or 409)': (r) => r.status === 201 || r.status === 409
  });
}
