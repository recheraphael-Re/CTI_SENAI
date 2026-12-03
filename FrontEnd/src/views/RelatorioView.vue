<template>
  <section class="analytics-page relatorio-imprimivel" aria-labelledby="relatorio-titulo">
    <header class="analytics-heading">
      <h1 id="relatorio-titulo" class="text-3xl font-bold text-brand dark:text-brand-light">Relatório da planilha</h1>
      <p>Confira os erros e avisos por linha antes de enviar os registros válidos.</p>
      <button v-if="store.temDados" type="button" class="analytics-refresh mt-4 print:hidden" @click="imprimirRelatorio">
        Imprimir relatório
      </button>
    </header>

    <section v-if="!store.temDados" class="analytics-empty">
      <h2 class="text-lg font-semibold">Nenhuma planilha analisada</h2>
      <RouterLink :to="{ name: 'upload' }" class="analytics-refresh mt-4">Escolher planilha</RouterLink>
    </section>
    <template v-else>
      <section class="mb-6 rounded-xl border border-slate-200 bg-white p-6 dark:border-slate-800 dark:bg-slate-900">
        <h2 class="text-lg font-bold">Informações do processamento</h2>
        <dl class="mt-4 grid gap-4 sm:grid-cols-2">
          <div><dt class="text-sm text-slate-500">Arquivo</dt><dd class="break-all font-semibold">{{ store.nomeArquivo }}</dd></div>
          <div><dt class="text-sm text-slate-500">Data e hora da leitura</dt><dd>{{ dataUploadFormatada }}</dd></div>
        </dl>
        <dl class="mt-4 grid grid-cols-2 gap-4 border-t border-slate-200 pt-4 sm:grid-cols-3 xl:grid-cols-5 dark:border-slate-800">
          <div><dt>Linhas carregadas</dt><dd class="text-2xl font-bold">{{ store.totalLinhas }}</dd></div>
          <div><dt>Colunas</dt><dd class="text-2xl font-bold">{{ store.totalColunas }}</dd></div>
          <div><dt>Registros válidos</dt><dd class="text-2xl font-bold text-emerald-600">{{ store.totalValidas }}</dd></div>
          <div><dt>Registros com erro</dt><dd class="text-2xl font-bold text-rose-600">{{ store.totalComErro }}</dd></div>
          <div><dt>Válidas com aviso</dt><dd class="text-2xl font-bold text-amber-700 dark:text-amber-400">{{ avisosPorLinha.size }}</dd></div>
        </dl>
        <p class="mt-4 font-semibold" :class="store.totalComErro ? 'text-rose-600' : 'text-emerald-600'">
            {{ store.totalComErro ? 'Corrija no arquivo as linhas apontadas na tabela para incluí-las no envio.' : 'Planilha validada sem erros.' }}
        </p>
        <div class="mt-4">
          <h3 class="font-semibold">Ocorrências por tipo de erro</h3>
          <ul v-if="store.errosPorTipo.length" class="mt-2 flex flex-wrap gap-2">
            <li v-for="item in store.errosPorTipo" :key="item.tipo" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-950 dark:text-rose-300">
              {{ item.tipo.replaceAll('_', ' ') }}: {{ item.quantidade }}
            </li>
          </ul>
          <p v-else class="mt-2 text-sm text-emerald-600">Nenhuma ocorrência de erro.</p>
          <p class="mt-2 text-sm text-slate-500">Uma linha pode apresentar mais de um erro.</p>
        </div>
      </section>
      <div class="mb-6 rounded-xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900">
        <div class="flex flex-wrap items-center gap-4 print:hidden">
          <button
            v-if="!store.loteSalvo"
            type="button"
            class="analytics-refresh disabled:opacity-50"
            :disabled="store.validandoBackend || !store.totalValidas"
            @click="store.validarNoBackend()"
          >
            {{ store.validandoBackend ? 'Processando…' : 'Processar e salvar no banco' }}
          </button>
          <RouterLink v-else :to="{ name: 'dashboard', query: { lote: store.loteSalvo } }" class="analytics-refresh">
            Abrir lote no dashboard
          </RouterLink>
          <RouterLink :to="{ name: 'upload' }" class="text-sm font-semibold text-brand hover:underline dark:text-brand-light">
            Escolher outro arquivo
          </RouterLink>
        </div>
        <p v-if="!store.totalValidas" class="mt-3 text-sm">Corrija a planilha e carregue o arquivo novamente para enviar pelo menos uma linha válida.</p>
        <p v-if="store.resultadoBackend" role="status" class="mt-3 text-sm text-emerald-700 dark:text-emerald-400">{{ store.resultadoBackend }}</p>
        <p v-if="store.erro" role="alert" class="mt-3 text-sm text-rose-700 dark:text-rose-400">{{ store.erro }}</p>
        <ul v-if="store.rejeitadasBackend.length" class="mt-3 list-disc pl-5 text-sm text-rose-700 dark:text-rose-400" aria-label="Linhas rejeitadas pelo servidor">
          <li v-for="linha in store.rejeitadasBackend" :key="linha.numeroLinha ?? linha.numero">
            Linha {{ linha.numeroLinha ?? linha.numero }}: {{ linha.erros.join('; ') }}
          </li>
        </ul>
      </div>

      <h2 class="mb-3 text-lg font-bold">Validação por linha</h2>
      <div class="mb-4 flex flex-wrap items-end gap-3 print:hidden">
        <label class="grid w-full min-w-0 gap-1 text-sm font-medium sm:w-auto">
          Exibir linhas
          <select :value="filtroAtivo" class="rounded-lg border border-slate-300 bg-white px-3 py-2 dark:border-slate-700 dark:bg-slate-800"
            @change="filtro = $event.target.value">
            <option value="erros">Linhas com erro ({{ store.totalComErro }})</option>
            <option value="avisos">Válidas com aviso ({{ avisosPorLinha.size }})</option>
            <option value="todas">Todas as linhas ({{ store.totalLinhas }})</option>
          </select>
        </label>
        <label class="grid w-full min-w-0 gap-1 text-sm font-medium sm:w-72">
          Buscar no relatório
          <input v-model="busca" type="search" placeholder="Código, empresa, segmento ou consultor"
            class="w-full min-w-0" />
        </label>
      </div>

      <!-- overflow-x-auto: a tabela rola sozinha em telas estreitas -->
      <div class="overflow-x-auto rounded-xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
        <table class="w-full text-left text-sm">
          <caption class="sr-only">Resultado da validação por linha da planilha</caption>
          <thead class="border-b border-slate-200 text-xs uppercase text-slate-500 dark:border-slate-800 dark:text-slate-400">
            <tr>
              <th class="px-4 py-3">Linha</th>
              <th class="px-4 py-3">{{ mostrarDetalhes ? 'Código' : 'Cliente' }}</th>
              <template v-if="mostrarDetalhes">
                <th class="px-4 py-3">Empresa</th>
                <th class="px-4 py-3">Consultor</th>
                <th class="px-4 py-3">Segmento</th>
                <th class="px-4 py-3">{{ store.rotuloFaturamento }}</th>
                <th class="px-4 py-3">Nível</th>
                <th class="px-4 py-3">Status</th>
              </template>
              <th class="px-4 py-3">Erros e avisos</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="cliente in clientesFiltrados"
              :key="cliente.linha"
              class="border-b border-slate-100 last:border-0 hover:bg-slate-50 dark:border-slate-800 dark:hover:bg-slate-800/50"
              :class="{ 'bg-amber-50/60 dark:bg-amber-500/5': !cliente.valida }"
            >
              <td class="px-4 py-3">{{ cliente.linha }}</td>
              <td class="px-4 py-3 text-slate-500">
                <!-- O aviso lista os erros da linha, no mesmo vocabulário do gabarito -->
                <span
                  v-if="!cliente.valida"
                  class="mr-1 cursor-help text-amber-600 dark:text-amber-400"
                  :title="descreverErros(cliente)"
                >⚠</span>
                <span class="break-all">{{ cliente.id || '—' }}</span>
                <span v-if="!mostrarDetalhes && cliente.empresa" class="block wrap-anywhere font-medium text-slate-900 dark:text-slate-100">{{ cliente.empresa }}</span>
              </td>
              <template v-if="mostrarDetalhes">
                <td class="px-4 py-3 font-medium text-slate-900 dark:text-slate-100">{{ cliente.empresa || '—' }}</td>
                <td class="px-4 py-3">{{ cliente.consultor || '—' }}</td>
                <td class="px-4 py-3" :title="cliente.segmentoOriginal">{{ cliente.segmento }}</td>
                <td class="px-4 py-3" :class="{ 'text-rose-600 dark:text-rose-400': cliente.faturamento < 0 }">
                  {{ cliente.faturamento === null ? 'Inválido ou ausente' : formatarMoeda(cliente.faturamento) }}
                </td>
                <td class="px-4 py-3 font-bold">{{ cliente.nivel }}</td>
                <td class="px-4 py-3">
                  <span
                    class="rounded-full px-2 py-1 text-xs font-semibold"
                    :class="corDoStatus(cliente.status)"
                    :title="cliente.statusOriginal"
                  >
                    {{ cliente.status }}
                  </span>
                </td>
              </template>
              <td class="min-w-40 wrap-anywhere px-4 py-3 sm:min-w-64">
                <ul v-if="cliente.erros.length" class="list-disc space-y-1 pl-4 text-rose-600 dark:text-rose-400">
                  <li v-for="(erro, indice) in cliente.erros" :key="indice">
                    <strong>{{ erro.campo }}</strong> ({{ erro.tipo }}): {{ erro.descricao }}
                  </li>
                </ul>
                <ul v-else-if="avisosPorLinha.has(cliente.linha)" class="list-disc space-y-1 pl-4 text-amber-700 dark:text-amber-400">
                  <li v-for="aviso in avisosPorLinha.get(cliente.linha)" :key="aviso">{{ aviso }}</li>
                </ul>
                <span v-else class="text-emerald-600">Sem erros</span>
              </td>
            </tr>

            <tr v-if="clientesFiltrados.length === 0">
              <td :colspan="mostrarDetalhes ? 9 : 3" class="px-4 py-8 text-center text-slate-500">
                Nenhuma linha corresponde aos filtros.
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <p role="status" class="mt-3 text-sm text-slate-500 dark:text-slate-400">
        {{ clientesFiltrados.length }} de {{ store.totalLinhas }} linhas.
      </p>
    </template>
  </section>
</template>

<script setup>
import { ref, computed } from 'vue'
import { RouterLink } from 'vue-router'
import { useUploadStore } from '../stores/upload.js'
import { formatarMoeda, normalizar } from '../utils/formato.js'
import { avisosDaLinha } from '../utils/planilha.js'

const busca = ref('')
const filtro = ref('')

const store = useUploadStore()

function imprimirRelatorio() {
  window.print()
}
const dataUploadFormatada = computed(() => store.dataUpload
  ? new Date(store.dataUpload).toLocaleString('pt-BR') : 'Não informado')
const filtroAtivo = computed(() => filtro.value || (store.totalComErro ? 'erros' : 'todas'))
const mostrarDetalhes = computed(() => filtroAtivo.value === 'todas')
const avisosPorLinha = computed(() => {
  const agora = new Date()
  const hoje = Date.UTC(agora.getFullYear(), agora.getMonth(), agora.getDate())
  const avisos = new Map()
  store.clientes.forEach((cliente, indice) => {
    if (!cliente.valida) return
    const itens = avisosDaLinha(cliente, store.dadosOriginais[indice], hoje)
    if (itens.length) avisos.set(cliente.linha, itens)
  })
  return avisos
})

const clientesFiltrados = computed(() => {
  const termo = normalizar(busca.value)
  const linhas = filtroAtivo.value === 'erros' ? store.linhasComErro : store.clientes
  return linhas.filter(cliente => {
    if (filtroAtivo.value === 'avisos' && !avisosPorLinha.value.has(cliente.linha)) return false
    return !termo || [cliente.empresa, cliente.segmento, cliente.consultor, cliente.id]
      .some(campo => normalizar(campo).includes(termo))
  })
})

// Um texto por linha, para o balão do aviso
function descreverErros(cliente) {
  return cliente.erros.map((e) => `${e.tipo}: ${e.descricao}`).join('\n')
}

function corDoStatus(status) {
  if (status === 'ATIVO') return 'bg-emerald-100 text-emerald-700 dark:bg-emerald-500/15 dark:text-emerald-400'
  if (status === 'PENDENTE') return 'bg-amber-100 text-amber-700 dark:bg-amber-500/15 dark:text-amber-400'
  if (status === 'CANCELADO') return 'bg-rose-100 text-rose-700 dark:bg-rose-500/15 dark:text-rose-400'
  // Fora dos três status válidos: fica neutro, e o aviso da linha explica
  return 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-400'
}
</script>

<style>
@media print {
  @page relatorio { size: A4 landscape; margin: 12mm; }

  .relatorio-imprimivel { page: relatorio; }

  body:has(.relatorio-imprimivel),
  .relatorio-imprimivel,
  .relatorio-imprimivel * {
    color: #000 !important;
    background: transparent !important;
    border-color: #ccc !important;
    box-shadow: none !important;
  }

  #app > div:has(.relatorio-imprimivel),
  #conteudo:has(.relatorio-imprimivel) {
    min-height: 0;
    max-width: none;
    padding: 0;
  }

  #app > div:has(.relatorio-imprimivel) > :not(#conteudo) { display: none; }
  .relatorio-imprimivel .overflow-x-auto { overflow: visible; }
  .relatorio-imprimivel thead { display: table-header-group; }
  .relatorio-imprimivel tr { break-inside: avoid; }
  .relatorio-imprimivel th,
  .relatorio-imprimivel td {
    min-width: 0;
    padding: 5px;
    font-size: 9pt;
    white-space: normal;
    overflow-wrap: anywhere;
  }
}
</style>
