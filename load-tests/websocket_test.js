import ws from 'k6/ws';
import { check, sleep } from 'k6';
import http from 'k6/http';

export let options = {
    stages: [ { duration: '30s', target: 200 } ], // 200 túneis WebSocket abertos simultaneamente
};

export function setup() {
    const login = http.post('http://localhost:8089/api/v1/auth/login', 
        JSON.stringify({ email: 'maria.aluna@mathmatch.com', password: '123456' }),
        { headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': '1.1.1.1' } }
    );
    return { token: login.json('token') };
}

export default function (data) {
    const url = 'ws://localhost:8089/ws/websocket';
    const params = { tags: { my_tag: 'websocket' } };

    const res = ws.connect(url, params, function (socket) {
        socket.on('open', () => {
            // Frame STOMP cru com o JWT no header
            socket.send(`CONNECT\nAuthorization:Bearer ${data.token}\naccept-version:1.1,1.0\n\n\0`);
        });

        socket.on('message', (msg) => {
            // Verifica se o servidor respondeu com "CONNECTED"
            check(msg, { 'Conexão STOMP Aceita': (m) => m.includes('CONNECTED') });
        });

        // Mantém a conexão aberta por 10 segundos e depois fecha
        socket.setTimeout(function () {
            socket.close();
        }, 10000);
    });

    check(res, { 'Status do WebSocket é 101 (Switching Protocols)': (r) => r && r.status === 101 });
}