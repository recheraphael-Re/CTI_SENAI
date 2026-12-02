# RELATÓRIO RECHE — Documentação técnica do CTI Insights

Projeto integrador SENAI — Análise e Desenvolvimento de Sistemas

Raphael Gouvêa Reche — RA 26164063

Equipe do projeto — Alan Muterle, Maycol Ticona, Rogério Bertolino e Yasmin Bertolino

02/12/2026

## 1 Projeto e documentação

Documentei o CTI Insights para que outro desenvolvedor consiga configurar os serviços, acompanhar o fluxo de uma planilha comercial e localizar os pontos de manutenção. [Repositório no GitHub](https://github.com/recheraphael-Re/CTI_SENAI)

### Quatro READMEs

- **Geral.** Arquitetura, serviços publicados, configuração do Neon e ordem de execução. [README da raiz](../README.md)
- **Front-end.** Telas, estado com Pinia, validação da planilha e integração HTTP. [README do Vue](../FrontEnd/README.md)
- **Back-end.** Autenticação, endpoints, revalidação dos dados e contrato com o ETL. [README do Spring Boot](../BackEnd/README.md)
- **Ciência de dados.** Pipeline, limpeza, estatísticas e persistência por lote. [README do FastAPI](../analytics-python/README.md)

### Serviços publicados

- [CTI Insights na Vercel](https://cti-insights.vercel.app/login)
- [Saúde da API Java no Render](https://cti-insights-api.onrender.com/api/health)
- [Saúde do ETL no Render](https://cti-insights-etl.onrender.com/saude) · [Swagger](https://cti-insights-etl.onrender.com/docs) · [ReDoc](https://cti-insights-etl.onrender.com/redoc)

Em 02/12/2026, o login na Vercel, as páginas de documentação do FastAPI e os dois endpoints de saúde responderam HTTP 200. Os endpoints de saúde retornaram `{"status":"ok"}`.

## 2 Arquitetura e execução local

O Vue lê XLSX, XLS ou CSV e apresenta erros e avisos antes do envio. O Spring valida a sessão, aplica permissões e revalida as linhas. Em seguida, envia os registros aprovados ao FastAPI, que normaliza campos, calcula indicadores e grava o lote no PostgreSQL do Neon. O Java grava contas em `public.usuarios` e lê os resultados de `cti_analytics` para o dashboard.

Prepare os três arquivos `.env` conforme os READMEs, aplique o SQL no banco de teste e configure a mesma chave ETL no Java e no Python. [Schema PostgreSQL](../database/schema.sql)

A partir da raiz, prepare as dependências:

```powershell
python -m venv analytics-python/.venv
$python = '.\analytics-python\.venv\Scripts\python.exe'
& $python -m pip install -r analytics-python/requirements-dev.txt
npm.cmd --prefix FrontEnd ci
```

Em terminais separados na raiz, mantenha os serviços ativos nesta ordem:

```powershell
npm.cmd run check:etl
npm.cmd run dev:etl
# Segundo terminal
npm.cmd run dev:api
# Terceiro terminal
npm.cmd run dev
```

Abra o Vue na porta 5173. O Spring atende na 8080 e o FastAPI na 8000.

## 3 Testes de sucesso e falha

### Teste 01 — Compilação e validação no front-end

Execute na raiz. **Observado em 02/12/2026.** O build Vite concluiu e 19 testes passaram. A validação da planilha de exemplo identificou 38 linhas, com 32 válidas e 6 descartadas.

```powershell
npm.cmd --prefix FrontEnd run build
Push-Location FrontEnd
node --test --test-isolation=none tests/*.test.js
Pop-Location
```

### Teste 02 — Importação integrada

Execute na raiz, com as dependências já instaladas. **Observado.** O Maven concluiu com 21 testes aprovados. No teste integrado com bancos isolados, a amostra produziu 32 clientes, 61 contratos e faturamento anual médio de R$ 2.261.250,00. [Planilha de exemplo](../sample-data/dados.xlsx)

```powershell
mvn -f BackEnd/pom.xml verify
```

### Teste 03 — Cálculo e reversão de gravação no Python

**Observado.** Sete testes passaram. Entre os cenários, a API calculou indicadores em memória, recusou dados inválidos e reverteu inserções após uma falha de persistência simulada.

```powershell
$python = '.\analytics-python\.venv\Scripts\python.exe'
& $python -m unittest discover -s analytics-python -p test_analytics.py
```

### Teste 04 — Saúde e cálculo sem gravação

Com os serviços locais ativos, o **resultado esperado** é HTTP 200 nos endpoints de saúde e 2 clientes com média anual de R$ 1.135.000,00 na amostra JSON.

```powershell
curl.exe -sS -i http://localhost:8080/api/health
curl.exe -sS -i http://localhost:8000/saude
curl.exe -sS -H 'Content-Type: application/json' `
  --data-binary '@analytics-python/amostras/clientes.json' `
  http://localhost:8000/testar
```

### Teste 05 — Requisições recusadas

Com os serviços locais ativos, o **resultado esperado** é HTTP 401 no dashboard sem JWT e HTTP 422 no ETL com corpo incompleto. As suítes locais exercitaram as recusas.

```powershell
curl.exe -sS -i http://localhost:8080/api/dashboard
curl.exe -sS -i -H 'Content-Type: application/json' `
  --data-binary '{}' http://localhost:8000/etl
```

## 4 Conferência do lote

Em um ambiente de teste, entre com uma conta ativa e selecione `sample-data/dados.xlsx`. Revise os erros em **Relatórios** e confirme o envio. O **resultado esperado** é receber HTTP 201, abrir o lote no dashboard e conferir o status `PROCESSADO` e as contagens no Neon. O teste automatizado usou bancos isolados. [Consultas SQL do projeto](../database/consultas-neon.sql)

## Anexo — Diagrama interativo

[Arquivo de arquitetura no GitHub](https://github.com/recheraphael-Re/CTI_SENAI/blob/main/docs/diagrama-cti-neon.drawio) · [Diagrama interativo no GitDiagram](https://gitdiagram.com/recheraphael-re/cti_senai)
