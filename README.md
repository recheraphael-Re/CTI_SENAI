# CTI Insights · CTI SENAI

O CTI Insights é um projeto integrador do SENAI para importar planilhas comerciais da Provedor CTI, revisar problemas de qualidade dos dados e consultar indicadores de clientes e contratos por lote.

**Equipe do projeto:** Raphael Gouvêa Reche, Alan Muterle, Maycol Ticona, Rogério Bertolino e Yasmin Bertolino.

## Arquitetura e responsabilidades

```mermaid
flowchart LR
    A["Planilha XLSX, XLS ou CSV"] --> V["Vue 3 · Vercel"]
    V -->|"HTTPS · JSON e JWT"| J["Spring Boot · Render"]
    J -->|"POST /etl · X-ETL-Key"| P["FastAPI · Render"]
    J -->|"Grava contas"| U[("public.usuarios")]
    P -->|"Grava lotes e indicadores"| D[("cti_analytics")]
    J -->|"Lê lotes e indicadores"| D
    subgraph N["PostgreSQL no Neon"]
        U
        D
    end
```

1. O Vue lê a planilha no navegador e mostra erros e avisos na tela **Relatórios**. Ao confirmar, envia ao Java as linhas aprovadas e a quantidade de descartes.
2. O Spring autentica a sessão, aplica permissões e valida novamente os registros. O Python recebe as linhas aprovadas pelo servidor.
3. O Python limpa os dados, calcula os indicadores e grava o lote. O Vue consulta o dashboard e os contratos por meio da API Java.

[Diagrama em PNG](docs/diagrama-cti-neon.png) · [Arquivo editável no draw.io](docs/diagrama-cti-neon.drawio)

| Pasta | Responsabilidade |
| --- | --- |
| [FrontEnd/](FrontEnd/README.md) | Interface, autenticação, revisão de planilhas, dashboard e administração de contas |
| [BackEnd/](BackEnd/README.md) | API Java, JWT, validação do upload e consulta de resultados |
| [analytics-python/](analytics-python/README.md) | Serviço FastAPI, limpeza, análise estatística e persistência de lotes |
| [database/](database/README.md) | Schema PostgreSQL e consultas para conferência |
| [docs/](docs/CONTRATO.md) | Contrato dos serviços, [testes](docs/TESTES.md) e [Relatório Reche](docs/RELATORIO_RECHE.md) |
| [sample-data/](sample-data/) e [Data/](Data/) | Amostra de importação e bases de validação |
| [testes/](testes/) | Scripts de verificação integrada |

Os nomes `FrontEnd/` e `BackEnd/` usam maiúsculas no Git. Use a grafia da tabela para caminhos e configurações de deploy.

## URLs de produção

| Serviço | Acesso |
| --- | --- |
| Vue na Vercel | [Aplicação](https://cti-insights.vercel.app/) |
| Spring Boot no Render | [Saúde da API Java](https://cti-insights-api.onrender.com/api/health) |
| FastAPI no Render | [Saúde do ETL](https://cti-insights-etl.onrender.com/saude) · [Swagger](https://cti-insights-etl.onrender.com/docs) · [ReDoc](https://cti-insights-etl.onrender.com/redoc) |
| PostgreSQL no Neon | Conexão configurada no Java e no Python por variáveis de ambiente |

## Execução local

Pré-requisitos: Git, Java 21, Maven 3.9+, Node.js 22.12+ na série 22 ou Node.js 20.19+ na série 20, Python 3.10+ e acesso a um PostgreSQL. O projeto usa Python 3.13.5 no Render. Execute os comandos no PowerShell usando `npm.cmd`.

```powershell
git clone https://github.com/recheraphael-Re/CTI_SENAI.git
Set-Location CTI_SENAI
```

1. **Banco e Python.** Crie os arquivos `analytics-python/.env`, `BackEnd/.env` e `FrontEnd/.env` a partir dos exemplos de cada pasta. Configure Java e Python para a mesma branch, banco e credenciais do Neon. Use o mesmo valor de `ETL_API_KEY` nos dois serviços. Aplique [database/schema.sql](database/schema.sql) pelo SQL Editor do Neon ou com `psql` usando uma conexão administrativa. Em seguida, rode na raiz:

   ```powershell
   python -m venv analytics-python/.venv
   .\analytics-python\.venv\Scripts\python.exe -m pip install -r analytics-python/requirements.txt
   npm.cmd run check:etl
   npm.cmd run dev:etl
   ```

2. **Back-end.** Preencha `JWT_SECRET_BASE64` conforme o [guia Java](BackEnd/README.md). Para o primeiro acesso, configure `ADMIN_EMAIL` e `ADMIN_PASSWORD` antes da inicialização. Em outro terminal na raiz:

   ```powershell
   npm.cmd run dev:api
   ```

3. **Front-end.** Mantenha `VITE_API_URL=http://localhost:8080` para a API local. Em outro terminal na raiz:

   ```powershell
   npm.cmd --prefix FrontEnd ci
   npm.cmd run dev
   ```

Abra [http://localhost:5173](http://localhost:5173). Confira [Java](http://localhost:8080/api/health) e [Python](http://localhost:8000/saude). Os scripts locais do Neon usam WebSocket seguro na porta 443. Para conexão PostgreSQL direta, configure `CTI_DB_TRANSPORT=direct` no `.env` de cada serviço. Com a porta 5432 acessível, também é possível iniciar Java e Python diretamente, conforme os READMEs das camadas.

Use [sample-data/dados.xlsx](sample-data/dados.xlsx) para conferir o fluxo integrado em um banco de teste. Cadastros novos ficam pendentes até liberação por um administrador. Para conferir pré-validação e gabarito, veja [docs/TESTES.md](docs/TESTES.md).

## Publicação

Na Vercel, configure `FrontEnd` como diretório raiz, defina `VITE_API_URL` com a origem HTTPS do Spring e use `VITE_API_TIMEOUT_MS=150000` para acomodar a partida dos serviços. No Render, [render.yaml](render.yaml) descreve os serviços Java e Python e compartilha a chave do ETL entre eles. Configure `CORS_ALLOWED_ORIGINS` no Java com a origem HTTPS da Vercel, sem barra final. Use a mesma branch do Neon nos dois serviços e mantenha os segredos nas configurações dos ambientes.

Estrutura baseada no [projeto de referência da professora](https://github.com/tatianaifsp/cti-projeto).
