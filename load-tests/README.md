# Testes de carga (k6)

Scripts para stress e capacidade da API MathMatch. **Use apenas em ambiente local ou de homologação.**  
Vários scripts enviam `X-Forwarded-For` aleatório para reduzir impacto do rate limit no laboratório; **não use isso como modelo para produção.**

## Variáveis de ambiente

| Variável | Padrão | Descrição |
|----------|--------|-----------|
| `BASE_URL` | `http://localhost:8089` | Origem da API (sem barra final) |

### `booking_test.js` adicional

| Variável | Padrão | Descrição |
|----------|--------|-----------|
| `K6_BOOKING_SCENARIO` | `race` | `race` = todos os VUs disputam o **primeiro** slot (201 vs 409). `multi` = alterna slots dos tutores seed (Newton + Turing) para maior vazão com menos conflito. |

### `auth_login_spike.js`

| Variável | Padrão | Descrição |
|----------|--------|-----------|
| `LOGIN_PASSWORD` | `123456` | Senha dos usuários seed (`V10__insert_mock_data.sql`) |

Credenciais rotativas no spike (e-mail): `maria.aluna@mathmatch.com`, `newton.tutor@mathmatch.com`, `alan.turing@mathmatch.com`.

## Comandos (PowerShell)

```powershell
cd c:\Users\kaike\eclipse-workspace-2025\mathmatch\load-tests

$env:BASE_URL = "http://localhost:8089"
k6 run search_tutors_test.js
k6 run booking_test.js
k6 run auth_login_spike.js

# Cenário de reserva com pool de slots
$env:K6_BOOKING_SCENARIO = "multi"
k6 run booking_test.js
```

## Scripts

| Arquivo | Objetivo |
|---------|----------|
| `search_tutors_test.js` | GET `/api/v1/tutors` com subject, maxPrice e paginação |
| `booking_test.js` | POST `/api/v1/bookings` com concorrência e métricas 201/409 |
| `auth_login_spike.js` | Pico de logins simultâneos em `/api/v1/auth/login` |

Outros: `payment_test.js`, `livekit_token_test.js`, `websocket_test.js` (fluxos específicos).
