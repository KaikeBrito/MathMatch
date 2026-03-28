import http from 'k6/http';
import { check, sleep } from 'k6';

// 1. Configurações da Carga (O Cenário)
export let options = {
    stages: [
        { duration: '10s', target: 10 }, // Ramp-up: Sobe para 10 usuários simultâneos em 10s
        { duration: '30s', target: 50 }, // Pico: Mantém 50 usuários simultâneos por 30s
        { duration: '10s', target: 0 },  // Ramp-down: Desce para 0 usuários em 10s
    ],
    thresholds: {
        // O teste falha automaticamente se 95% das requisições demorarem mais de 500ms
        http_req_duration: ['p(95)<500'], 
        // O teste falha se a taxa de erro for maior que 1%
        http_req_failed: ['rate<0.01'],   
    },
};

// 2. Função Auxiliar: Gera IPs aleatórios para bypassar o Rate Limit local
function generateRandomIP() {
    return `${Math.floor(Math.random() * 255)}.${Math.floor(Math.random() * 255)}.${Math.floor(Math.random() * 255)}.${Math.floor(Math.random() * 255)}`;
}

// 3. O Fluxo do Usuário (O que cada um dos 50 VUs vai fazer)
export default function () {
    const baseUrl = 'http://localhost:8089/api/v1/tutors';
    
    // Simula filtros reais de negócio (Às vezes busca por matéria, às vezes paginação)
    const subjects = ['Cálculo I', 'Álgebra Linear', 'Física Clássica', ''];
    const randomSubject = subjects[Math.floor(Math.random() * subjects.length)];
    const randomPage = Math.floor(Math.random() * 3); // Vai da página 0 à 2

    let url = `${baseUrl}?page=${randomPage}&size=10`;
    if (randomSubject !== '') {
        url += `&subject=${encodeURIComponent(randomSubject)}`;
    }

    const params = {
        headers: {
            'Content-Type': 'application/json',
            'X-Forwarded-For': generateRandomIP(), // A mágica para enganar o Rate Limiter
        },
    };

    // Executa a requisição GET
    const response = http.get(url, params);

    // 4. Validações (Checks)
    check(response, {
        'status é 200 (Sucesso)': (r) => r.status === 200,
        'tempo de resposta < 200ms (Excelente)': (r) => r.timings.duration < 200,
    });
	// Adicione isto para "fofocar" o erro apenas na primeira iteração do teste
    if (__ITER === 0) {
        console.log(`🚨 [DEBUG] Status HTTP retornado: ${response.status}`);
        console.log(`🚨 [DEBUG] Corpo da resposta: ${response.body}`);
    }
    // 5. Think Time (Simula o tempo que o humano leva para ler a tela antes de clicar de novo)
    sleep(Math.random() * 1.5 + 0.5); // Pausa aleatória entre 0.5s e 2s
}