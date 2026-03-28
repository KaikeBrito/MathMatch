/**
 * Concorrência em POST /api/v1/bookings.
 *
 * Variáveis:
 *   BASE_URL (default http://localhost:8089)
 *   LOGIN_PASSWORD (default 123456 — alinhado ao seed V10)
 *   K6_BOOKING_SCENARIO:
 *     race (default) — um único slot: muitos 409 após o primeiro 201
 *     multi — alterna slots entre tutores seed (Newton + Turing) para maior vazão
 */
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';

const booking201 = new Counter('booking_http_201');
const booking409 = new Counter('booking_http_409');
const bookingOther = new Counter('booking_http_other_status');

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8089').replace(/\/$/, '');
const PASSWORD = __ENV.LOGIN_PASSWORD || '123456';
const SCENARIO = (__ENV.K6_BOOKING_SCENARIO || 'race').toLowerCase();

const TUTOR_IDS = [
    '11111111-1111-1111-1111-111111111111',
    '22222222-2222-2222-2222-222222222222',
];

export const options = {
    stages: [{ duration: '30s', target: 50 }],
    thresholds: {
        http_req_failed: ['rate<0.05'],
    },
};

function generateRandomIP() {
    return `${Math.floor(Math.random() * 255)}.${Math.floor(Math.random() * 255)}.0.${__VU % 254}`;
}

function collectSlotIdsFromTutor(tutorId) {
    const slotRes = http.get(`${BASE_URL}/api/v1/tutors/${tutorId}/availability`);
    if (slotRes.status !== 200) {
        return [];
    }
    const slots = slotRes.json();
    if (!Array.isArray(slots)) {
        return [];
    }
    return slots.map((s) => s.id).filter(Boolean);
}

export function setup() {
    const loginUrl = `${BASE_URL}/api/v1/auth/login`;
    const loginPayload = JSON.stringify({ email: 'maria.aluna@mathmatch.com', password: PASSWORD });
    const loginParams = { headers: { 'Content-Type': 'application/json' } };

    const loginRes = http.post(loginUrl, loginPayload, loginParams);

    if (loginRes.status !== 200) {
        console.error(`Setup login falhou: status=${loginRes.status} body=${String(loginRes.body).slice(0, 300)}`);
        return { token: null, slotIds: [] };
    }

    let token;
    try {
        const body = loginRes.json();
        token = body.access_token;
    } catch (e) {
        token = null;
    }

    if (!token) {
        console.error('Setup: access_token ausente no JSON de login');
        return { token: null, slotIds: [] };
    }

    const slotIds = [];
    for (const tutorId of TUTOR_IDS) {
        slotIds.push(...collectSlotIdsFromTutor(tutorId));
    }

    if (slotIds.length === 0) {
        console.error('Setup: nenhum slot disponível (verifique seed e datas futuras).');
    } else {
        console.log(`Setup OK: ${slotIds.length} slot(s) — cenário ${SCENARIO}`);
    }

    return { token, slotIds };
}

export default function (data) {
    if (!data.token || !data.slotIds || data.slotIds.length === 0) {
        return;
    }

    let slotId;
    if (SCENARIO === 'multi') {
        slotId = data.slotIds[__VU % data.slotIds.length];
    } else {
        slotId = data.slotIds[0];
    }

    const url = `${BASE_URL}/api/v1/bookings`;
    const payload = JSON.stringify({ slotId });

    const params = {
        headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${data.token}`,
            'X-Forwarded-For': generateRandomIP(),
        },
    };

    const response = http.post(url, payload, params);

    if (response.status === 201) {
        booking201.add(1);
    } else if (response.status === 409) {
        booking409.add(1);
    } else {
        bookingOther.add(1);
        if (__ITER === 0) {
            console.error(`Booking status inesperado: ${response.status} body=${String(response.body).slice(0, 200)}`);
        }
    }

    check(response, {
        '201 Created ou 409 Conflict': (r) => r.status === 201 || r.status === 409,
        'sem 500': (r) => r.status !== 500,
    });

    sleep(1);
}
