# BackEnd · CTI Insights

API Spring Boot 3.5.16 com Java 21. Gerencia contas e permissões, revalida os registros do upload, encaminha os aprovados ao ETL e consulta as estatísticas gravadas.

## Tecnologias e limites da camada

Java 21 e Spring Boot 3.5.16. Spring Web expõe a API REST. Spring Security, BCrypt e JJWT cuidam da autenticação e das permissões. Bean Validation valida DTOs. Spring Data JPA e Hibernate persistem `Usuario`. O driver JDBC PostgreSQL conecta ao Neon, e o dashboard usa `JdbcTemplate` para ler resultados do schema analítico.

**Regra de ouro — never trust the client.** O Spring verifica token, status, perfil e dados recebidos mesmo quando o Vue já validou o formulário ou a planilha. Em operação, a única entidade que o Java grava é `Usuario`, em `public.usuarios`. O Python grava os registros analíticos em `cti_analytics`. O SQL de inicialização do Spring prepara o schema.

[Saúde da API em produção](https://cti-insights-api.onrender.com/api/health)

## Arquitetura e mapa de classes

```mermaid
flowchart LR
    V["Vue · JSON"] --> S["Spring Security · JWT e perfil"]
    S --> C["Controllers · DTOs"]
    C --> A["AuthService / UsuarioService"]
    A --> R["UsuarioRepository · JPA"]
    R --> U[("public.usuarios")]
    C --> X["UploadService · validação das linhas"]
    X -->|Aprovadas| E["PythonEtlService"]
    E -->|"POST /etl"| P["FastAPI"]
    P -->|Grava| D[("cti_analytics")]
    C --> H["DashboardService · JDBC"]
    H -->|Lê| D
```

Classes sob `src/main/java/com/cti/provedor/`:

| Pacote | Classes e responsabilidades |
| --- | --- |
| `controller` | `AuthController`, `AdminUsuarioController`, `UploadController` e `DashboardController` recebem as chamadas. `ErroHandler` mapeia as exceções em respostas HTTP |
| `service` | `AuthService` e `UsuarioService` gerenciam sessão e contas. `UploadService` e `ClienteValidacaoService` verificam as linhas. `Colunas`, `Datas` e `Padronizacao` apoiam a validação |
| `service` | `PythonEtlService` envia o JSON ao ETL com `X-ETL-Key`. `DashboardService` lê lotes, contratos e indicadores |
| `repository` | `UsuarioRepository` acessa as contas via Spring Data JPA |
| `model` | `Usuario` mapeia a conta. `StatusUsuario` e `PerfilUsuario` definem estados e papéis |
| `dto` | `AuthDtos`, `UploadDtos`, `ClienteDTO` e `UsuarioDto` definem os contratos com records |
| `config` | `SecurityConfig`, `JwtAuthenticationFilter`, `JwtService` e `UsuarioDetailsService` configuram segurança. `AppProperties`, `AdminInicial` e `ContasCti` cuidam da configuração e do provisionamento |

Controllers e serviços recebem dependências por construtor. DTOs com `record` explicitam os campos trocados pela API sem expor a entidade JPA. `ErroHandler`, com `@RestControllerAdvice`, centraliza a tradução de exceções. `SecurityConfig` responde às recusas de autenticação e autorização geradas na cadeia de segurança.

## Endpoints

Base de produção `https://cti-insights-api.onrender.com`. Base local `http://localhost:8080`.

| Método e rota | Acesso e resultado |
| --- | --- |
| `GET /api/health` e `GET /api/publico` | Públicos. Saúde e demonstração de acesso público |
| `POST /api/auth/register` ou `/api/auth/cadastro` | Público. Cria conta `USER` em `PENDENTE` e retorna 201 |
| `POST /api/auth/login` | Público. Retorna JWT para conta ativa com credenciais válidas |
| `GET /api/auth/me` e `GET /api/privado` | JWT. Identidade e demonstração de acesso autenticado |
| `GET /api/admin/usuarios?status=PENDENTE` | ADMIN. Lista contas com filtro opcional |
| `PATCH /api/admin/usuarios/{id}/status` | ADMIN. Altera `status` e, quando enviado, `perfil` |
| `POST /api/uploads/validadas` | JWT. Revalida, envia as linhas aprovadas ao ETL e retorna 201 com `loteId` confirmado |
| `GET /api/dashboard?loteId={id}` | JWT. Consulta o lote selecionado. Sem ID, usa o último processado ou, na ausência deste, mostra o status do lote mais recente |
| `GET /api/dashboard/lotes` | JWT. Lista os 50 lotes mais recentes |
| `GET /api/dashboard/lotes/{id}/clientes` | JWT. Clientes e contratos do lote |

As rotas de autenticação, saúde e administração também possuem aliases sem `/api`, utilizados pelo front em algumas chamadas. Inclua `Authorization: Bearer <token>` nas rotas protegidas. O status da conta pode ser `PENDENTE`, `ATIVO` ou `BLOQUEADO`.

Um upload sem linha aprovada retorna 400. O limite padrão é de 5.000 registros por envio. O Java retorna 422 quando o ETL recusa os dados, 502 para outras respostas não aceitas do ETL e 503 quando falta configuração ou o serviço está indisponível. Após timeout, consulte o histórico antes de reenviar. [Contrato do JSON](../docs/CONTRATO.md)

## Executar

Na pasta `BackEnd/`, copie `.env.example` para `.env` se ainda precisar configurá-lo. Preencha `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET_BASE64` e `ETL_API_KEY`. A chave do ETL deve coincidir com a do Python. `DB_URL` usa o formato JDBC, por exemplo `jdbc:postgresql://HOST:5432/BANCO?sslmode=require` para um banco com TLS.

Mantenha a chave JWT da instalação existente. Em uma instalação nova, gere uma com o PowerShell e guarde o valor em `BackEnd/.env`:

```powershell
$bytesJwt = New-Object byte[] 32
$geradorJwt = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try { $geradorJwt.GetBytes($bytesJwt) } finally { $geradorJwt.Dispose() }
[Convert]::ToBase64String($bytesJwt)
```

Para criar a primeira conta administradora, defina `ADMIN_EMAIL` e `ADMIN_PASSWORD` antes da primeira execução. O provisionamento cria uma conta `ADMIN` ativa quando o e-mail ainda está disponível. O Spring inicializa o schema na partida. Veja [database](../database/README.md) para aplicar o SQL separadamente.

Na raiz do projeto, execute `npm.cmd run dev:api` ou use a tarefa **CTI · Iniciar Spring Boot** do VS Code. Para iniciar diretamente da pasta `BackEnd` em uma rede que alcança a porta PostgreSQL do banco, execute `mvn spring-boot:run`.

Valide o status com `GET http://localhost:8080/api/health`. Veja as demais rotas no [contrato da API](../docs/CONTRATO.md).

### Contas CTI pelo terminal

Execute em `BackEnd/`. Os comandos usam a conexão configurada em `.env`, com o schema já criado. A senha é solicitada no terminal.

```powershell
mvn -DskipTests package
java -jar target/cti-provedor-api.jar preparar-contas-cti
java -jar target/cti-provedor-api.jar resetar-senha-admin-cti
```

`preparar-contas-cti` define a senha de `admin@cti.com` e `user@cti.com` e cria como ativas as contas que ainda não existem. Perfis e status de contas existentes são preservados. `resetar-senha-admin-cti` altera exclusivamente a senha de `admin@cti.com`, desde que a conta já exista com perfil `ADMIN`.

## Build

```powershell
mvn clean verify
docker build -t cti-insights-api .
```

Os comandos partem de `BackEnd/`. O Maven gera `target/cti-provedor-api.jar`. Para iniciar o contêiner conectado a serviços já configurados, use:

```powershell
docker run --rm --env-file .env -p 8080:8080 cti-insights-api
```

Configure `DB_URL` e `ETL_URL` com endereços acessíveis dentro do contêiner. No Docker Desktop, use `host.docker.internal` para um serviço iniciado no Windows.
