<script setup>
import { ref } from 'vue'
import { UploadCloud, LoaderCircle } from 'lucide-vue-next'

defineProps({
  carregando: { type: Boolean, default: false },
  invalido: { type: Boolean, default: false }
})

const emit = defineEmits(['filesChange'])

const arrastando = ref(false)
const input = ref(null)

function soltar(e) {
  arrastando.value = false
  const files = Array.from(e.dataTransfer?.files ?? [])
  if (files.length) emit('filesChange', files)
}

function escolher(e) {
  const files = Array.from(e.target.files ?? [])
  if (files.length) emit('filesChange', files)
  e.target.value = '' // permite escolher o mesmo arquivo de novo
}
</script>

<template>
  <button
    type="button"
    class="dropzone group flex w-full flex-col items-center justify-center gap-4 rounded-[0.7rem] border border-dashed px-6 py-14 text-center transition-[border-color,background-color] duration-200 ease-[var(--ease-out)] sm:min-h-[19rem]"
    :class="[
      arrastando ? 'border-kairos-white bg-white/[0.04]' : invalido ? 'border-kairos-blush/70' : 'border-white/20 hover:border-white/45',
    ]"
    :aria-busy="carregando"
    :disabled="carregando"
    aria-describedby="dropzone-formatos"
    @click="input?.click()"
    @dragenter.prevent="arrastando = true"
    @dragover.prevent
    @dragleave.prevent="arrastando = false"
    @drop.prevent="soltar"
  >
    <input ref="input" type="file" accept=".csv,.xlsx,.xls" class="hidden" tabindex="-1" @change="escolher" />

    <LoaderCircle v-if="carregando" class="size-8 animate-spin text-kairos-muted motion-reduce:animate-none" aria-hidden="true" />
    <UploadCloud v-else class="size-8 text-kairos-muted transition-colors group-hover:text-kairos-white" aria-hidden="true" />

    <span class="text-lg font-medium text-kairos-white">
      {{ carregando ? 'Lendo a planilha…' : 'Solte a planilha aqui ou clique para escolher' }}
    </span>
    <span id="dropzone-formatos" class="text-sm text-kairos-muted">
      Arquivos .xlsx, .xls ou .csv. Os dados são lidos neste navegador.
    </span>
  </button>
</template>
