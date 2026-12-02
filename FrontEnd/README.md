# Front-end · CTI Insights

Interface em **Vue 3 com Composition API** e `<script setup>`. Vite executa o servidor local e gera o build. Pinia mantém o estado compartilhado de sessão, upload e dashboard. Vue Router controla a navegação. Axios chama a API Java. Tailwind CSS cuida dos estilos, Chart.js com vue-chartjs renderiza gráficos e SheetJS lê arquivos Excel e CSV. [Aplicação na Vercel](https://cti-insights.vercel.app/)

## Executar

Em `FrontEnd/`, com Node.js 22.12+ na série 22 ou Node.js 20.19+ na série 20:

```powershell
# Copie o exemplo apenas na primeira configuração.
Copy-Item .env.example .env
npm.cmd ci
npm.cmd run dev
```

Abra [http://localhost:5173](http://localhost:5173). A variável `VITE_API_URL` recebe a origem do Spring, como `http://localhost:8080`, sem o sufixo `/api`. `VITE_API_TIMEOUT_MS` é opcional e tem padrão de 15.000 ms. Na Vercel, publique a pasta `FrontEnd` e configure essas variáveis para o ambiente. `vercel.json` permite abrir rotas do Vue diretamente.

```powershell
npm.cmd test
npm.cmd run build
npm.cmd run preview
```

O build gera `dist/`. O preview serve esse build localmente.

## Fluxo da interface

| Rota | Função |
| --- | --- |
| `/` | Apresentação do projeto |
| `/login`, `/cadastro` | Iniciar sessão e solicitar conta |
| `/upload` | Selecionar e interpretar a planilha |
| `/relatorio`, `/relatorios` | Revisar erros e avisos por linha, filtrar e confirmar envio |
| `/dashboard` | Exibir indicadores e acessar histórico e contratos por lote |
| `/admin/usuarios` | Administrar status e perfil das contas. Exige `ADMIN` |

O cadastro inicia em `PENDENTE`. O login de uma conta ativa retorna um JWT. A aplicação guarda o token da sessão em `sessionStorage`, confirma a sessão com `/auth/me` e anexa o Bearer às chamadas protegidas. O roteador redireciona visitantes e verifica o perfil antes de abrir a tela administrativa. A autorização de cada requisição é aplicada pelo Spring.

A leitura aceita `.xlsx`, `.xls` e `.csv` de até 5 MB. O leitor procura a aba `dados_importacao` quando disponível, identifica cabeçalhos e usa `listas_referencia` quando presente. A validação imediata aponta linhas e campos que exigem correção, antes de o usuário enviar os registros. Ao confirmar, a store envia somente as linhas válidas e a quantidade descartada a `POST /api/uploads/validadas`. O navegador comunica-se com a API Java por HTTPS em produção e não acessa o banco diretamente. Os dados recebidos são revalidados no servidor porque a requisição pode ser enviada sem passar pelas telas.

## Estrutura e manutenção

```mermaid
flowchart LR
    V["Views Vue"] --> S["Stores Pinia"]
    S --> X["services/api.js · Axios"]
    X --> J["API Spring Boot"]
    S --> L["utils/planilha.js · validação local"]
    V -->|"Administração de contas"| X
```

A separação de responsabilidades concentra apresentação e eventos nas views, estado nas stores e configuração HTTP no serviço. Componentes visuais reutilizáveis mantêm layout e gráficos consistentes. A tela de administração chama o serviço Axios diretamente.

```text
src/
├── App.vue, main.js, style.css
├── components/
│   ├── AppHeader.vue, PanelLayout.vue, ThemeToggle.vue
│   └── BaseChart.vue, KpiCard.vue, StatusBadge.vue
├── composables/useTheme.js
├── router/
│   ├── index.js
│   └── protecao.js
├── services/api.js
├── stores/
│   ├── auth.js, upload.js, dashboard.js
├── utils/
│   ├── analise.js, formato.js, planilha.js
└── views/
    ├── HomeView.vue, LoginView.vue, CadastroView.vue
    ├── UploadView.vue, RelatorioView.vue, DashboardView.vue
    └── AdminUsuariosView.vue, NotFoundView.vue
```

| Domínio | Arquivos e ponto de manutenção |
| --- | --- |
| Sessão | `views/LoginView.vue`, `views/CadastroView.vue`, `stores/auth.js` e `router/protecao.js` |
| Importação | `views/UploadView.vue`, `views/RelatorioView.vue`, `stores/upload.js` e `utils/planilha.js` |
| Indicadores e contratos | `views/DashboardView.vue`, `stores/dashboard.js` e `components/BaseChart.vue` |
| Administração | `views/AdminUsuariosView.vue` e `router/index.js` |
| Integração HTTP | `services/api.js` concentra URL, timeout, interceptadores e mensagens de erro |
| Layout e tema | `components/PanelLayout.vue`, `components/AppHeader.vue`, `composables/useTheme.js` e `style.css` |

Ao alterar uma regra de planilha, confira também as regras do Java e do ETL. Para reproduzir o fluxo e comparar a amostra, veja [contrato](../docs/CONTRATO.md) e [roteiro de testes](../docs/TESTES.md).
