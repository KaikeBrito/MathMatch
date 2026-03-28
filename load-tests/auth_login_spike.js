/**
 * Pico de logins simultâneos em POST /api/v1/auth/login.
 *
 * Variáveis: BASE_URL (default http://localhost:8089), LOGIN_PASSWORD (default 123456 — seed V10).
 * Credenciais rotativas: maria (aluna), newton e turing (tutores).
 */
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';

const login200 = new Counter('auth_login_status_200');
const loginNon200 = new Counter('auth_login_status_non_200');

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8089').replace(/\/$/, '');
const PASSWORD = __ENV.LOGIN_PASSWORD || '123456';

const ACCOUNTS = [
    { email: 'maria.aluna@mathmatch.com' },
    { email: 'newton.tutor@mathmatch.com' },
    { email: 'alan.turing@mathmatch.com' },
];

export const options = {
    stages: [
        { duration: '5s', target: 20 },
        { duration: '15s', target: 80 },
        { duration: '30s', target: 100 },
        { duration: '15s', target: 100 },
        { duration: '10s', target: 0 },
    ],
    thresholds: {
        http_req_failed: ['rate<0.15'],
        http_req_duration: ['p(95)<3000', 'p(99)<8000'],
    },
};

function forwardedFor() {
    return `${Math.floor(Math.random() * 223) + 1}.${Math.floor(Math.random() * 255)}.${__VU % 255}.${__ITER % 255}`;
}

export default function () {
    const account = ACCOUNTS[__VU % ACCOUNTS.length];
    const payload = JSON.stringify({ email: account.email, password: PASSWORD });
    const res = http.post(`${BASE_URL}/api/v1/auth/login`, payload, {
        headers: {
            'Content-Type': 'application/json',
            'X-Forwarded-For': forwardedFor(),
        },
    });

    const ok = check(res, {
        'status 200': (r) => r.status === 200,
        'body has access_token': (r) => {
            try {
                const body = r.json();
                return body && body.access_token && String(body.access_token).length > 0;
            } catch (e) {
                return false;
            }
        },
    });

    if (res.status === 200 && ok) {
        login200.add(1);
    } else {
        loginNon200.add(1);
        if (__ITER === 0) {
            console.error(`Login falhou: status=${res.status} body=${String(res.body).slice(0, 200)}`);
        }
    }

    sleep(0.05 + Math.random() * 0.15);
}
