import http from 'k6/http';
import { check, sleep } from 'k6';

export let options = {
    stages: [ { duration: '30s', target: 100 } ], // 100 alunos entrando na sala ao mesmo tempo
};

function generateRandomIP() { return `${Math.floor(Math.random() * 255)}.1.1.1`; }

export function setup() {
    const login = http.post('http://localhost:8089/api/v1/auth/login', 
        JSON.stringify({ email: 'maria.aluna@mathmatch.com', password: '123456' }),
        { headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': '1.1.1.1' } }
    );
    // Assumindo que o mock data criou a reserva com este ID:
    return { token: login.json('token'), bookingId: 'booking_uuid_do_banco' }; 
}

export default function (data) {
    // Insira o UUID de um booking real que esteja no status CONFIRMED no seu banco
    const url = `http://localhost:8089/api/v1/bookings/${data.bookingId}/join`;
    
    const params = {
        headers: {
            'Authorization': `Bearer ${data.token}`,
            'X-Forwarded-For': generateRandomIP(),
        },
    };

    const response = http.get(url, params);

    check(response, {
        'Token LiveKit Gerado (200)': (r) => r.status === 200,
    });
    sleep(1);
}