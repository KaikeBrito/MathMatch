/**
 * Carga em GET /api/v1/tutors — subject, maxPrice e paginação.
 *
 * Variável: BASE_URL (default http://localhost:8089).
 */
import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8089').replace(/\/$/, '');

export const options = {
    stages: [
        { duration: '10s', target: 10 },
        { duration: '30s', target: 50 },
        { duration: '10s', target: 0 },
    ],
    thresholds: {
        http_req_duration: ['p(95)<1000'],
        http_req_failed: ['rate<0.01'],
    },
};

function generateRandomIP() {
    return `${Math.floor(Math.random() * 255)}.${Math.floor(Math.random() * 255)}.${Math.floor(Math.random() * 255)}.${Math.floor(Math.random() * 255)}`;
}

export default function () {
    const subjects = ['Cálculo I', 'Álgebra Linear', 'Física Clássica', 'Geometria Analítica', ''];
    const randomSubject = subjects[Math.floor(Math.random() * subjects.length)];
    const randomPage = Math.floor(Math.random() * 3);
    const maxPrices = [null, 8000, 12000, 20000];
    const maxPrice = maxPrices[Math.floor(Math.random() * maxPrices.length)];

    let url = `${BASE_URL}/api/v1/tutors?page=${randomPage}&size=10`;
    if (randomSubject !== '') {
        url += `&subject=${encodeURIComponent(randomSubject)}`;
    }
    if (maxPrice !== null) {
        url += `&maxPrice=${maxPrice}`;
    }

    const params = {
        headers: {
            'Content-Type': 'application/json',
            'X-Forwarded-For': generateRandomIP(),
        },
    };

    const response = http.get(url, params);

    check(response, {
        'status 200': (r) => r.status === 200,
    });

    if (__ITER === 0) {
        console.log(`[search_tutors] status=${response.status} url=${url}`);
    }

    sleep(Math.random() * 1.5 + 0.5);
}
