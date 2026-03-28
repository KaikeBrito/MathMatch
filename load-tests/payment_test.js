import http from 'k6/http';
import { check, sleep } from 'k6';

export let options = {
    stages: [ { duration: '20s', target: 5 } ],
};

function generateRandomIP() { return `${Math.floor(Math.random() * 255)}.2.2.2`; }

export function setup() {
    const login = http.post('http://localhost:8089/api/v1/auth/login', 
        JSON.stringify({ email: 'maria.aluna@mathmatch.com', password: '123456' }),
        { headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': '1.1.1.1' } }
    );
    return { token: login.json('token'), bookingId: 'booking_uuid_do_banco_pendente' };
}

export default function (data) {
    const url = 'http://localhost:8089/api/v1/payments';
    const payload = JSON.stringify({ bookingId: data.bookingId, method: 'PIX' });

    const params = {
        headers: {
            'Content-Type': 'application/json',
            'Authorization': `Bearer ${data.token}`,
            'X-Forwarded-For': generateRandomIP(),
        },
    };

    const response = http.post(url, payload, params);

    check(response, {
        'Pagamento Iniciado (200)': (r) => r.status === 200,
        'Latência de Terceiros < 1500ms': (r) => r.timings.duration < 1500, 
    });
   	
    sleep(2);
}