# Ciência de dados · CTI Insights

O FastAPI recebe os registros enviados pelo Java, padroniza os dados, calcula as estatísticas e grava os resultados por lote no schema `cti_analytics` do PostgreSQL no Neon.

| Recurso | Produção | Local |
| --- | --- | --- |
| Saúde | [GET /saude](https://cti-insights-etl.onrender.com/saude) | [Porta 8000](http://localhost:8000/saude) |
| Swagger UI | [/docs](https://cti-insights-etl.onrender.com/docs) | [/docs local](http://localhost:8000/docs) |
| ReDoc | [/redoc](https://cti-insights-etl.onrender.com/redoc) | [/redoc local](http://localhost:8000/redoc) |

## Stack

FastAPI expõe as rotas, Uvicorn serve a aplicação e Pydantic valida o corpo do ETL. pandas organiza os DataFrames, NumPy sustenta a pilha numérica e SciPy calcula as correlações. SQLAlchemy gerencia conexões e transações com o driver psycopg. python-dotenv carrega a configuração local.

## Pipeline e processamento por lote

```mermaid
flowchart LR
    J["Java"] --> A["api.py · POST /etl"]
    A --> M["main.py · coordena o lote"]
    M --> L["limpeza.py · padroniza e verifica"]
    L --> S["analise.py · calcula estatísticas"]
    S --> I["insights.py · gera textos"]
    I --> R["Resultado da análise"]
    R -->|"main.py · fluxo do /etl"| B["banco.py · grava lote e resultados"]
    B --> N[("Neon · cti_analytics")]
    T["api.py · POST /testar"] --> L
    R -->|"Fluxo do /testar"| O["Resposta em memória"]
```

`api.py` verifica os modelos, a chave e a contagem do lote. Em `main.py`, a soma das linhas recebidas pelo ETL com as inválidas informadas deve corresponder ao total declarado. Se a limpeza recusar alguma das linhas encaminhadas, o ETL responde 422 antes de criar o lote. Depois dos cálculos, `banco.py` cria o lote como `PROCESSANDO`. A gravação dos clientes, contratos e estatísticas e a mudança para `PROCESSADO` ocorrem na mesma transação. Se essa gravação falhar, a transação é revertida e o lote recebe `ERRO` em outra transação.

## Limpeza e descarte

Os exemplos abaixo descrevem `limpeza.py`. A rota `/testar` aceita valores brutos para exercitar a limpeza. Em `/etl`, o modelo Pydantic espera a estrutura já preparada pelo Java, com faturamento numérico, nível em maiúsculas e data ISO.

| Campo | Antes | Depois |
| --- | --- | --- |
| Nome do cliente | `  Metalúrgica   Horizonte  ` | `Metalúrgica Horizonte` |
| Consultor | ` ANA  DE SOUZA ` | `Ana de Souza`. As partículas `de`, `da`, `do`, `das`, `dos` e `e` ficam minúsculas no meio do nome |
| Segmento | `IND.`, `industrial`, `tech` | `Indústria`, `Indústria`, `Tecnologia` |
| Serviços | ` internet dedicada; firewall; FIREWALL ` | Lista `Internet Dedicada` e `Firewall`. Repetições são removidas |
| Data | `15/01/2025` | `2025-01-15`. O mês calculado é `2025-01` |
| Faturamento anual | `R$ 1.850.000,50` | Número `1850000.50` |
| Código, nível e UF | `cti001`, `a`, `sp` | `CTI001`, `A`, `SP` |

A limpeza recusa código, nome, consultor, segmento, nível, faturamento, serviços ou data ausentes ou inválidos. Também recusa segmento sem correspondência, nível fora de A/B/C, faturamento negativo, data fora de 1990–2100 e repetição de código dentro do lote após a primeira ocorrência. Códigos são comparados em maiúsculas. Cidade e UF são opcionais na limpeza. UF fora do formato de duas letras vira nula na limpeza e tem restrição de formato em `/etl`. Um nome de serviço fora do dicionário recebe capitalização de título.

## Análise estatística

| Indicador | Cálculo no lote |
| --- | --- |
| Média | Soma do faturamento anual dividida pelo número de clientes |
| Mediana | Valor central do faturamento ordenado, ou média dos dois valores centrais |
| Desvio padrão | Amostral, com `ddof=1`. Retorna `null` com uma única linha |
| Amplitude | Máximo menos mínimo. Pode ser derivada dos dois campos enviados no resumo |
| Coeficiente de variação | Desvio padrão amostral dividido pela média, em razão. Retorna `null` com menos de duas linhas ou média zero |
| Quartis | Q1 e Q3 são os quantis de 25% e 75%, calculados por pandas. A mediana é Q2 |
| Moda | Categoria mais frequente em segmento, nível ou serviço |

O payload inclui agrupamentos por segmento, nível, consultor, serviço e mês, além de ranking de faturamento e métricas de qualidade. Pearson e Spearman comparam quantidade de serviços e faturamento quando há pelo menos três clientes e variação nas duas séries. `insights.py` usa o resultado para montar frases descritivas do lote.

## Configuração e execução

Em `analytics-python/`, copie `.env.example` para `.env` na primeira configuração. Preencha `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `DB_SSLMODE` e `ETL_API_KEY`. Use a mesma branch e banco do Java e a mesma chave de integração. Para Neon, mantenha `DB_SSLMODE=require` e aplique [database/schema.sql](../database/schema.sql) antes de gravar.

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
Set-Location ..
npm.cmd run check:etl
npm.cmd run dev:etl
```

Para conexão direta, execute na pasta `analytics-python/`:

```powershell
.\.venv\Scripts\python.exe -m uvicorn api:app --host 127.0.0.1 --port 8000
```

## API e reprodução

| Rota | Resposta |
| --- | --- |
| `GET /saude` | HTTP 200 com `{"status":"ok"}`. A conexão é verificada separadamente por `npm.cmd run check:etl` |
| `POST /testar` | HTTP 200 com os indicadores de um array de 1 a 5.000 linhas, sem gravar no banco. HTTP 422 se nenhuma linha for válida |
| `POST /etl` | Chamado pelo Java com `X-ETL-Key`. HTTP 200 com `ok`, `loteId` e `totalValidadas`. HTTP 401 para chave inválida com corpo válido, 422 para corpo ou dados recusados e 503 para falha de configuração ou persistência |

Na raiz do repositório, execute o teste com a amostra versionada:

```powershell
curl.exe -sS -H 'Content-Type: application/json' `
  --data-binary '@analytics-python/amostras/clientes.json' `
  http://localhost:8000/testar
```

A amostra retorna 2 clientes e média anual de R$ 1.135.000,00. Para executar a suíte, em `analytics-python/`:

```powershell
.\.venv\Scripts\python.exe -m pip install -r requirements-dev.txt
.\.venv\Scripts\python.exe -m unittest test_analytics.py
```

[Contrato da integração](../docs/CONTRATO.md) · [Roteiro de testes](../docs/TESTES.md)
