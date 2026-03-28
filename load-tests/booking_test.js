import http from 'k6/http';
import { check, sleep } from 'k6';

export let options = {
    stages: [ { duration: '30s', target: 50 } ],
};

function generateRandomIP() { return `${Math.floor(Math.random() * 255)}.${Math.floor(Math.random() * 255)}.0.1`; }

export function setup() {
    const loginUrl = 'http://localhost:8089/api/v1/auth/login';
    const loginPayload = JSON.stringify({ email: 'maria.aluna@mathmatch.com', password: '12345' });
    const loginParams = { headers: { 'Content-Type': 'application/json' } };

    const loginRes = http.post(loginUrl, loginPayload, loginParams);

    // 🕵️ Debug do Login
    if (loginRes.status !== 200) {
        console.log(`❌ Falha no Login do Setup. Status: ${loginRes.status} | Body: ${loginRes.body}`);
        return { token: null, slotId: null };
    }

    // Extrai o token (ajustado para o padrão common de DTOs)
    const token = loginRes.json('token') || loginRes.json('accessToken');

    // Busca disponibilidade do Isaac Newton (ID fixo do seu Seed)
    const tutorId = '11111111-1111-1111-1111-111111111111';
    const slotRes = http.get(`http://localhost:8089/api/v1/tutors/${tutorId}/availability`);
    
    let slotId = null;
    if (slotRes.status === 200) {
        const slots = slotRes.json();
        if (slots.length > 0) {
            slotId = slots[0].id; // Pega o primeiro ID dinâmico gerado pelo gen_random_uuid()
            console.log(`✅ Setup concluído: Token gerado e Slot ${slotId} capturado.`);
        } else {
            console.log(`⚠️ Tutor encontrado, mas não há slots disponíveis no banco.`);
        }
    } else {
        console.log(`❌ Falha ao buscar slots. Status: ${slotRes.status}`);
    }

    return { token, slotId };
}

export default function (data) {
    // Se o setup falhou, não tenta o teste
    if (!data.token || !data.slotId) {
        return;
    }

    const url = 'http://localhost:8089/api/v1/bookings';
    const payload = JSON.stringify({ slotId: data.slotId });

    const params = {
        headers: {
            'Content-Type': 'application/json',
            'Authorization': `Bearer ${data.token}`,
            'X-Forwarded-For': generateRandomIP(),
        },
    };

    const response = http.post(url, payload, params);

    // Esperamos 201 (Sucesso para o primeiro VU) ou 409 (Conflito para os outros 49)
    check(response, {
        'Agendamento Processado (201 ou 409)': (r) => r.status === 201 || r.status === 409,
        'Estabilidade do Motor (Sem Erro 500)': (r) => r.status !== 500,
    });
    
    sleep(1);
}